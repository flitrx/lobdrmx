package com.duramax.command.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duramax.command.obd.ALL_PIDS
import com.duramax.command.obd.Module
import com.duramax.command.obd.PidDef
import com.duramax.command.obd.ScannerState
import com.duramax.command.obd.isWarning
import com.duramax.command.obd.transferCaseRangeLabel
import com.duramax.command.ui.theme.DuramaxColors
import java.util.Locale

@Composable
fun AllDataScreen(
    state: ScannerState,
    onInquirePid: (PidDef, Float?) -> Unit = { _, _ -> }
) {
    var query by remember { mutableStateOf("") }
    var module by remember { mutableStateOf<Module?>(null) }
    var compatibleOnly by remember { mutableStateOf(true) }

    val rows = remember(query, module, compatibleOnly, state.vehicleProfile.engine) {
        ALL_PIDS.filter { pid ->
            (!compatibleOnly || state.vehicleProfile.engine in pid.supportedGens) &&
                (module == null || pid.module == module) &&
                (pid.label.contains(query, ignoreCase = true) ||
                    pid.displayPid.contains(query, ignoreCase = true))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(4.dp))
        Eyebrow("Live parameter stream · ${state.vehicleProfile.engine.shortName}")
        Text(
            text = "All data",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "${rows.size} parameters · Tap any sensor to inspect with Gemini AI",
            color = DuramaxColors.Muted,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Find a parameter or PID (e.g. MAF, oil, 22 60)", color = DuramaxColors.Dim) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search parameters",
                    tint = DuramaxColors.Muted
                )
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = DuramaxColors.Muted
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pid_search_input"),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = DuramaxColors.Panel,
                unfocusedContainerColor = DuramaxColors.Panel,
                focusedBorderColor = DuramaxColors.CyanSoft,
                unfocusedBorderColor = DuramaxColors.Line,
                focusedTextColor = DuramaxColors.Text,
                unfocusedTextColor = DuramaxColors.Text,
                cursorColor = DuramaxColors.Cyan
            )
        )

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = module == null,
                onClick = { module = null },
                label = { Text("ALL", fontWeight = FontWeight.Bold) },
                colors = moduleChipColors(),
                modifier = Modifier.testTag("filter_all")
            )
            FilterChip(
                selected = module == Module.ECM,
                onClick = { module = Module.ECM },
                label = { Text("ECM", fontWeight = FontWeight.Bold) },
                colors = moduleChipColors(),
                modifier = Modifier.testTag("filter_ecm")
            )
            FilterChip(
                selected = module == Module.TCM,
                onClick = { module = Module.TCM },
                label = { Text("TCM", fontWeight = FontWeight.Bold) },
                colors = moduleChipColors(),
                modifier = Modifier.testTag("filter_tcm")
            )
            FilterChip(
                selected = module == Module.TCASE,
                onClick = { module = Module.TCASE },
                label = { Text("T-CASE", fontWeight = FontWeight.Bold) },
                colors = moduleChipColors(),
                modifier = Modifier.testTag("filter_tcase")
            )
            FilterChip(
                selected = compatibleOnly,
                onClick = { compatibleOnly = !compatibleOnly },
                label = {
                    Text(
                        if (compatibleOnly) "${state.vehicleProfile.engine.shortName} ONLY" else "ALL GENS",
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = moduleChipColors(),
                modifier = Modifier.testTag("filter_gen_toggle")
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        if (rows.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(DuramaxColors.Panel)
                    .border(1.dp, DuramaxColors.Line, RoundedCornerShape(10.dp))
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No parameters match \"$query\"",
                    color = DuramaxColors.Muted,
                    fontSize = 13.sp
                )
            }
        } else {
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = DuramaxColors.Panel),
                border = BorderStroke(1.dp, DuramaxColors.Line),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DuramaxColors.PanelHigh)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "PARAMETER",
                            color = DuramaxColors.Dim,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                        Text(
                            text = "VALUE",
                            color = DuramaxColors.Dim,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                    }
                    HorizontalDivider(color = DuramaxColors.Line)
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(rows, key = { _, it -> it.id }) { index, pid ->
                            val value = state.values[pid.id]
                            val warn = value != null && pid.isWarning(value)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onInquirePid(pid, value) }
                                    .testTag("all_data_row_${pid.id}")
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    warn -> DuramaxColors.Amber
                                                    value != null -> DuramaxColors.Green
                                                    else -> DuramaxColors.Dim
                                                }
                                            )
                                    )
                                    Column {
                                        Text(
                                            text = pid.label,
                                            color = if (warn) DuramaxColors.Amber else DuramaxColors.Text,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = pid.module.name,
                                                color = DuramaxColors.CyanSoft,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = pid.displayPid,
                                                color = DuramaxColors.Dim,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            if (warn) {
                                                Icon(
                                                    imageVector = Icons.Rounded.AutoAwesome,
                                                    contentDescription = "Ask Gemini AI",
                                                    tint = DuramaxColors.Amber,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Row(verticalAlignment = Alignment.Bottom) {
                                    val displayValue = when {
                                        value == null -> "—"
                                        pid.id == "2262" -> transferCaseRangeLabel(value)
                                        else -> value.format(pid.decimals)
                                    }
                                    Text(
                                        text = displayValue,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = if (warn) DuramaxColors.Amber else DuramaxColors.Text
                                    )
                                    if (pid.unit.isNotEmpty() && pid.id != "2262") {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = pid.unit,
                                            color = DuramaxColors.Muted,
                                            fontSize = 10.sp,
                                            modifier = Modifier.padding(bottom = 2.dp)
                                        )
                                    }
                                }
                            }
                            if (index < rows.lastIndex) {
                                HorizontalDivider(color = DuramaxColors.Line)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun moduleChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = DuramaxColors.CyanWash,
    selectedLabelColor = DuramaxColors.Cyan,
    containerColor = DuramaxColors.Panel,
    labelColor = DuramaxColors.Dim
)
