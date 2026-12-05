package com.duramax.command.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.duramax.command.data.FreezeFrameEvent
import com.duramax.command.data.RecordingSession
import com.duramax.command.data.TechnicianReportGenerator
import com.duramax.command.obd.ALL_PIDS
import com.duramax.command.obd.ConnectionState
import com.duramax.command.obd.Dtc
import com.duramax.command.obd.PidDef
import com.duramax.command.obd.ScannerState
import com.duramax.command.obd.isWarning
import com.duramax.command.ui.theme.DuramaxColors
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RecordingsScreen(
    state: ScannerState,
    sessions: List<RecordingSession>,
    onToggleRecord: () -> Unit,
    onCaptureFreezeFrame: () -> Unit,
    onDeleteSession: (String) -> Unit,
    onPrepareShareFile: suspend (RecordingSession, String) -> File,
    onInquireDtc: (Dtc, FreezeFrameEvent?, RecordingSession) -> Unit,
    onInquirePid: (PidDef, Float?, FreezeFrameEvent?, RecordingSession) -> Unit
) {
    var selectedSessionId by remember(state.lastSavedSessionId) {
        mutableStateOf(state.lastSavedSessionId)
    }
    val selectedSession = sessions.firstOrNull { it.id == selectedSessionId }

    if (selectedSession != null) {
        BackHandler { selectedSessionId = null }
        SessionDetailView(
            session = selectedSession,
            onBack = { selectedSessionId = null },
            onDelete = {
                onDeleteSession(selectedSession.id)
                selectedSessionId = null
            },
            onPrepareShareFile = onPrepareShareFile,
            onInquireDtc = { dtc, ff -> onInquireDtc(dtc, ff, selectedSession) },
            onInquirePid = { pid, v, ff -> onInquirePid(pid, v, ff, selectedSession) }
        )
        return
    }

    val online = state.connection == ConnectionState.CONNECTED
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm:ss", Locale.US) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        item {
            Column {
                Eyebrow("Telemetry Logs & Freeze Frames")
                Text(
                    text = "Recorded Sessions",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "Record live Duramax, Allison, and Transfer Case telemetry with automatic freeze-frame trigger points and single-file technician export.",
                    color = DuramaxColors.Muted,
                    fontSize = 12.sp
                )
            }
        }

        // Recorder Control Card
        item {
            Panel(glowAccent = if (state.isRecording) DuramaxColors.Red else DuramaxColors.Cyan) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Eyebrow(if (state.isRecording) "Recording in progress" else "Live capture")
                        Text(
                            text = if (state.isRecording) {
                                "${state.recordingFrameCount} frames · ${state.recordingFreezeFrames.size} freeze frames"
                            } else {
                                state.vehicleProfile.summary
                            },
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.isRecording) {
                            OutlinedButton(
                                onClick = onCaptureFreezeFrame,
                                shape = RoundedCornerShape(7.dp),
                                border = BorderStroke(1.dp, DuramaxColors.Amber.copy(alpha = 0.5f)),
                                modifier = Modifier.testTag("sessions_freeze_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkAdd,
                                    contentDescription = "Mark freeze frame",
                                    tint = DuramaxColors.Amber,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Button(
                            onClick = onToggleRecord,
                            enabled = online,
                            shape = RoundedCornerShape(7.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isRecording) DuramaxColors.Red else DuramaxColors.Cyan,
                                contentColor = if (state.isRecording) DuramaxColors.Text else DuramaxColors.OnCyan
                            ),
                            modifier = Modifier.testTag("sessions_record_button")
                        ) {
                            Icon(
                                imageVector = if (state.isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.isRecording) "STOP & SAVE" else "START REC",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        if (sessions.isEmpty()) {
            item {
                Panel {
                    Text(
                        text = "No saved telemetry sessions yet.",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Connect to your truck (or turn on Demo mode in Adapter setup) and tap START REC or FREEZE to capture telemetry and generate technician diagnostic reports.",
                        color = DuramaxColors.Muted,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            items(sessions, key = { it.id }) { session ->
                Panel(
                    modifier = Modifier
                        .clickable { selectedSessionId = session.id }
                        .testTag("session_card_${session.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Eyebrow(dateFmt.format(Date(session.startedAtMs)))
                            Text(
                                text = "${session.vehicleProfile.year} ${session.vehicleProfile.make} ${session.vehicleProfile.model}",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${session.vehicleProfile.engine.shortName} · Allison ${session.vehicleProfile.transmissionSpeeds}-Spd · ${
                                    String.format(Locale.US, "%.1fs", session.durationSec)
                                }",
                                color = DuramaxColors.Muted,
                                fontSize = 12.sp
                            )
                        }
                        if (session.demoMode) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(DuramaxColors.AmberWash)
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "DEMO",
                                    color = DuramaxColors.Amber,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatBadge("${session.frames.size} Frames", DuramaxColors.Cyan)
                        StatBadge(
                            "${session.freezeFrames.size} Freeze Frame${if (session.freezeFrames.size == 1) "" else "s"}",
                            if (session.freezeFrames.isNotEmpty()) DuramaxColors.Amber else DuramaxColors.Muted
                        )
                        StatBadge(
                            "${session.activeDtcs.size} DTC${if (session.activeDtcs.size == 1) "" else "s"}",
                            if (session.activeDtcs.isNotEmpty()) DuramaxColors.Red else DuramaxColors.Green
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionDetailView(
    session: RecordingSession,
    onBack: () -> Unit,
    onDelete: () -> Unit,
    onPrepareShareFile: suspend (RecordingSession, String) -> File,
    onInquireDtc: (Dtc, FreezeFrameEvent?) -> Unit,
    onInquirePid: (PidDef, Float?, FreezeFrameEvent?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reportText = remember(session) { TechnicianReportGenerator.buildReport(session) }
    var showFullPreview by remember { mutableStateOf(false) }

    val saveDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(reportText.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    Toast.makeText(context, "Technician report saved.", Toast.LENGTH_SHORT).show()
                }.onFailure { e ->
                    Toast.makeText(context, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("session_detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to sessions",
                            tint = DuramaxColors.Text
                        )
                    }
                    Column {
                        Eyebrow("Session ${session.id}")
                        Text(
                            text = "${session.vehicleProfile.year} ${session.vehicleProfile.make} ${session.vehicleProfile.model}",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("session_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete session",
                        tint = DuramaxColors.Red
                    )
                }
            }
        }

        // Export & Share Technician Report Card
        item {
            Panel(glowAccent = DuramaxColors.Cyan) {
                Eyebrow("Technician Single-File Export")
                Text(
                    text = "Diagnostic & Telemetry Report",
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Includes vehicle build specs, DTCs, exact freeze frame trigger points, min/avg/max sensor stats, and full chronological telemetry log.",
                    color = DuramaxColors.Muted,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            saveDocLauncher.launch(TechnicianReportGenerator.suggestedFilename(session))
                        },
                        shape = RoundedCornerShape(7.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DuramaxColors.Cyan,
                            contentColor = DuramaxColors.OnCyan
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_save_file_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("SAVE FILE", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                runCatching {
                                    val file = onPrepareShareFile(session, reportText)
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Duramax Technician Report - ${session.id}")
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Technician Report"))
                                }.onFailure { e ->
                                    Toast.makeText(context, "Share failed: ${e.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        shape = RoundedCornerShape(7.dp),
                        border = BorderStroke(1.dp, DuramaxColors.LineBright),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_share_file_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            tint = DuramaxColors.Cyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("SHARE", color = DuramaxColors.Cyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
        }

        // Freeze Frame Trigger Timeline
        item {
            Panel {
                Eyebrow("Freeze Frame Trigger Timeline")
                Text(
                    text = if (session.freezeFrames.isEmpty()) {
                        "No freeze frames triggered"
                    } else {
                        "${session.freezeFrames.size} Freeze Frame Point(s)"
                    },
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (session.freezeFrames.isEmpty()) {
                    Text(
                        text = "No Mode 02, threshold, or manual freeze frames were recorded in this session.",
                        color = DuramaxColors.Muted,
                        fontSize = 12.sp
                    )
                } else {
                    session.freezeFrames.forEachIndexed { idx, ff ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(DuramaxColors.PanelHigh)
                                .border(1.dp, DuramaxColors.LineBright, RoundedCornerShape(8.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "#${idx + 1} · ${ff.triggerSource}",
                                    color = DuramaxColors.Amber,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "+${String.format(Locale.US, "%.1fs", ff.elapsedSec)} (${ff.module.name})",
                                    color = DuramaxColors.CyanSoft,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = ff.reason,
                                color = DuramaxColors.Text,
                                fontSize = 12.sp
                            )
                            if (ff.triggeringDtc != null) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(DuramaxColors.RedWash)
                                        .border(1.dp, DuramaxColors.RedBorder, RoundedCornerShape(6.dp))
                                        .clickable { onInquireDtc(ff.triggeringDtc, ff) }
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = "Ask Gemini AI",
                                        tint = DuramaxColors.Red,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "${ff.triggeringDtc.code}: ${ff.triggeringDtc.description} · Ask AI",
                                        color = DuramaxColors.Red,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            val displayIds = ff.triggeredPidIds.ifEmpty { ff.values.keys.take(8).toList() }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                displayIds.forEach { pidId ->
                                    val def = ALL_PIDS.firstOrNull { it.id == pidId } ?: return@forEach
                                    val v = ff.values[pidId] ?: return@forEach
                                    val warn = def.isWarning(v)
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (warn) DuramaxColors.AmberWash else DuramaxColors.Panel)
                                            .border(
                                                1.dp,
                                                if (warn) DuramaxColors.Amber.copy(alpha = 0.45f) else DuramaxColors.Line,
                                                RoundedCornerShape(6.dp)
                                            )
                                            .clickable { onInquirePid(def, v, ff) }
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = "Ask Gemini AI",
                                            tint = if (warn) DuramaxColors.Amber else DuramaxColors.CyanSoft,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "${def.label}: ${v.format(def.decimals)} ${def.unit}".trim(),
                                            color = if (warn) DuramaxColors.Amber else DuramaxColors.Text,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                        if (idx < session.freezeFrames.lastIndex) {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }
        }

        // Recorded DTCs
        if (session.activeDtcs.isNotEmpty()) {
            item {
                Panel {
                    Eyebrow("Recorded DTCs · Tap for Gemini AI")
                    Spacer(modifier = Modifier.height(6.dp))
                    session.activeDtcs.forEachIndexed { idx, dtc ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onInquireDtc(dtc, session.freezeFrames.firstOrNull()) }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${dtc.module.name} · ${dtc.code}",
                                    color = DuramaxColors.Red,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = dtc.description,
                                    color = DuramaxColors.Muted,
                                    fontSize = 12.sp
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Ask Gemini AI",
                                tint = DuramaxColors.Cyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (idx < session.activeDtcs.lastIndex) {
                            HorizontalDivider(color = DuramaxColors.Line)
                        }
                    }
                }
            }
        }

        // Technician Report Preview
        item {
            Panel {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Eyebrow("Generated Report Output")
                        Text(
                            text = "Technician Report Preview",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    OutlinedButton(
                        onClick = { showFullPreview = !showFullPreview },
                        shape = RoundedCornerShape(7.dp),
                        border = BorderStroke(1.dp, DuramaxColors.LineBright),
                        modifier = Modifier.testTag("toggle_report_preview_button")
                    ) {
                        Text(
                            text = if (showFullPreview) "Collapse" else "Expand",
                            color = DuramaxColors.Cyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(DuramaxColors.Bg)
                        .border(1.dp, DuramaxColors.Line, RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = if (showFullPreview) reportText else reportText.lines().take(24).joinToString("\n"),
                        color = DuramaxColors.Muted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun StatBadge(label: String, color: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.3f), RoundedCornerShape(5.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
