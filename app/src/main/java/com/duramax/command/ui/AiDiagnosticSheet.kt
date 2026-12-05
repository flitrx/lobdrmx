package com.duramax.command.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duramax.command.ai.AiDiagnosticSessionState
import com.duramax.command.ai.AiUiState
import com.duramax.command.ui.theme.DuramaxColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiDiagnosticSheet(
    session: AiDiagnosticSessionState,
    onDismiss: () -> Unit,
    onSendFollowUp: (String) -> Unit
) {
    if (!session.isOpen) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val busy = session.uiState is AiUiState.Loading || session.uiState is AiUiState.Streaming

    LaunchedEffect(session.messages.size, session.uiState) {
        val target = session.messages.size
        if (target > 0) {
            runCatching { listState.animateScrollToItem(target - 1) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DuramaxColors.Panel,
        contentColor = DuramaxColors.Text,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(DuramaxColors.CyanWash)
                            .border(1.dp, DuramaxColors.CyanSoft, RoundedCornerShape(9.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Gemini AI Diagnostic",
                            tint = DuramaxColors.Cyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Eyebrow("Gemini AI · Truck Context Active")
                        Text(
                            text = session.subjectTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = DuramaxColors.Text
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("ai_sheet_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close AI diagnostic",
                        tint = DuramaxColors.Muted
                    )
                }
            }

            if (session.subjectSubtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = session.subjectSubtitle,
                    color = DuramaxColors.Muted,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(DuramaxColors.PanelHigh)
                    .border(1.dp, DuramaxColors.Line, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = session.vehicleSummary,
                    color = DuramaxColors.CyanSoft,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = DuramaxColors.Line)
            Spacer(modifier = Modifier.height(10.dp))

            // Messages + Streaming output
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(session.messages, key = { it.id }) { msg ->
                    AiMessageBubble(isUser = msg.isUser, text = msg.text)
                }

                when (val ui = session.uiState) {
                    is AiUiState.Loading -> {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DuramaxColors.PanelHigh)
                                    .border(1.dp, DuramaxColors.Line, RoundedCornerShape(10.dp))
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = DuramaxColors.Cyan
                                )
                                Text(
                                    text = "Analyzing vehicle telemetry and fault context with Gemini…",
                                    color = DuramaxColors.Muted,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    is AiUiState.Streaming -> {
                        item {
                            AiMessageBubble(isUser = false, text = ui.partialText)
                        }
                    }

                    is AiUiState.Error -> {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DuramaxColors.RedWash)
                                    .border(1.dp, DuramaxColors.RedBorder, RoundedCornerShape(10.dp))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Warning,
                                        contentDescription = "AI Error",
                                        tint = DuramaxColors.Red,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = ui.message,
                                        color = DuramaxColors.Red,
                                        fontSize = 12.sp
                                    )
                                }
                                val lastUser = session.messages.lastOrNull { it.isUser }?.text
                                if (lastUser != null) {
                                    TextButton(onClick = { onSendFollowUp(lastUser) }) {
                                        Text("Retry", color = DuramaxColors.Cyan, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    else -> {}
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Quick Follow-up Chips
            val suggestions = listOf(
                "What specs / resistance should I test?",
                "What related PIDs confirm this?",
                "Safe to tow or drive?"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                suggestions.forEachIndexed { idx, prompt ->
                    AssistChip(
                        onClick = { if (!busy) onSendFollowUp(prompt) },
                        enabled = !busy,
                        label = {
                            Text(
                                text = prompt,
                                fontSize = 11.sp,
                                color = DuramaxColors.Text
                            )
                        },
                        border = BorderStroke(1.dp, DuramaxColors.LineBright),
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = DuramaxColors.PanelHigh
                        ),
                        modifier = Modifier.testTag("ai_quick_chip_$idx")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Follow-up Prompt Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = {
                        Text(
                            text = "Ask Gemini about this truck & code…",
                            color = DuramaxColors.Dim,
                            fontSize = 13.sp
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_followup_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = DuramaxColors.Bg,
                        unfocusedContainerColor = DuramaxColors.Bg,
                        focusedBorderColor = DuramaxColors.CyanSoft,
                        unfocusedBorderColor = DuramaxColors.Line,
                        focusedTextColor = DuramaxColors.Text,
                        unfocusedTextColor = DuramaxColors.Text,
                        cursorColor = DuramaxColors.Cyan
                    )
                )
                IconButton(
                    onClick = {
                        val q = input.trim()
                        if (q.isNotEmpty() && !busy) {
                            input = ""
                            onSendFollowUp(q)
                        }
                    },
                    enabled = input.isNotBlank() && !busy,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (input.isNotBlank() && !busy) DuramaxColors.Cyan else DuramaxColors.PanelHigh)
                        .testTag("ai_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send question to Gemini",
                        tint = if (input.isNotBlank() && !busy) DuramaxColors.OnCyan else DuramaxColors.Dim
                    )
                }
            }
        }
    }
}

@Composable
private fun AiMessageBubble(isUser: Boolean, text: String) {
    val bg = if (isUser) DuramaxColors.CyanWash else DuramaxColors.PanelHigh
    val border = if (isUser) DuramaxColors.CyanSoft.copy(alpha = 0.5f) else DuramaxColors.Line
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (isUser) "TECHNICIAN" else "GEMINI DIAGNOSTIC",
                color = if (isUser) DuramaxColors.Cyan else DuramaxColors.Green,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )
            Text(
                text = text,
                color = DuramaxColors.Text,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        }
    }
}
