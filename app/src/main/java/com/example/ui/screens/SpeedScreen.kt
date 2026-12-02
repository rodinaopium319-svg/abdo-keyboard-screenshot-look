package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.KeyboardSettings
import com.example.engine.TextUnitSplitter
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeedScreen(
    settings: KeyboardSettings,
    onSelectSpeedMs: (Int) -> Unit,
    onToggleCaseInsensitive: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var customInput by remember(settings.typingSpeedMs) {
        mutableStateOf(settings.typingSpeedMs.toString())
    }
    val customValue = customInput.toIntOrNull()
    val isCustomValid = customValue != null &&
        customValue in KeyboardSettings.MIN_SPEED_MS..KeyboardSettings.MAX_SPEED_MS

    var isSimulating by remember { mutableStateOf(false) }
    var simulatedOutput by remember { mutableStateOf("") }
    val samplePhrase = "AbDo iL PoLiCe • كتابة الاختصار حرفًا حرفًا بسرعة عالية!"

    LaunchedEffect(isSimulating, settings.typingSpeedMs) {
        if (!isSimulating) return@LaunchedEffect
        simulatedOutput = ""
        val units = TextUnitSplitter.splitCodePoints(samplePhrase)
        val interval = settings.typingSpeedMs.toLong().coerceAtLeast(1L)
        if (units.isNotEmpty()) {
            simulatedOutput += units[0]
            for (i in 1 until units.size) {
                delay(interval)
                simulatedOutput += units[i]
            }
        }
        isSimulating = false
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "الفاصل الزمني بين كل حرف",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        Text(
                            text = "عند كتابة الاختصار ثم الضغط على المسافة، يحذف الكيبورد الاختصار ويكتب الجملة البديلة حرفًا حرفًا بالفاصل الزمني المحدد أدناه.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "السرعة النشطة حاليًا",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "${settings.typingSpeedMs} ms / حرف",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("active_speed_label")
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            KeyboardSettings.SPEED_PRESETS_MS.forEach { preset ->
                                val selected = settings.typingSpeedMs == preset
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectSpeedMs(preset) },
                                    label = {
                                        Text(
                                            text = "${preset}ms",
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    modifier = Modifier.testTag("speed_preset_${preset}ms")
                                )
                            }
                        }
                    }
                }
            }

            // Custom Speed Input
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "قيمة مخصصة (مللي ثانية)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = customInput,
                                onValueChange = { text ->
                                    if (text.all(Char::isDigit) && text.length <= 4) {
                                        customInput = text
                                    }
                                },
                                label = { Text("ms (${KeyboardSettings.MIN_SPEED_MS} - ${KeyboardSettings.MAX_SPEED_MS})") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                isError = customInput.isNotEmpty() && !isCustomValid,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("custom_speed_input")
                            )

                            Button(
                                onClick = {
                                    customValue?.let(onSelectSpeedMs)
                                },
                                enabled = isCustomValid,
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .height(50.dp)
                                    .testTag("apply_custom_speed_button")
                            ) {
                                Text("تطبيق")
                            }
                        }
                    }
                }
            }

            // Live Char-by-Char Simulator
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "محاكاة الكتابة بالسرعة المختارة",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = simulatedOutput.ifEmpty { "اضغط على زر التجربة لمشاهدة الكتابة حرفًا حرفًا بسرعة ${settings.typingSpeedMs}ms" },
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (simulatedOutput.isEmpty()) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier
                                    .padding(14.dp)
                                    .testTag("speed_simulator_output")
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { isSimulating = true },
                                enabled = !isSimulating,
                                modifier = Modifier.testTag("start_speed_simulation_button")
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("معاينة السرعة")
                            }
                            if (isSimulating) {
                                OutlinedButton(onClick = { isSimulating = false }) {
                                    Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("إيقاف")
                                }
                            }
                        }
                    }
                }
            }

            // Matching Option
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "تجاهل حالة الأحرف (MS0 / ms0)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "تفعيل الاختصار الإنجليزي سواء كُتب بأحرف كبيرة أو صغيرة",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.caseInsensitiveShortcuts,
                            onCheckedChange = onToggleCaseInsensitive,
                            modifier = Modifier.testTag("case_insensitive_switch")
                        )
                    }
                }
            }
        }
    }
}
