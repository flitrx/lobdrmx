package com.duramax.command.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class SessionRepository(context: Context) {

    private val sessionsDir = File(context.filesDir, "sessions").apply { mkdirs() }
    private val reportsDir = File(context.filesDir, "reports").apply { mkdirs() }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val _sessions = MutableStateFlow<List<RecordingSession>>(emptyList())
    val sessions: StateFlow<List<RecordingSession>> = _sessions.asStateFlow()

    init {
        loadSessionsSync()
    }

    private fun loadSessionsSync() {
        val loaded = sessionsDir.listFiles { file ->
            file.isFile && file.extension == "json"
        }?.mapNotNull { file ->
            runCatching {
                json.decodeFromString<RecordingSession>(file.readText())
            }.getOrNull()
        }?.sortedByDescending { it.startedAtMs } ?: emptyList()
        _sessions.value = loaded
    }

    suspend fun saveSession(session: RecordingSession) = withContext(Dispatchers.IO) {
        val file = File(sessionsDir, "${session.id}.json")
        file.writeText(json.encodeToString(session))
        loadSessionsSync()
    }

    suspend fun deleteSession(sessionId: String) = withContext(Dispatchers.IO) {
        val file = File(sessionsDir, "$sessionId.json")
        if (file.exists()) {
            file.delete()
        }
        loadSessionsSync()
    }

    suspend fun writeReportFile(session: RecordingSession, content: String): File =
        withContext(Dispatchers.IO) {
            val safeModel = session.vehicleProfile.model
                .replace(Regex("[^A-Za-z0-9]+"), "_")
                .trim('_')
                .ifEmpty { "Duramax" }
            val filename = "DuramaxReport_${session.vehicleProfile.year}_${safeModel}_${session.id}.txt"
            val outFile = File(reportsDir, filename)
            outFile.writeText(content)
            outFile
        }
}
