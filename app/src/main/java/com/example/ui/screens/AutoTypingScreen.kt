package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.autotyper.AutoScriptState
import com.example.autotyper.AutoTypingRuntimeState
import com.example.autotyper.AutoTypingStatus
import com.example.autotyper.AutoTypingTarget
import com.example.autotyper.KeyboardSimulationSink
import com.example.data.KeyboardSettings
import com.example.ime.AbdoKeyboardView
import com.example.ui.theme.LocalSemanticColors
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoTypingScreen(
    scriptDraft: String,
    scriptState: AutoScriptState,
    runtimeState: AutoTypingRuntimeState,
    settings: KeyboardSettings,
    onScriptDraftChange: (String) -> Unit,
    onSaveScript: () -> Unit,
    onSaveSecretPhrase: (String) -> Unit,
    onScriptFieldFocusChange: (Boolean) -> Unit,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onAutoSpeedChange: (Int) -> Unit,
    onFastPasteToggle: (Boolean) -> Unit,
    onFastPasteThresholdChange: (Int) -> Unit,
    onAutoSendAfterPasteToggle: (Boolean) -> Unit,
    onLiveSimulationToggle: (Boolean) -> Unit,
    onAttachFallbackTarget: (AutoTypingTarget?, KeyboardSimulationSink?) -> Unit,
    onDetachFallbackTarget: (AutoTypingTarget?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val semantic = LocalSemanticColors.current

    var secretPhraseInput by remember(settings.secretCommandPhrase) {
        mutableStateOf(settings.secretCommandPhrase)
    }
    val isSecretPhraseValid = secretPhraseInput.trim().isNotEmpty()

    var customSpeedInput by remember(settings.autoTypingSpeedMs) {
        mutableStateOf(settings.autoTypingSpeedMs.toString())
    }
    val customSpeedValue = customSpeedInput.toIntOrNull()
    val isCustomSpeedValid = customSpeedValue != null &&
        customSpeedValue in KeyboardSettings.MIN_SPEED_MS..KeyboardSettings.MAX_SPEED_MS

    var customThresholdInput by remember(settings.fastPasteMinRepeatCount) {
        mutableStateOf(settings.fastPasteMinRepeatCount.toString())
    }
    val customThresholdValue = customThresholdInput.toIntOrNull()
    val isCustomThresholdValid = customThresholdValue != null &&
        customThresholdValue in KeyboardSettings.MIN_PASTE_REPEAT..KeyboardSettings.MAX_PASTE_REPEAT

    val testOutputState = remember { mutableStateOf("") }
    val testAutoSendCount = remember { mutableIntStateOf(0) }
    var testKeyboardView by remember { mutableStateOf<AbdoKeyboardView?>(null) }

    val fallbackTarget = remember {
        object : AutoTypingTarget {
            override fun isReady(): Boolean = true
            override fun commitTextChunk(text: String): Boolean {
                testOutputState.value += text
                return true
            }

            override fun triggerAutoSend(): Boolean {
                testOutputState.value += "\n"
                testAutoSendCount.intValue += 1
                return true
            }
        }
    }

    DisposableEffect(fallbackTarget, testKeyboardView) {
        onAttachFallbackTarget(fallbackTarget, testKeyboardView)
        onDispose {
            onDetachFallbackTarget(fallbackTarget)
        }
    }

    val isSavedSynced = scriptDraft == scriptState.scriptText
    val totalUnits = maxOf(runtimeState.totalUnits, scriptState.totalUnits)
    val currentIndex = runtimeState.currentUnitIndex.coerceIn(0, totalUnits.coerceAtLeast(0))
    val progressFraction = if (totalUnits <= 0) 0f else (currentIndex.toFloat() / totalUnits.toFloat()).coerceIn(0f, 1f)
    val progressPercent = (progressFraction * 100f).roundToInt()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .testTag("auto_typing_lazy_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Script Editor Card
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "Auto Typing",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "اكتب أو الصق السكربت الكامل (عربي، إنجليزي، إيموجي، أسطر جديدة)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isSavedSynced) {
                                    semantic.success.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = if (isSavedSynced) semantic.success else MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = if (isSavedSynced) "محفوظ تلقائيًا" else "جاري الحفظ...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSavedSynced) semantic.success else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = scriptDraft,
                            onValueChange = onScriptDraftChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { onScriptFieldFocusChange(it.isFocused) }
                                .testTag("auto_script_input"),
                            minLines = 5,
                            maxLines = 10,
                            placeholder = {
                                Text("اكتب السكربت هنا أو الصقه... يدعم العربية والإنجليزية والإيموجي والأسطر المتعددة")
                            },
                            shape = RoundedCornerShape(14.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onSaveScript,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("save_script_button")
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = "حفظ السكربت", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("حفظ السكربت")
                            }

                            FilledTonalButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clip = cm?.primaryClip
                                    if (clip != null && clip.itemCount > 0) {
                                        val pasted = clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
                                        if (pasted.isNotEmpty()) {
                                            onScriptDraftChange(
                                                if (scriptDraft.isEmpty()) pasted else "$scriptDraft\n$pasted"
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("paste_script_button")
                            ) {
                                Icon(Icons.Filled.ContentPaste, contentDescription = "لصق", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("لصق")
                            }

                            if (scriptDraft.isNotEmpty()) {
                                TextButton(
                                    onClick = { onScriptDraftChange("") },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("clear_script_button")
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "مسح السكربت", modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("مسح")
                                }
                            }
                        }
                    }
                }
            }

            // 2. Playback Control Dashboard & Progress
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
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "لوحة التحكم والتقدم",
                                style = MaterialTheme.typography.titleMedium
                            )

                            val (statusLabel, statusColor) = when (runtimeState.status) {
                                AutoTypingStatus.RUNNING -> "جاري الكتابة" to semantic.success
                                AutoTypingStatus.PAUSED -> "متوقف مؤقتًا" to Color(0xFFFF9F0A)
                                AutoTypingStatus.COMPLETED -> "مكتمل" to MaterialTheme.colorScheme.primary
                                AutoTypingStatus.IDLE -> "جاهز" to MaterialTheme.colorScheme.onSurfaceVariant
                            }

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = statusColor.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(statusColor)
                                    )
                                    Text(
                                        text = statusLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = statusColor,
                                        modifier = Modifier.testTag("auto_typing_status_label")
                                    )
                                }
                            }
                        }

                        if (runtimeState.connectionLostPaused) {
                            Text(
                                text = "تم الإيقاف مؤقتًا تلقائيًا وحفظ موضع التوقف بعد الخروج من مربع الكتابة.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFF9F0A)
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "التقدم: $currentIndex / $totalUnits",
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.testTag("auto_typing_progress_text")
                                )
                                Text(
                                    text = "$progressPercent%",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            LinearProgressIndicator(
                                progress = { progressFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .testTag("auto_typing_progress_bar")
                            )
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onPlay,
                                enabled = scriptDraft.isNotEmpty() && runtimeState.status != AutoTypingStatus.RUNNING,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("auto_play_button")
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "تشغيل", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تشغيل")
                            }

                            FilledTonalButton(
                                onClick = onPause,
                                enabled = runtimeState.status == AutoTypingStatus.RUNNING,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("auto_pause_button")
                            ) {
                                Icon(Icons.Filled.Pause, contentDescription = "إيقاف مؤقت", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("إيقاف مؤقت")
                            }

                            FilledTonalButton(
                                onClick = onResume,
                                enabled = runtimeState.status == AutoTypingStatus.PAUSED && scriptDraft.isNotEmpty(),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("auto_resume_button")
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "استكمال", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("استكمال")
                            }

                            OutlinedButton(
                                onClick = onRestart,
                                enabled = scriptDraft.isNotEmpty(),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("auto_restart_button")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "إعادة من البداية", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("إعادة")
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = "الكلمة السرية",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "التحكم الصامت بالكلمة السرية: اكتب الكلمة داخل أي تطبيق للتشغيل، ثم اكتبها ثانية للإيقاف المؤقت، وثالثة للاستكمال من نفس الموضع دون ظهورها في النص.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedTextField(
                                    value = secretPhraseInput,
                                    onValueChange = { secretPhraseInput = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("secret_phrase_input"),
                                    singleLine = true,
                                    placeholder = { Text("الكلمة السرية") },
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Button(
                                    onClick = { onSaveSecretPhrase(secretPhraseInput) },
                                    enabled = isSecretPhraseValid && secretPhraseInput.trim() != settings.secretCommandPhrase,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .testTag("save_secret_phrase_button")
                                ) {
                                    Icon(Icons.Filled.Save, contentDescription = "حفظ كلمة السر", modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("حفظ كلمة السر")
                                }
                            }
                        }
                    }
                }
            }

            // 3. Typing Speed (MS) Card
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
                                contentDescription = "Typing Speed",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Typing Speed (MS)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = "يتحكم بالفاصل الزمني بين كل حرف أثناء الكتابة التلقائية فقط دون التأثير على سرعة استجابة الأزرار اليدوية.",
                            style = MaterialTheme.typography.bodySmall,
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
                                    text = "السرعة المختارة للكتابة التلقائية",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "${settings.autoTypingSpeedMs} ms / حرف",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("auto_active_speed_label")
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            KeyboardSettings.SPEED_PRESETS_MS.forEach { preset ->
                                val selected = settings.autoTypingSpeedMs == preset
                                FilterChip(
                                    selected = selected,
                                    onClick = { onAutoSpeedChange(preset) },
                                    label = {
                                        Text(
                                            text = "${preset}ms",
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    modifier = Modifier.testTag("auto_speed_preset_${preset}ms")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = customSpeedInput,
                                onValueChange = { txt ->
                                    if (txt.all(Char::isDigit) && txt.length <= 4) {
                                        customSpeedInput = txt
                                    }
                                },
                                label = { Text("سرعة مخصصة (ms)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                isError = customSpeedInput.isNotEmpty() && !isCustomSpeedValid,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auto_custom_speed_input")
                            )

                            Button(
                                onClick = { customSpeedValue?.let(onAutoSpeedChange) },
                                enabled = isCustomSpeedValid,
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .height(50.dp)
                                    .testTag("apply_auto_custom_speed_button")
                            ) {
                                Text("تطبيق")
                            }
                        }
                    }
                }
            }

            // 4. Paste Mode Card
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
                                imageVector = Icons.Filled.FlashOn,
                                contentDescription = "Paste Mode",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Paste Mode",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Enable Fast Paste",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "لصق الحروف المتكررة الطويلة مثل الضحكات (هههه...) دفعة واحدة مع الحفاظ على العدد والترتيب.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.fastPasteEnabled,
                                onCheckedChange = onFastPasteToggle,
                                modifier = Modifier.testTag("fast_paste_switch")
                            )
                        }

                        Text(
                            text = "الحد الأدنى لعدد التكرار لتفعيل اللصق السريع: ${settings.fastPasteMinRepeatCount}",
                            style = MaterialTheme.typography.labelLarge
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            KeyboardSettings.PASTE_THRESHOLD_PRESETS.forEach { count ->
                                val selected = settings.fastPasteMinRepeatCount == count
                                FilterChip(
                                    selected = selected,
                                    enabled = settings.fastPasteEnabled,
                                    onClick = { onFastPasteThresholdChange(count) },
                                    label = { Text("$count أحرف") },
                                    modifier = Modifier.testTag("paste_threshold_$count")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = customThresholdInput,
                                onValueChange = { txt ->
                                    if (txt.all(Char::isDigit) && txt.length <= 3) {
                                        customThresholdInput = txt
                                    }
                                },
                                label = { Text("عدد مخصص (${KeyboardSettings.MIN_PASTE_REPEAT}-${KeyboardSettings.MAX_PASTE_REPEAT})") },
                                singleLine = true,
                                enabled = settings.fastPasteEnabled,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                isError = customThresholdInput.isNotEmpty() && !isCustomThresholdValid,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("custom_paste_threshold_input")
                            )

                            Button(
                                onClick = { customThresholdValue?.let(onFastPasteThresholdChange) },
                                enabled = settings.fastPasteEnabled && isCustomThresholdValid,
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .height(50.dp)
                                    .testTag("apply_paste_threshold_button")
                            ) {
                                Text("تطبيق")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "الإرسال التلقائي بعد اللصق السريع",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "اختياري (مغلق افتراضيًا): يضغط زر الإرسال تلقائيًا بعد لصق المقطع المتكرر.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.autoSendAfterPaste,
                                enabled = settings.fastPasteEnabled,
                                onCheckedChange = onAutoSendAfterPasteToggle,
                                modifier = Modifier.testTag("auto_send_after_paste_switch")
                            )
                        }
                    }
                }
            }

            // 5. Live Keyboard Simulation & Built-in Test Area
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
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Keyboard,
                                    contentDescription = "Live Keyboard Simulation",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = "Live Keyboard Simulation",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "إظهار تفاعل وضغط الأزرار على الكيبورد بالتزامن مع الكتابة التلقائية.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = settings.liveSimulationEnabled,
                                onCheckedChange = onLiveSimulationToggle,
                                modifier = Modifier.testTag("live_simulation_switch")
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "منطقة اختبار السكربت المباشر",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (testAutoSendCount.intValue > 0) {
                                            Text(
                                                text = "إرسال: ${testAutoSendCount.intValue}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        if (testOutputState.value.isNotEmpty()) {
                                            TextButton(
                                                onClick = {
                                                    testOutputState.value = ""
                                                    testAutoSendCount.intValue = 0
                                                },
                                                modifier = Modifier.testTag("clear_auto_test_output_button")
                                            ) {
                                                Text("مسح الناتج")
                                            }
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = testOutputState.value,
                                    onValueChange = { testOutputState.value = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("auto_typing_test_output"),
                                    minLines = 3,
                                    maxLines = 6,
                                    placeholder = { Text("سيظهر هنا ناتج السكربت عند الضغط على تشغيل...") },
                                    shape = RoundedCornerShape(12.dp)
                                )

                                AndroidView(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .testTag("auto_typing_simulation_keyboard"),
                                    factory = { ctx ->
                                        AbdoKeyboardView(ctx).apply {
                                            setPreviewMode(true)
                                            applySettings(settings)
                                        }.also { created ->
                                            testKeyboardView = created
                                        }
                                    },
                                    update = { view ->
                                        if (runtimeState.status != AutoTypingStatus.RUNNING) {
                                            view.applySettings(settings)
                                        }
                                        if (testKeyboardView !== view) {
                                            testKeyboardView = view
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
