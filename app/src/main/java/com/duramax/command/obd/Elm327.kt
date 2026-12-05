package com.duramax.command.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

interface ObdTransport : Closeable {
    val displayName: String
    val isConnected: Boolean
    fun connect()
    fun writeRead(command: String): String
}

val ELM327_SPP_UUID: UUID =
    UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

class BluetoothTransport(private val device: BluetoothDevice) : ObdTransport {
    @SuppressLint("MissingPermission")
    override val displayName: String = try {
        device.name ?: device.address
    } catch (_: SecurityException) {
        device.address
    }

    override var isConnected: Boolean = false
        private set

    private var socket: BluetoothSocket? = null

    @SuppressLint("MissingPermission")
    override fun connect() {
        val s = device.createRfcommSocketToServiceRecord(ELM327_SPP_UUID)
        socket = s
        try {
            s.connect()
        } catch (e: IOException) {
            try { s.close() } catch (_: IOException) { }
            throw IOException("Bluetooth connect failed: ${e.message}", e)
        }
        isConnected = true
    }

    override fun writeRead(command: String): String {
        val s = socket ?: throw IOException("Not connected")
        val out = s.outputStream
        val input = s.inputStream
        out.write((command + "\r").toByteArray(Charsets.US_ASCII))
        out.flush()
        return readUntilPrompt(input)
    }

    override fun close() {
        isConnected = false
        try { socket?.close() } catch (_: IOException) { }
        socket = null
    }
}

class WifiTransport(
    private val host: String,
    private val port: Int
) : ObdTransport {
    override val displayName: String get() = "$host:$port"
    override var isConnected: Boolean = false
        private set

    private var socket: Socket? = null

    override fun connect() {
        val s = Socket()
        s.soTimeout = 2000
        try {
            s.connect(InetSocketAddress(host, port), 5000)
        } catch (e: IOException) {
            try { s.close() } catch (_: IOException) { }
            throw IOException("Wi-Fi connect to $host:$port failed: ${e.message}", e)
        }
        socket = s
        isConnected = true
    }

    override fun writeRead(command: String): String {
        val s = socket ?: throw IOException("Not connected")
        val out = s.getOutputStream()
        val input = s.getInputStream()
        out.write((command + "\r").toByteArray(Charsets.US_ASCII))
        out.flush()
        return readUntilPrompt(input)
    }

    override fun close() {
        isConnected = false
        try { socket?.close() } catch (_: IOException) { }
        socket = null
    }
}

private fun readUntilPrompt(input: InputStream): String {
    val sb = StringBuilder()
    val buf = ByteArray(256)
    while (true) {
        val n = input.read(buf)
        if (n < 0) throw IOException("Adapter closed the connection")
        for (i in 0 until n) {
            val c = buf[i].toInt()
            if (c == 0x3E) return sb.toString()
            sb.append(c.toChar())
        }
        if (sb.length > 8192) throw IOException("Reply too long, no prompt seen")
    }
}

data class ModuleDtcs(val ecm: List<Dtc>, val tcm: List<Dtc>, val tcase: List<Dtc> = emptyList())

data class Mode02FreezeFrame(
    val triggeringDtc: Dtc?,
    val values: Map<String, Float>,
    val module: Module
)

class ElmInitException(message: String) : IOException(message)

