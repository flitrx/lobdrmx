package com.duramax.command.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.duramax.command.obd.EngineGen
import com.duramax.command.obd.VehicleProfile
import com.duramax.command.ui.theme.DuramaxColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VehicleProfileDialog(
    current: VehicleProfile,
    onDismiss: () -> Unit,
    onSave: (VehicleProfile) -> Unit
) {
    var yearText by remember(current) { mutableStateOf(current.year.toString()) }
    var make by remember(current) { mutableStateOf(current.make) }
    var model by remember(current) { mutableStateOf(current.model) }
    var engine by remember(current) { mutableStateOf(current.engine) }
    var speeds by remember(current) { mutableIntStateOf(current.transmissionSpeeds) }
    var transferCase by remember(current) { mutableStateOf(current.transferCase) }

    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = DuramaxColors.CyanWash,
        selectedLabelColor = DuramaxColors.Cyan,
        containerColor = DuramaxColors.PanelHigh,
        labelColor = DuramaxColors.Muted
    )

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = DuramaxColors.Bg,
        unfocusedContainerColor = DuramaxColors.Bg,
        focusedBorderColor = DuramaxColors.CyanSoft,
        unfocusedBorderColor = DuramaxColors.Line,
        focusedTextColor = DuramaxColors.Text,
        unfocusedTextColor = DuramaxColors.Text,
        cursorColor = DuramaxColors.Cyan
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DuramaxColors.Panel,
        titleContentColor = DuramaxColors.Text,
        title = {
            Column {
                Eyebrow("Vehicle Configuration")
                Text("Select Truck & Powertrain", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Used to filter compatible Duramax PIDs (LB7–LMM), Allison 5/6-speed mapping, and Gemini AI context.",
                    color = DuramaxColors.Muted,
                    fontSize = 12.sp
                )

                Text("ENGINE GENERATION", color = DuramaxColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EngineGen.entries.forEach { gen ->
                        FilterChip(
                            selected = engine == gen,
                            onClick = {
                                engine = gen
                                speeds = gen.defaultAllisonSpeeds
                                val currentYear = yearText.toIntOrNull() ?: 2008
                                val recommendedYear = when (gen) {
                                    EngineGen.LB7 -> if (currentYear !in 2001..2004) 2003 else currentYear
                                    EngineGen.LLY -> if (currentYear !in 2004..2005) 2005 else currentYear
                                    EngineGen.LBZ -> if (currentYear !in 2006..2007) 2006 else currentYear
                                    EngineGen.LMM -> if (currentYear !in 2007..2010) 2008 else currentYear
                                }
                                yearText = recommendedYear.toString()
                            },
                            label = { Text("${gen.shortName} (${gen.years})", fontSize = 11.sp) },
                            colors = chipColors,
                            modifier = Modifier.testTag("profile_gen_${gen.shortName.lowercase()}")
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = yearText,
                        onValueChange = { if (it.length <= 4) yearText = it.filter(Char::isDigit) },
                        label = { Text("Year", color = DuramaxColors.Muted, fontSize = 11.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(0.35f).testTag("profile_year_input")
                    )
                    OutlinedTextField(
                        value = make,
                        onValueChange = { make = it },
                        label = { Text("Make", color = DuramaxColors.Muted, fontSize = 11.sp) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(0.65f).testTag("profile_make_input")
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Chevrolet", "GMC").forEach { m ->
                        FilterChip(
                            selected = make.equals(m, ignoreCase = true),
                            onClick = { make = m },
                            label = { Text(m, fontSize = 11.sp) },
                            colors = chipColors
                        )
                    }
                }

                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Model", color = DuramaxColors.Muted, fontSize = 11.sp) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("profile_model_input")
                )

                Text("ALLISON 1000", color = DuramaxColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 6).forEach { sp ->
                        FilterChip(
                            selected = speeds == sp,
                            onClick = { speeds = sp },
                            label = { Text("$sp-Speed", fontSize = 11.sp) },
                            colors = chipColors,
                            modifier = Modifier.testTag("profile_allison_$sp")
                        )
                    }
                }

                Text("TRANSFER CASE", color = DuramaxColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "NV263XHD / MP1625 (4WD)",
                        "NV261XHD Manual 4WD",
                        "2WD (No Transfer Case)"
                    ).forEach { tc ->
                        FilterChip(
                            selected = transferCase == tc,
                            onClick = { transferCase = tc },
                            label = { Text(tc, fontSize = 10.sp) },
                            colors = chipColors
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val yr = yearText.toIntOrNull()?.coerceIn(1995, 2026) ?: current.year
                    onSave(
                        VehicleProfile(
                            year = yr,
                            make = make.trim().ifEmpty { "Chevrolet" },
                            model = model.trim().ifEmpty { "Silverado 2500HD" },
                            engine = engine,
                            transmissionSpeeds = speeds,
                            transferCase = transferCase
                        )
                    )
                },
                shape = RoundedCornerShape(7.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DuramaxColors.Cyan,
                    contentColor = DuramaxColors.OnCyan
                ),
                modifier = Modifier.testTag("profile_save_button")
            ) {
                Text("Save Vehicle", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = DuramaxColors.Muted)
            }
        }
    )
}
