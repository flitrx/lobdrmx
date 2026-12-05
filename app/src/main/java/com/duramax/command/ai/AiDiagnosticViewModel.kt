package com.duramax.command.ai

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.duramax.command.BuildConfig
import com.duramax.command.data.FreezeFrameEvent
import com.duramax.command.obd.ALL_PIDS
import com.duramax.command.obd.Dtc
import com.duramax.command.obd.PidDef
import com.duramax.command.obd.VehicleProfile
import com.duramax.command.obd.isWarning
import com.duramax.command.obd.transferCaseRangeLabel
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.Locale

private const val TAG = "AiDiagnosticViewModel"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiMessage(
    val id: String,
    val isUser: Boolean,
    val text: String
)

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Streaming(val partialText: String) : AiUiState
    data class Ready(val modelUsed: String) : AiUiState
    data class Error(val message: String) : AiUiState
}

data class AiDiagnosticSessionState(
    val isOpen: Boolean = false,
    val subjectTitle: String = "",
    val subjectSubtitle: String = "",
    val vehicleSummary: String = "",
    val messages: List<AiMessage> = emptyList(),
    val uiState: AiUiState = AiUiState.Idle
)

class AiDiagnosticViewModel : ViewModel() {

    private val systemPrompt: Content by lazy {
        content {
            text(
                """
                You are an ASE Master Diesel & GM Duramax / Allison 1000 / Transfer Case diagnostic technician.
                Give practical, accurate, vehicle-specific troubleshooting guidance for GM HD trucks equipped with
                6.6L Duramax engines (LB7, LLY, LBZ, LMM), Allison 1000 5-speed and 6-speed transmissions
                (including TCC lockup, slip, PCS solenoids, input/output speed sensors), and GM NV263XHD / MP1625
                transfer cases (speed sensor, encoder motor, front axle actuator).
                Always tailor root causes, common failure points, known TSB-style issues, and step-by-step
                diagnostic checks (wiring, resistance/pressure specs, live PID correlation) to the exact vehicle
                year, make, model, engine generation, and sensor snapshot provided. Keep responses clear,
                well-structured, and technician-ready.
                """.trimIndent()
            )
        }
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPrompt
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency low safely.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val _state = MutableStateFlow(AiDiagnosticSessionState())
    val state: StateFlow<AiDiagnosticSessionState> = _state.asStateFlow()

    private val conversationHistory = mutableListOf<Content>()
    private var activeJob: Job? = null

    fun close() {
        activeJob?.cancel()
        _state.update { it.copy(isOpen = false) }
    }

    fun inquireTriggeredDtc(
        vehicle: VehicleProfile,
        dtc: Dtc,
        liveValues: Map<String, Float>,
        freezeFrame: FreezeFrameEvent? = null
    ) {
        val title = "${dtc.code} (${dtc.module.name})"
        val subtitle = dtc.description
        val contextPrompt = buildString {
            appendLine("Analyze this triggered diagnostic trouble code for the exact vehicle below:")
            appendLine("Vehicle: ${vehicle.year} ${vehicle.make} ${vehicle.model}")
            appendLine("Engine: ${vehicle.engine.label} (${vehicle.engine.years})")
            appendLine("Transmission: Allison 1000 ${vehicle.transmissionSpeeds}-Speed")
            appendLine("Transfer Case: ${vehicle.transferCase}")
            appendLine("Triggered Code: ${dtc.code} on module ${dtc.module.name} — ${dtc.description}")
            if (freezeFrame != null) {
                appendLine()
                appendLine("Associated Freeze Frame (${freezeFrame.triggerSource} @ +${String.format(Locale.US, "%.1fs", freezeFrame.elapsedSec)}): ${freezeFrame.reason}")
                appendSnapshotLines(freezeFrame.values)
            } else if (liveValues.isNotEmpty()) {
                appendLine()
                appendLine("Current Telemetry Snapshot:")
                appendSnapshotLines(liveValues)
            }
            appendLine()
            appendLine("Provide: (1) What this code means specifically on a ${vehicle.year} ${vehicle.engine.shortName}, (2) Top likely root causes ranked by probability, (3) Specific PIDs / sensor tests / physical inspections to confirm before replacing parts.")
        }
        startNewSession(
            title = title,
            subtitle = subtitle,
            vehicleSummary = vehicle.summary,
            initialUserDisplay = "Diagnose ${dtc.code} (${dtc.module.name}) on ${vehicle.year} ${vehicle.make} ${vehicle.model} (${vehicle.engine.shortName})",
            modelPrompt = contextPrompt
        )
    }

    fun inquireTriggeredPid(
        vehicle: VehicleProfile,
        pid: PidDef,
        value: Float?,
        liveValues: Map<String, Float>,
        freezeFrame: FreezeFrameEvent? = null
    ) {
        val valueStr = if (value != null) {
            if (pid.id == "2262") "${transferCaseRangeLabel(value)} (${value.toInt()})"
            else String.format(Locale.US, "%.${pid.decimals}f %s", value, pid.unit).trim()
        } else {
            "N/A"
        }
        val title = "${pid.label} (${pid.displayPid})"
        val subtitle = "Reading: $valueStr · ${pid.module.name}"
        val statusNote = when {
            value == null -> "No data"
            pid.isWarning(value) -> "TRIGGERED / OUT OF THRESHOLD"
            else -> "Within nominal limits"
        }
        val contextPrompt = buildString {
            appendLine("Analyze this triggered/inspected PID parameter for the exact vehicle below:")
            appendLine("Vehicle: ${vehicle.year} ${vehicle.make} ${vehicle.model}")
            appendLine("Engine: ${vehicle.engine.label} (${vehicle.engine.years})")
            appendLine("Transmission: Allison 1000 ${vehicle.transmissionSpeeds}-Speed")
            appendLine("Transfer Case: ${vehicle.transferCase}")
            appendLine("Inspected PID: ${pid.label} [${pid.module.name} PID ${pid.displayPid}]")
            appendLine("Observed Reading: $valueStr ($statusNote)")
            if (pid.warning != null) appendLine("High Threshold: ${pid.warning} ${pid.unit}")
            if (pid.warningLow != null) appendLine("Low Threshold: ${pid.warningLow} ${pid.unit}")
            if (freezeFrame != null) {
                appendLine()
                appendLine("Freeze Frame Context (${freezeFrame.triggerSource}): ${freezeFrame.reason}")
                appendSnapshotLines(freezeFrame.values)
            } else if (liveValues.isNotEmpty()) {
                appendLine()
                appendLine("Surrounding Live Telemetry:")
                appendSnapshotLines(liveValues)
            }
            appendLine()
            appendLine("Explain what normal operating values are for a ${vehicle.year} ${vehicle.engine.shortName} ${vehicle.make} ${vehicle.model}, what causes abnormal readings on this PID, and what correlated sensors or mechanical checks a technician should perform next.")
        }
        startNewSession(
            title = title,
            subtitle = subtitle,
            vehicleSummary = vehicle.summary,
            initialUserDisplay = "Check ${pid.label} ($valueStr) on ${vehicle.year} ${vehicle.make} ${vehicle.model} (${vehicle.engine.shortName})",
            modelPrompt = contextPrompt
        )
    }

    fun sendFollowUp(question: String) {
        val trimmed = question.trim()
        if (trimmed.isEmpty()) return
        runChatTurn(userDisplay = trimmed, modelPrompt = trimmed)
    }

    private fun startNewSession(
        title: String,
        subtitle: String,
        vehicleSummary: String,
        initialUserDisplay: String,
        modelPrompt: String
    ) {
        activeJob?.cancel()
        conversationHistory.clear()
        _state.value = AiDiagnosticSessionState(
            isOpen = true,
            subjectTitle = title,
            subjectSubtitle = subtitle,
            vehicleSummary = vehicleSummary,
            messages = emptyList(),
            uiState = AiUiState.Idle
        )
        runChatTurn(userDisplay = initialUserDisplay, modelPrompt = modelPrompt)
    }

    private fun runChatTurn(userDisplay: String, modelPrompt: String) {
        activeJob?.cancel()
        val userMsg = AiMessage(
            id = "u_${System.currentTimeMillis()}",
            isUser = true,
            text = userDisplay
        )
        _state.update {
            it.copy(
                messages = it.messages + userMsg,
                uiState = AiUiState.Loading
            )
        }

        activeJob = viewModelScope.launch {
            try {
                var modelUsed = "gemini-4-hydrogen"
                val replyText = runWithFallback(
                    onFallbackSelected = { modelUsed = "gemini-3.5-flash-lite" }
                ) { model ->
                    val chat = model.startChat(history = conversationHistory.toList())
                    val accumulated = StringBuilder()
                    chat.sendMessageStream(modelPrompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            accumulated.append(delta)
                            _state.update { s ->
                                s.copy(uiState = AiUiState.Streaming(accumulated.toString()))
                            }
                        }
                    }
                    accumulated.toString()
                }

                if (replyText.isNotBlank()) {
                    conversationHistory.add(content("user") { text(modelPrompt) })
                    conversationHistory.add(content("model") { text(replyText) })
                    if (BuildConfig.DEBUG) {
                        Log.d(TAG, "Received AI diagnostic reply (${replyText.length} chars) from $modelUsed")
                    }
                    val aiMsg = AiMessage(
                        id = "m_${System.currentTimeMillis()}",
                        isUser = false,
                        text = replyText
                    )
                    _state.update {
                        it.copy(
                            messages = it.messages + aiMsg,
                            uiState = AiUiState.Ready(modelUsed)
                        )
                    }
                } else {
                    _state.update {
                        it.copy(uiState = AiUiState.Error("Gemini returned an empty response. Please try again."))
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI diagnostic timed out after fallback attempt", e)
                _state.update {
                    it.copy(uiState = AiUiState.Error("Request timed out. Check network connection and try again."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI diagnostic failed", e)
                _state.update {
                    it.copy(uiState = AiUiState.Error(e.localizedMessage ?: "Gemini request failed."))
                }
            }
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        onFallbackSelected: () -> Unit = {},
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        onFallbackSelected()
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun StringBuilder.appendSnapshotLines(values: Map<String, Float>) {
        ALL_PIDS.forEach { p ->
            val v = values[p.id] ?: return@forEach
            val valStr = if (p.id == "2262") transferCaseRangeLabel(v)
            else String.format(Locale.US, "%.${p.decimals}f %s", v, p.unit).trim()
            val warn = if (p.isWarning(v)) " [WARN]" else ""
            appendLine("  - ${p.label} (${p.displayPid}): $valStr$warn")
        }
    }
}