class Elm327Client(
    private val transport: ObdTransport,
    private val onLog: (String) -> Unit = {}
) {
    val adapterName: String get() = transport.displayName

    fun initialize() {
        log("Connecting to ${transport.displayName} …")
        transport.connect()
        log("Link open")

        val reset = raw("ATZ")
        log("ATZ -> ${short(reset)}")
        Thread.sleep(1200)

        raw("ATE0")
        raw("ATL0")
        raw("ATS0")
        raw("ATH0")
        raw("ATSP0")
        log("AT setup done (echo/linefeed/spaces/headers off, protocol auto)")

        var probe = queryRaw("0100")
        if (!looksLikePidList(probe)) {
            log("0100 on auto protocol: no usable reply, trying ATSP6 (CAN 500k)")
            raw("ATSP6")
            probe = queryRaw("0100")
        }
        if (!looksLikePidList(probe)) {
            throw ElmInitException(
                "Adapter did not answer the 0100 supported-PID probe. " +
                    "Check the ignition is on and the adapter is plugged in."
            )
        }
        log("0100 -> ${short(probe)} (adapter ready)")
    }

    fun readMode01(pid: Int): ByteArray? {
        val reply = queryRaw("01" + pid.toString(16).uppercase().padStart(2, '0'))
        return parseObdReply(reply, expectedMode = 0x41, expectedPid = pid)
    }

    fun readMode02(pid: Int, frame: Int = 0): ByteArray? {
        val pidHex = pid.toString(16).uppercase().padStart(2, '0')
        val frameHex = frame.toString(16).uppercase().padStart(2, '0')
        val reply = queryRaw("02$pidHex$frameHex")
        return parseObdReply(reply, expectedMode = 0x42, expectedPid = pid)
    }

    fun readMode22(did: Int): ByteArray? {
        val reply = queryRaw("22" + did.toString(16).uppercase().padStart(4, '0'))
        return parseObdReply(reply, expectedMode = 0x62, expectedPid = did)
    }

    fun setHeader(headerHex: String) {
        queryRaw("ATSH$headerHex")
    }

    fun readReadinessBytes(): ByteArray? = readMode01(0x01)

    fun readDtcsByModule(): ModuleDtcs {
        val ecm = readDtcsOnce(Module.ECM)
        val tcm = try {
            raw("ATSH7E2")
            readDtcsOnce(Module.TCM)
        } catch (e: Exception) {
            log("TCM scan failed: ${e.message}")
            emptyList()
        } finally {
            try { raw("ATSH7E0") } catch (_: Exception) { }
        }
        val tcase = try {
            raw("ATSH7E4")
            readDtcsOnce(Module.TCASE)
        } catch (_: Exception) {
            emptyList()
        } finally {
            try { raw("ATSH7E0") } catch (_: Exception) { }
        }
        return ModuleDtcs(ecm, tcm, tcase)
    }

    fun readFreezeFrames(): List<Mode02FreezeFrame> {
        val results = mutableListOf<Mode02FreezeFrame>()
        val ecmFf = readFreezeFrameForModule(Module.ECM)
        if (ecmFf != null) results.add(ecmFf)

        try {
            raw("ATSH7E2")
            val tcmFf = readFreezeFrameForModule(Module.TCM)
            if (tcmFf != null) results.add(tcmFf)
        } catch (_: Exception) {
        } finally {
            try { raw("ATSH7E0") } catch (_: Exception) { }
        }
        return results
    }

    private fun readFreezeFrameForModule(module: Module): Mode02FreezeFrame? {
        val dtcBytes = readMode02(0x02, 0)
        val dtc = if (dtcBytes != null && dtcBytes.size >= 2 &&
            (dtcBytes[0] != 0.toByte() || dtcBytes[1] != 0.toByte())
        ) {
            decodeDtc(dtcBytes, 0, module)
        } else {
            null
        }

        val ffPidIds = listOf("0104", "0105", "010B", "010C", "010D", "010F", "0110", "0111", "0123", "0142")
        val decoded = LinkedHashMap<String, Float>()
        for (pidId in ffPidIds) {
            val def = ALL_PIDS.firstOrNull { it.id == pidId } ?: continue
            val bytes = readMode02(def.pid, 0)
            if (bytes != null) {
                runCatching { def.decode(bytes) }.onSuccess { decoded[pidId] = it }
            }
        }
        if (dtc == null && decoded.isEmpty()) return null
        return Mode02FreezeFrame(triggeringDtc = dtc, values = decoded, module = module)
    }

    private fun readDtcsOnce(module: Module): List<Dtc> {
        val reply = queryRaw("03")
        val bytes = parseObdReply(reply, expectedMode = 0x43, expectedPid = null)
            ?: return emptyList()
        if (bytes.isEmpty()) return emptyList()
        val count = bytes[0].toInt() and 0xFF
        val out = ArrayList<Dtc>()
        var i = 1
        while (i + 1 < bytes.size && out.size < count) {
            if (bytes[i] != 0.toByte() || bytes[i + 1] != 0.toByte()) {
                out.add(decodeDtc(bytes, i, module))
            }
            i += 2
        }
        return out
    }

    fun clearDtcs(): Boolean {
        val reply = queryRaw("04")
        val cleaned = clean(reply)
        return cleaned.split(" ").contains("44")
    }

    private fun raw(command: String): String {
        val reply = transport.writeRead(command)
        onLog("> $command")
        onLog(clean(reply).ifBlank { "(no reply)" })
        return reply
    }

    private fun queryRaw(command: String): String = transport.writeRead(command)

    private fun log(line: String) = onLog(line)

    private fun short(reply: String): String {
        val c = clean(reply)
        return if (c.length > 64) c.take(64) + "…" else c
    }

    private fun clean(reply: String): String =
        reply
            .replace("SEARCHING...", "")
            .replace("\r", " ")
            .replace("\n", " ")
            .trim()
            .split(" ")
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    private fun looksLikePidList(reply: String): Boolean {
        val cleaned = clean(reply)
        return cleaned.contains("41 00") && hexBytes(cleaned).size >= 5
    }

    private fun parseObdReply(
        reply: String,
        expectedMode: Int,
        expectedPid: Int?
    ): ByteArray? {
        val cleaned = clean(reply)
        if (cleaned.isEmpty()) return null
        if (cleaned.contains("NO DATA") || cleaned.contains("UNABLE TO CONNECT") ||
            cleaned.contains("ERROR") || cleaned.contains("?")
        ) return null
        val bytes = hexBytes(cleaned)
        if (bytes.size < 2) return null
        val start = bytes.indexOfFirst { (it.toInt() and 0xFF) == expectedMode }
        if (start < 0) return null
        val data = bytes.copyOfRange(start, bytes.size)
        if (data.size < 2) return null
        return when (expectedMode) {
            0x41 -> {
                if (expectedPid == null) return null
                if (data.size < 3 || (data[1].toInt() and 0xFF) != expectedPid) return null
                data.copyOfRange(2, data.size)
            }
            0x42 -> {
                if (expectedPid == null) return null
                if (data.size < 4 || (data[1].toInt() and 0xFF) != expectedPid) return null
                // 42 <pid> <frame> <data...>
                data.copyOfRange(3, data.size)
            }
            0x62 -> {
                if (expectedPid == null) return null
                if (data.size < 4) return null
                val did = ((data[1].toInt() and 0xFF) shl 8) or (data[2].toInt() and 0xFF)
                if (did != expectedPid) return null
                data.copyOfRange(3, data.size)
            }
            0x43 -> {
                if (data.size < 2) return null
                data.copyOfRange(1, data.size)
            }
            else -> null
        }
    }

    private fun hexBytes(cleaned: String): ByteArray {
        val parts = cleaned.split(" ").filter {
            it.length == 2 && it.all { c -> c.isDigit() || c in 'A'..'F' }
        }
        return ByteArray(parts.size) { i -> parts[i].toInt(16).toByte() }
    }
}
