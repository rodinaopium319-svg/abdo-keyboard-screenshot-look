package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.KeyboardLanguage
import com.example.data.KeyboardSettings
import com.example.data.KeyboardTheme
import com.example.data.ShortcutSnapshot
import com.example.ui.components.LiveKeyboardPreview
import kotlin.math.roundToInt

@Composable
fun DesignScreen(
    settings: KeyboardSettings,
    shortcutSnapshot: ShortcutSnapshot,
    onSelectTheme: (KeyboardTheme) -> Unit,
    onHeightChange: (Int) -> Unit,
    onWidthChange: (Int) -> Unit,
    onKeyScaleChange: (Float) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onClarityChange: (Int) -> Unit,
    onHapticToggle: (Boolean) -> Unit,
    onKeyPopupToggle: (Boolean) -> Unit,
    onLanguageToggle: (KeyboardLanguage) -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .testTag("design_lazy_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live WYSIWYG iPhone Keyboard Preview
            item {
                LiveKeyboardPreview(
                    settings = settings,
                    shortcutSnapshot = shortcutSnapshot,
                    onLanguageToggle = onLanguageToggle
                )
            }

            // Theme Picker (Dark Black vs Light White)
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
                        Text(
                            text = "ثيم الكيبورد (تصميم iPhone)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ThemeChoiceCard(
                                title = "Dark Mode",
                                subtitle = "أسود ليلي",
                                icon = Icons.Filled.DarkMode,
                                previewBg = Color(0xFF0A0A0C),
                                previewKey = Color(0xFF2C2C2E),
                                selected = settings.theme == KeyboardTheme.DARK,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_dark_card"),
                                onClick = { onSelectTheme(KeyboardTheme.DARK) }
                            )
                            ThemeChoiceCard(
                                title = "Light Mode",
                                subtitle = "أبيض كلاسيكي",
                                icon = Icons.Filled.LightMode,
                                previewBg = Color(0xFFD1D3D9),
                                previewKey = Color(0xFFFFFFFF),
                                selected = settings.theme == KeyboardTheme.LIGHT,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_light_card"),
                                onClick = { onSelectTheme(KeyboardTheme.LIGHT) }
                            )
                        }
                    }
                }
            }

            // Dimensions & Typography Customization
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "تخصيص الأبعاد والوضوح",
                            style = MaterialTheme.typography.titleMedium
                        )

                        CustomizationSlider(
                            label = "ارتفاع الكيبورد",
                            valueText = "${settings.keyboardHeightDp} dp",
                            value = settings.keyboardHeightDp.toFloat(),
                            range = KeyboardSettings.MIN_HEIGHT_DP.toFloat()..KeyboardSettings.MAX_HEIGHT_DP.toFloat(),
                            testTag = "slider_height",
                            onValueChange = { onHeightChange(it.roundToInt()) }
                        )

                        CustomizationSlider(
                            label = "عرض الكيبورد",
                            valueText = "${settings.keyboardWidthPercent}%",
                            value = settings.keyboardWidthPercent.toFloat(),
                            range = KeyboardSettings.MIN_WIDTH_PERCENT.toFloat()..KeyboardSettings.MAX_WIDTH_PERCENT.toFloat(),
                            testTag = "slider_width",
                            onValueChange = { onWidthChange(it.roundToInt()) }
                        )

                        CustomizationSlider(
                            label = "حجم الأزرار",
                            valueText = "${(settings.keySizeScale * 100).roundToInt()}%",
                            value = settings.keySizeScale,
                            range = KeyboardSettings.MIN_KEY_SCALE..KeyboardSettings.MAX_KEY_SCALE,
                            testTag = "slider_key_size",
                            onValueChange = { onKeyScaleChange((it * 100).roundToInt() / 100f) }
                        )

                        CustomizationSlider(
                            label = "حجم الخط",
                            valueText = "${settings.fontSizeSp.roundToInt()} sp",
                            value = settings.fontSizeSp,
                            range = KeyboardSettings.MIN_FONT_SP..KeyboardSettings.MAX_FONT_SP,
                            testTag = "slider_font_size",
                            onValueChange = { onFontSizeChange(it.roundToInt().toFloat()) }
                        )

                        // Letter Clarity Selector
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "وضوح الحروف",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val clarityOptions = listOf(1 to "خفيف", 2 to "متوسط", 3 to "واضح جدًا")
                                clarityOptions.forEach { (level, title) ->
                                    FilterChip(
                                        selected = settings.letterClarity == level,
                                        onClick = { onClarityChange(level) },
                                        label = { Text(title) },
                                        modifier = Modifier.testTag("clarity_chip_$level")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Interaction Toggles & Reset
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text("اهتزاز خفيف عند اللمس", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "استجابة لمسية سريعة عند الضغط على الأزرار",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.hapticEnabled,
                                onCheckedChange = onHapticToggle
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("نافذة تكبير الحرف (iPhone)", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "إظهار الحرف المكبّر أعلى الإصبع أثناء اللمس",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.keyPopupEnabled,
                                onCheckedChange = onKeyPopupToggle
                            )
                        }

                        OutlinedButton(
                            onClick = onResetDefaults,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reset_design_button")
                        ) {
                            Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("استعادة الإعدادات الافتراضية")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeChoiceCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    previewBg: Color,
    previewKey: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
        }
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(previewBg)
                    .padding(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(5) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(22.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(previewKey)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomizationSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.testTag(testTag)
        )
    }
}
