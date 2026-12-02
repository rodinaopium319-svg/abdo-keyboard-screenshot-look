package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Shortcut
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.KeyboardSettings
import com.example.data.KeyboardTheme
import com.example.ui.AppTab
import com.example.ui.theme.LocalSemanticColors
import com.example.util.ImeSystemStatus

@Composable
fun HomeScreen(
    imeStatus: ImeSystemStatus,
    settings: KeyboardSettings,
    activeShortcutCount: Int,
    onEnableKeyboardClick: () -> Unit,
    onSelectDefaultClick: () -> Unit,
    onRefreshStatus: () -> Unit,
    onNavigateToTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalSemanticColors.current
    var testPadText by remember { mutableStateOf("") }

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
            // Hero Header Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    semantic.navyBanner,
                                    semantic.navyBannerSecondary
                                )
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = "AbDo iL PoLiCe",
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "AbDo iL PoLiCe",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = "كيبورد عربي وإنجليزي سريع بتصميم iPhone",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusBadgePill(
                                text = if (imeStatus.isEnabled) "مفعّل" else "غير مفعّل",
                                active = imeStatus.isEnabled,
                                activeColor = semantic.success
                            )
                            StatusBadgePill(
                                text = if (imeStatus.isDefault) "كيبورد افتراضي" else "ليس الافتراضي",
                                active = imeStatus.isDefault,
                                activeColor = semantic.success
                            )
                        }
                    }
                }
            }

            // Activation Steps
            item {
                Text(
                    text = "تفعيل الكيبورد والاستخدام الفوري",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            item {
                ActivationStepCard(
                    stepNumber = "1",
                    title = "تفعيل كيبورد AbDo iL PoLiCe",
                    subtitle = if (imeStatus.isEnabled) {
                        "تم تفعيل الكيبورد بنجاح في إعدادات النظام"
                    } else {
                        "افتح إعدادات لوحة المفاتيح وقم بتفعيل AbDo iL PoLiCe"
                    },
                    isCompleted = imeStatus.isEnabled,
                    buttonLabel = if (imeStatus.isEnabled) "إعدادات النظام" else "تفعيل الكيبورد",
                    icon = Icons.Filled.Settings,
                    testTag = "enable_keyboard_button",
                    onClick = onEnableKeyboardClick
                )
            }

            item {
                ActivationStepCard(
                    stepNumber = "2",
                    title = "اختيار Abdo Police ككيبورد افتراضي",
                    subtitle = if (imeStatus.isDefault) {
                        "AbDo iL PoLiCe هو الكيبورد الأساسي حاليًا"
                    } else {
                        "اختر AbDo iL PoLiCe من قائمة لوحات المفاتيح ليصبح الافتراضي"
                    },
                    isCompleted = imeStatus.isDefault,
                    buttonLabel = if (imeStatus.isDefault) "تبديل الكيبورد" else "اختيار كافتراضي",
                    icon = Icons.Filled.Keyboard,
                    testTag = "select_default_keyboard_button",
                    onClick = onSelectDefaultClick
                )
            }

            // Quick Stats Grid
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickMetricCard(
                        title = "الاختصارات",
                        value = "$activeShortcutCount",
                        icon = Icons.Outlined.Shortcut,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("metric_shortcuts"),
                        onClick = { onNavigateToTab(AppTab.SHORTCUTS) }
                    )
                    QuickMetricCard(
                        title = "سرعة الكتابة",
                        value = "${settings.typingSpeedMs}ms",
                        icon = Icons.Outlined.Speed,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("metric_speed"),
                        onClick = { onNavigateToTab(AppTab.SPEED) }
                    )
                    QuickMetricCard(
                        title = "المظهر",
                        value = if (settings.theme == KeyboardTheme.DARK) "أسود" else "أبيض",
                        icon = Icons.Outlined.Palette,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("metric_theme"),
                        onClick = { onNavigateToTab(AppTab.DESIGN) }
                    )
                }
            }

            // External USB OTG & Bluetooth Keyboard Status
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Usb,
                                    contentDescription = "الكيبورد الخارجي",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "الكيبورد الخارجي (USB OTG / Bluetooth)",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            TextButton(
                                onClick = onRefreshStatus,
                                modifier = Modifier.testTag("refresh_status_button")
                            ) {
                                Text("تحديث")
                            }
                        }

                        val connected = imeStatus.connectedExternalKeyboards
                        if (connected.isEmpty()) {
                            Text(
                                text = "لا يوجد كيبورد خارجي متصل حاليًا. عند توصيل كيبورد USB OTG أو Bluetooth واختيار AbDo iL PoLiCe، ستعمل الاختصارات بنفس السرعة والنظام تلقائيًا.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            connected.forEach { device ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(semantic.success)
                                    )
                                    Text(
                                        text = "متصل: ${device.name}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = semantic.success
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live Test Pad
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = "ساحة الاختبار",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "ساحة الاختبار المباشر",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = "اكتب هنا بالكيبورد (أو بالكيبورد الخارجي) ثم اضغط المسافة بعد أي اختصار لتجربة الكتابة حرفًا حرفًا.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = testPadText,
                            onValueChange = { testPadText = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("live_test_input"),
                            minLines = 3,
                            maxLines = 6,
                            placeholder = { Text("جرّب الكتابة أو كتابة اختصار ثم مسافة...") },
                            shape = RoundedCornerShape(14.dp)
                        )
                        if (testPadText.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = { testPadText = "" },
                                    modifier = Modifier.testTag("clear_test_pad_button")
                                ) {
                                    Text("مسح النص")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadgePill(
    text: String,
    active: Boolean,
    activeColor: Color
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (active) activeColor.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.12f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (active) activeColor else Color.White.copy(alpha = 0.6f))
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White
            )
        }
    }
}

@Composable
private fun ActivationStepCard(
    stepNumber: String,
    title: String,
    subtitle: String,
    isCompleted: Boolean,
    buttonLabel: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    val semantic = LocalSemanticColors.current
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(
                        if (isCompleted) semantic.success.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.primaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isCompleted) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "مكتمل",
                        tint = semantic.success
                    )
                } else {
                    Text(
                        text = stepNumber,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isCompleted) {
                FilledTonalButton(
                    onClick = onClick,
                    modifier = Modifier.testTag(testTag)
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(buttonLabel)
                }
            } else {
                Button(
                    onClick = onClick,
                    modifier = Modifier.testTag(testTag)
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(buttonLabel)
                }
            }
        }
    }
}

@Composable
private fun QuickMetricCard(
    title: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
