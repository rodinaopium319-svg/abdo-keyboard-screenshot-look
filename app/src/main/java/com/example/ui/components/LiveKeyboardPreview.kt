package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backspace
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.KeyboardLanguage
import com.example.data.KeyboardSettings
import com.example.data.ShortcutSnapshot
import com.example.engine.ShortcutExpander
import com.example.engine.TextTypingTarget
import com.example.ime.AbdoKeyboardView

@Composable
fun LiveKeyboardPreview(
    settings: KeyboardSettings,
    shortcutSnapshot: ShortcutSnapshot,
    onLanguageToggle: (KeyboardLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    var previewText by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val expander = remember(scope) { ShortcutExpander(scope) }

    val typingTarget = remember {
        object : TextTypingTarget {
            override fun getTextBeforeCursor(maxChars: Int): CharSequence {
                return if (previewText.length <= maxChars) {
                    previewText
                } else {
                    previewText.substring(previewText.length - maxChars)
                }
            }

            override fun deleteBeforeCursor(charCount: Int): Boolean {
                if (charCount <= 0 || previewText.isEmpty()) return false
                val remove = minOf(charCount, previewText.length)
                previewText = previewText.dropLast(remove)
                return true
            }

            override fun commitUnit(text: String): Boolean {
                previewText += text
                return true
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "معاينة حية للكيبورد",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = previewText.ifEmpty { "اضغط على الأزرار للتجربة المباشرة..." },
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (previewText.isEmpty()) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("preview_output_text")
                    )
                }
                if (previewText.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            expander.cancelActiveExpansion()
                            previewText = ""
                        },
                        modifier = Modifier.testTag("clear_preview_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Backspace,
                            contentDescription = "مسح المعاينة"
                        )
                    }
                }
            }

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp))
                    .testTag("live_keyboard_android_view"),
                factory = { ctx ->
                    AbdoKeyboardView(ctx).apply {
                        setPreviewMode(true)
                        applySettings(settings)
                        listener = object : AbdoKeyboardView.Listener {
                            override fun onCommitText(text: String) {
                                expander.cancelActiveExpansion()
                                previewText += text
                            }

                            override fun onPaste() = Unit

                            override fun onFastCommitText(text: String) {
                                expander.cancelActiveExpansion()
                                previewText += text
                            }

                            override fun onBackspace() {
                                expander.cancelActiveExpansion()
                                if (previewText.isNotEmpty()) {
                                    previewText = previewText.dropLast(1)
                                }
                            }

                            override fun onSpace() {
                                val expanded = expander.tryExpandOnSpace(
                                    target = typingTarget,
                                    snapshot = shortcutSnapshot,
                                    caseInsensitive = settings.caseInsensitiveShortcuts,
                                    intervalMs = settings.typingSpeedMs.toLong()
                                )
                                if (!expanded) {
                                    previewText += " "
                                }
                            }

                            override fun onEnter() {
                                expander.cancelActiveExpansion()
                                previewText += " ↵ "
                            }

                            override fun onLanguageToggle(newLanguage: KeyboardLanguage) {
                                onLanguageToggle(newLanguage)
                            }

                            override fun onOpenSettings() = Unit

                            override fun onStopMacro() {
                                expander.cancelActiveExpansion()
                            }
                        }
                    }
                },
                update = { view ->
                    view.applySettings(settings)
                }
            )
        }
    }
}
