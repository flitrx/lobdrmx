package com.duramax.command.obd

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import java.io.Closeable
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

/**
 * A byte transport to an ELM327 adapter. All calls block and must run on a
 * background thread (the repository runs them on Dispatchers.IO).
 */
interface ObdTransport : Closeable {
    val displayName: String
    val isConnected: Boolean

    /** Open the link. Throws IOException on failure. */
    fun connect()

    /**
     * Send one command (without the trailing CR) and return the raw reply
     * text up to the '>' prompt, with the prompt itself removed.
     * Throws IOException on timeout or a broken link.
     */
    fun writeRead(command: String): String
}

/** The standard Serial Port Profile UUID every classic ELM327 uses. */
val ELM327_SPP_UUID: UUID =
    UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

/** Bluetooth Classic (SPP/RFCOMM) transport for ELM327 adapters. */
class BluetoothTransport(private val device: BluetoothDevice) : ObdTransport {
    override val displayName: String get() = device.name ?: device.address
    override var isConnected: Boolean = false
        private set

    private var socket: BluetoothSocket? = null

    override fun connect() {
        val s = device.createRfcommSocketToServiceRecord(ELM327_SPP_UUID)
        socket = s
        // Blocking connect; the caller runs this on Dispatchers.IO.
        // Some adapters need the socket connected with a short retry.
        try {
            s.connect()
        } catch (e: IOException) {
            try { s.close() } catch (_: IOException) { }
            throw IOException("Bluetooth connect failed: ${e.message}", e)
        }
        // NOTE: BluetoothSocket has no setSoTimeout — reads block until data
        // arrives or the socket is closed. Disconnect closes the socket,
        // which aborts any stuck read (see readUntilPrompt). Wi-Fi reads
        // time out via Socket.soTimeout instead.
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

/** Wi-Fi transport: plain TCP socket to a Wi-Fi ELM327 adapter. */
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

/**
 * Read bytes until the ELM327 '>' prompt (0x3E). The ELM327 sends the prompt
 * after every command, so this is the reliable end-of-reply marker.
 * Throws IOException on stream end, or on read timeout for Wi-Fi transports
 * (Socket.soTimeout). Bluetooth reads have no timeout and block until data
 * arrives or the socket is closed — closing the socket aborts the read.
 */
private fun readUntilPrompt(input: java.io.InputStream): String {
    val sb = StringBuilder()
    val buf = ByteArray(256)
    while (true) {
        val n = input.read(buf) // blocks until data or soTimeout
        if (n < 0) throw IOException("Adapter closed the connection")
        for (i in 0 until n) {
            val c = buf[i].toInt()
            if (c == 0x3E) return sb.toString() // '>'
            sb.append(c.toChar())
        }
        if (sb.length > 8192) throw IOException("Reply too long, no prompt seen")
    }
}

/** DTCs split by module, as the diagnostics screen shows them. */
data class ModuleDtcs(val ecm: List<Dtc>, val tcm: List<Dtc>)

/** Thrown when the adapter answers but the ELM327 init sequence fails. */
class ElmInitException(message: String) : IOException(message)

/**
 * ELM327 protocol client. Owns one transport and speaks the AT command set
 * plus OBD Modes 01, 03, 04 and 22.
 *
 * Init sequence (same order the web app's native-build note implies):
 *   ATZ (reset), ATE0 (echo off), ATL0 (linefeeds off), ATS0 (spaces off),
 *   ATH0 (headers off), ATSP0 (protocol auto), then 0100 (supported PIDs).
 * If 0100 gets no usable reply on auto protocol, fall back to ATSP6
 * (ISO 15765-4 CAN, 11-bit, 500 kbaud — what the LMM Duramax uses) and
 * retry 0100 once.
 *
 * All public methods block and must run on Dispatchers.IO. `onLog` receives
 * every command and cleaned reply for the connection log screen.
 */
class Elm327Client(
    private val transport: ObdTransport,
    private val onLog: (String) -> Unit = {}
) {
    val adapterName: String get() = transport.displayName

    /** Run the full init sequence. Throws ElmInitException / IOException. */
    fun initialize() {
        log("Connecting to ${transport.displayName} …")
        transport.connect()
        log("Link open")

        val reset = raw("ATZ")
        log("ATZ -> ${short(reset)}")
        // The adapter resets after ATZ; give it a moment before the next AT.
        Thread.sleep(1200)

        raw("ATE0") // echo off
        raw("ATL0") // linefeeds off
        raw("ATS0") // spaces off
        raw("ATH0") // headers off
        raw("ATSP0") // protocol: automatic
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

    /** Read one Mode 01 PID. Returns null when the ECU answers NO DATA. */
    fun readMode01(pid: Int): ByteArray? {
        val reply = queryRaw("01" + pid.toString(16).uppercase().padStart(2, '0'))
        return parseObdReply(reply, expectedMode = 0x41, expectedPid = pid)
    }

    /** Read one Mode 22 DID. Returns null when the ECU answers NO DATA. */
    fun readMode22(did: Int): ByteArray? {
        val reply = queryRaw("22" + did.toString(16).uppercase().padStart(4, '0'))
        return parseObdReply(reply, expectedMode = 0x62, expectedPid = did)
    }

    /** Mode 01 PID 01: I/M readiness monitor bytes (A, B, C, D). */
    fun readReadinessBytes(): ByteArray? = readMode01(0x01)

    /** Mode 03: read stored DTCs. Returns an empty list when there are none. */
    fun readDtcs(): List<Dtc> = readDtcsOnce()

    /**
     * Mode 03 per module: ECM first (default header), then the Allison TCM
     * by switching the transmit header to 7E2, then restore the ECM header.
     * If the TCM probe fails, the ECM result is still returned.
     */
    fun readDtcsByModule(): ModuleDtcs {
        val ecm = readDtcsOnce()
        val tcm = try {
            raw("ATSH7E2") // talk to the TCM (Allison 1000, header 7E2)
            readDtcsOnce()
        } catch (e: Exception) {
            log("TCM scan failed: ${e.message}")
            emptyList()
        } finally {
            try { raw("ATSH7E0") } catch (_: Exception) { } // back to ECM
        }
        return ModuleDtcs(ecm, tcm)
    }

    private fun readDtcsOnce(): List<Dtc> {
        val reply = queryRaw("03")
        val bytes = parseObdReply(reply, expectedMode = 0x43, expectedPid = null)
            ?: return emptyList()
        if (bytes.isEmpty()) return emptyList()
        val count = bytes[0].toInt() and 0xFF
        val out = ArrayList<Dtc>()
        var i = 1
        while (i + 1 < bytes.size && out.size < count) {
            // 0x0000 is padding, not a code.
            if (bytes[i] != 0.toByte() || bytes[i + 1] != 0.toByte()) {
                out.add(decodeDtc(bytes, i))
            }
            i += 2
        }
        return out
    }

    /** Mode 04: clear DTCs and reset readiness monitors. True on "44". */
    fun clearDtcs(): Boolean {
        val reply = queryRaw("04")
        val cleaned = clean(reply)
        // "44" as its own token (echo-tolerant: reply may be "04 44").
        return cleaned.split(" ").contains("44")
    }

    // ---- internals ----

    private fun raw(command: String): String {
        val reply = transport.writeRead(command)
        onLog("> $command")
        onLog(clean(reply).ifBlank { "(no reply)" })
        return reply
    }

    /** Send an OBD query and return the cleaned reply text. */
    private fun queryRaw(command: String): String {
        val reply = transport.writeRead(command)
        return reply
    }

    private fun log(line: String) = onLog(line)

    private fun short(reply: String): String {
        val c = clean(reply)
        return if (c.length > 64) c.take(64) + "…" else c
    }

    /** Remove echo, whitespace, "SEARCHING..." and control characters. */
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
        // contains, not startsWith: a clone that ignores ATE0 echoes "0100"
        // in front of the "41 00 ..." reply.
        return cleaned.contains("41 00") && hexBytes(cleaned).size >= 5
    }

    /**
     * Parse a Mode 01/03/22 reply into data bytes.
     * With headers off the ELM returns e.g. "41 0C 1C 20" or "62 01 8A".
     * Returns null for NO DATA / UNABLE TO CONNECT / malformed replies.
     *
     * Echo-tolerant: some clones ignore ATE0 and echo the command in front
     * of the reply ("01 0C 41 0C 1C 20"). The parser therefore scans for the
     * expected mode byte and parses from there, instead of assuming it is
     * the first byte.
     */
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
            0x41 -> { // Mode 01: 41 <pid> <data...>
                if (expectedPid == null) return null
                if (data.size < 3 || (data[1].toInt() and 0xFF) != expectedPid) return null
                data.copyOfRange(2, data.size)
            }
            0x62 -> { // Mode 22: 62 <did hi> <did lo> <data...>
                if (expectedPid == null) return null
                if (data.size < 4) return null
                val did = ((data[1].toInt() and 0xFF) shl 8) or (data[2].toInt() and 0xFF)
                if (did != expectedPid) return null
                data.copyOfRange(3, data.size)
            }
            0x43 -> { // Mode 03: 43 <count> <dtc bytes...>
                if (data.size < 2) return null
                data.copyOfRange(1, data.size)
            }
            else -> null
        }
    }

    private fun hexBytes(cleaned: String): ByteArray {
        val parts = cleaned.split(" ").filter { it.length == 2 && it.all { c -> c.isDigit() || c in 'A'..'F' } }
        return ByteArray(parts.size) { i -> parts[i].toInt(16).toByte() }
    }
}
