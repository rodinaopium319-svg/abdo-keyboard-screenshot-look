package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Shortcut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ShortcutEntity
import com.example.engine.TextUnitSplitter

@Composable
fun ShortcutsScreen(
    shortcuts: List<ShortcutEntity>,
    searchQuery: String,
    typingSpeedMs: Int,
    onSearchQueryChange: (String) -> Unit,
    onSaveShortcut: (id: Long?, trigger: String, replacement: String, enabled: Boolean) -> Unit,
    onToggleEnabled: (id: Long, enabled: Boolean) -> Unit,
    onDeleteShortcut: (ShortcutEntity) -> Unit,
    onExportJsonFileClick: () -> Unit,
    onCopyJsonClick: () -> Unit,
    onImportJsonFileClick: () -> Unit,
    onImportJsonText: (rawJson: String, replaceExisting: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingTarget by remember { mutableStateOf<ShortcutEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showPasteJsonDialog by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<ShortcutEntity?>(null) }

    val filtered = remember(shortcuts, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) shortcuts
        else shortcuts.filter {
            it.trigger.contains(q, ignoreCase = true) ||
                it.replacement.contains(q, ignoreCase = true)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("shortcuts_search_input"),
                placeholder = { Text("ابحث في الاختصارات أو الجمل...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // JSON Import / Export Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onImportJsonFileClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_json_file_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("استيراد JSON", maxLines = 1)
                }

                FilledTonalButton(
                    onClick = onExportJsonFileClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_json_file_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("تصدير JSON", maxLines = 1)
                }

                IconButton(
                    onClick = { showPasteJsonDialog = true },
                    modifier = Modifier.testTag("paste_json_button")
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = "لصق JSON")
                }

                IconButton(
                    onClick = onCopyJsonClick,
                    modifier = Modifier.testTag("copy_json_button")
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = "نسخ JSON")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 72.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shortcut,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = if (shortcuts.isEmpty()) {
                                "لا توجد اختصارات محفوظة بعد"
                            } else {
                                "لا توجد نتائج مطابقة للبحث"
                            },
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "أضف اختصارًا مثل MS0 وسيتم استبداله تلقائيًا حرفًا حرفًا عند الضغط على المسافة.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (shortcuts.isEmpty()) {
                            Button(
                                onClick = {
                                    editingTarget = null
                                    showAddDialog = true
                                },
                                modifier = Modifier.testTag("empty_add_shortcut_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("إضافة أول اختصار")
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filtered, key = { it.id }) { item ->
                        ShortcutCard(
                            item = item,
                            typingSpeedMs = typingSpeedMs,
                            onToggle = { enabled -> onToggleEnabled(item.id, enabled) },
                            onEdit = {
                                editingTarget = item
                                showAddDialog = true
                            },
                            onDelete = { deleteCandidate = item }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingTarget = null
                showAddDialog = true
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .testTag("add_shortcut_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "إضافة اختصار")
        }
    }

    if (showAddDialog) {
        ShortcutEditorDialog(
            initial = editingTarget,
            onDismiss = { showAddDialog = false },
            onSave = { trigger, replacement ->
                onSaveShortcut(editingTarget?.id, trigger, replacement, editingTarget?.isEnabled ?: true)
                showAddDialog = false
            }
        )
    }

    if (showPasteJsonDialog) {
        PasteJsonImportDialog(
            onDismiss = { showPasteJsonDialog = false },
            onImport = { jsonText, replaceAll ->
                onImportJsonText(jsonText, replaceAll)
                showPasteJsonDialog = false
            }
        )
    }

    deleteCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("حذف الاختصار") },
            text = { Text("هل تريد حذف الاختصار \"${target.trigger}\" نهائيًا؟") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteShortcut(target)
                        deleteCandidate = null
                    },
                    modifier = Modifier.testTag("confirm_delete_shortcut_button")
                ) {
                    Text("حذف")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text("إلغاء")
                }
            }
        )
    }
}

@Composable
private fun ShortcutCard(
    item: ShortcutEntity,
    typingSpeedMs: Int,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val charCount = remember(item.replacement) {
        TextUnitSplitter.splitCodePoints(item.replacement).size
    }
    val estMs = (charCount - 1).coerceAtLeast(0) * typingSpeedMs

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shortcut_card_${item.trigger}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = item.trigger,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("edit_shortcut_${item.trigger}")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "تعديل")
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_shortcut_${item.trigger}")
                    ) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = "حذف",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                    Switch(
                        checked = item.isEnabled,
                        onCheckedChange = onToggle
                    )
                }
            }

            Text(
                text = item.replacement,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = "$charCount حرف • زمن الكتابة التقريبي: ${estMs}ms",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ShortcutEditorDialog(
    initial: ShortcutEntity?,
    onDismiss: () -> Unit,
    onSave: (trigger: String, replacement: String) -> Unit
) {
    var trigger by remember(initial) { mutableStateOf(initial?.trigger ?: "") }
    var replacement by remember(initial) { mutableStateOf(initial?.replacement ?: "") }
    val triggerHasSpace = trigger.any(Char::isWhitespace)
    val canSave = trigger.trim().isNotEmpty() && !triggerHasSpace && replacement.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initial == null) "إضافة اختصار جديد" else "تعديل الاختصار")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = trigger,
                    onValueChange = { trigger = it },
                    label = { Text("الاختصار (مثال: MS0)") },
                    singleLine = true,
                    isError = triggerHasSpace,
                    supportingText = if (triggerHasSpace) {
                        { Text("الاختصار يجب أن يكون بدون مسافات") }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shortcut_trigger_input")
                )

                OutlinedTextField(
                    value = replacement,
                    onValueChange = { replacement = it },
                    label = { Text("النص البديل (الجملة الكاملة)") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shortcut_replacement_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(trigger, replacement) },
                enabled = canSave,
                modifier = Modifier.testTag("save_shortcut_button")
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@Composable
private fun PasteJsonImportDialog(
    onDismiss: () -> Unit,
    onImport: (jsonText: String, replaceExisting: Boolean) -> Unit
) {
    var jsonInput by remember { mutableStateOf("") }
    var replaceExisting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("استيراد اختصارات من JSON") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "الصق نص JSON هنا (يدعم صيغة مصفوفة الاختصارات أو صيغة { \"MS0\": \"النص\" }).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = jsonInput,
                    onValueChange = { jsonInput = it },
                    minLines = 5,
                    maxLines = 9,
                    placeholder = { Text("{\"MS0\": \"مرحبًا بكم في AbDo iL PoLiCe\"}") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_json_input")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = replaceExisting,
                        onCheckedChange = { replaceExisting = it }
                    )
                    Text(
                        text = "استبدال جميع الاختصارات الحالية",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(jsonInput, replaceExisting) },
                enabled = jsonInput.isNotBlank(),
                modifier = Modifier.testTag("confirm_paste_json_button")
            ) {
                Text("استيراد")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}
