package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Shortcut
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Shortcut
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.KeyboardTheme
import com.example.data.ShortcutSnapshot
import com.example.ui.AppTab
import com.example.ui.MainViewModel
import com.example.ui.UiEvent
import com.example.ui.screens.AutoTypingScreen
import com.example.ui.screens.DesignScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ShortcutsScreen
import com.example.ui.screens.SpeedScreen
import com.example.ui.theme.AbdoPoliceTheme
import com.example.util.ImeStatusHelper
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            AbdoPoliceTheme(darkTheme = settings.theme == KeyboardTheme.DARK) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    AbdoPoliceAppContent(viewModel = viewModel)
                }
            }
        }
    }
}

private data class NavDestination(
    val tab: AppTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AbdoPoliceAppContent(viewModel: MainViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val shortcuts by viewModel.shortcuts.collectAsStateWithLifecycle()
    val imeStatus by viewModel.imeStatus.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val scriptDraft by viewModel.scriptDraft.collectAsStateWithLifecycle()
    val scriptState by viewModel.scriptState.collectAsStateWithLifecycle()
    val autoTypingState by viewModel.autoTypingState.collectAsStateWithLifecycle()

    val shortcutSnapshot = remember(shortcuts) { ShortcutSnapshot.fromEntities(shortcuts) }
    val activeShortcutCount = remember(shortcuts) { shortcuts.count { it.isEnabled } }

    var currentTab by rememberSaveable { mutableStateOf(AppTab.HOME) }

    val destinations = remember {
        listOf(
            NavDestination(AppTab.HOME, "الرئيسية", Icons.Filled.Home, Icons.Outlined.Home),
            NavDestination(AppTab.SHORTCUTS, "الاختصارات", Icons.Filled.Shortcut, Icons.Outlined.Shortcut),
            NavDestination(AppTab.AUTO_TYPING, "Auto Typing", Icons.Filled.PlayCircle, Icons.Outlined.PlayCircle),
            NavDestination(AppTab.SPEED, "السرعة", Icons.Filled.Speed, Icons.Outlined.Speed),
            NavDestination(AppTab.DESIGN, "التصميم", Icons.Filled.Palette, Icons.Outlined.Palette)
        )
    }

    // Refresh IME enabled/default status when returning from System Settings or IME picker
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshImeStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Export JSON file via Storage Access Framework (zero permissions needed)
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = viewModel.buildExportJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Cannot open output stream")
                }.onSuccess {
                    snackbarHostState.showSnackbar("تم تصدير ملف الاختصارات بنجاح")
                }.onFailure { err ->
                    snackbarHostState.showSnackbar("تعذر التصدير: ${err.localizedMessage ?: "خطأ"}")
                }
            }
        }
    }

    // Import JSON file via Storage Access Framework (zero permissions needed)
    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error("Cannot open input stream")
                }.onSuccess { rawJson ->
                    viewModel.importJson(rawJson, replaceExisting = false)
                }.onFailure { err ->
                    snackbarHostState.showSnackbar("تعذر قراءة الملف: ${err.localizedMessage ?: "خطأ"}")
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.text)
                is UiEvent.CopyJsonToClipboard -> {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("AbDo iL PoLiCe Shortcuts", event.json))
                    snackbarHostState.showSnackbar("تم نسخ JSON الاختصارات إلى الحافظة")
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        val title = when (currentTab) {
                            AppTab.HOME -> "AbDo iL PoLiCe"
                            AppTab.SHORTCUTS -> "إدارة الاختصارات"
                            AppTab.AUTO_TYPING -> "Auto Typing"
                            AppTab.SPEED -> "سرعة الكتابة"
                            AppTab.DESIGN -> "تخصيص الكيبورد"
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                )
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        destinations.forEach { dest ->
                            val selected = currentTab == dest.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = dest.tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(dest.tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail {
                        destinations.forEach { dest ->
                            val selected = currentTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = dest.tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.tab.tag)
                            )
                        }
                    }
                }

                when (currentTab) {
                    AppTab.HOME -> HomeScreen(
                        imeStatus = imeStatus,
                        settings = settings,
                        activeShortcutCount = activeShortcutCount,
                        onEnableKeyboardClick = { ImeStatusHelper.openInputMethodSettings(context) },
                        onSelectDefaultClick = { ImeStatusHelper.showInputMethodPicker(context) },
                        onRefreshStatus = { viewModel.refreshImeStatus() },
                        onNavigateToTab = { currentTab = it },
                        modifier = Modifier.weight(1f)
                    )

                    AppTab.SHORTCUTS -> ShortcutsScreen(
                        shortcuts = shortcuts,
                        searchQuery = searchQuery,
                        typingSpeedMs = settings.typingSpeedMs,
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onSaveShortcut = viewModel::saveShortcut,
                        onToggleEnabled = viewModel::toggleShortcutEnabled,
                        onDeleteShortcut = viewModel::deleteShortcut,
                        onExportJsonFileClick = {
                            exportJsonLauncher.launch("abdo_police_shortcuts.json")
                        },
                        onCopyJsonClick = viewModel::copyExportJson,
                        onImportJsonFileClick = {
                            importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        onImportJsonText = viewModel::importJson,
                        modifier = Modifier.weight(1f)
                    )

                    AppTab.AUTO_TYPING -> AutoTypingScreen(
                        scriptDraft = scriptDraft,
                        scriptState = scriptState,
                        runtimeState = autoTypingState,
                        settings = settings,
                        onScriptDraftChange = viewModel::updateScriptDraft,
                        onSaveScript = viewModel::saveScriptNow,
                        onSaveSecretPhrase = viewModel::setSecretCommandPhrase,
                        onScriptFieldFocusChange = viewModel::setScriptFieldFocused,
                        onPlay = viewModel::startAutoTyping,
                        onPause = viewModel::pauseAutoTyping,
                        onResume = viewModel::resumeAutoTyping,
                        onRestart = viewModel::restartAutoTyping,
                        onAutoSpeedChange = viewModel::setAutoTypingSpeedMs,
                        onFastPasteToggle = viewModel::setFastPasteEnabled,
                        onFastPasteThresholdChange = viewModel::setFastPasteMinRepeatCount,
                        onAutoSendAfterPasteToggle = viewModel::setAutoSendAfterPaste,
                        onLiveSimulationToggle = viewModel::setLiveSimulationEnabled,
                        onAttachFallbackTarget = viewModel::attachFallbackTestTarget,
                        onDetachFallbackTarget = viewModel::detachFallbackTestTarget,
                        modifier = Modifier.weight(1f)
                    )

                    AppTab.SPEED -> SpeedScreen(
                        settings = settings,
                        onSelectSpeedMs = viewModel::setTypingSpeed,
                        onToggleCaseInsensitive = viewModel::setCaseInsensitiveShortcuts,
                        modifier = Modifier.weight(1f)
                    )

                    AppTab.DESIGN -> DesignScreen(
                        settings = settings,
                        shortcutSnapshot = shortcutSnapshot,
                        onSelectTheme = viewModel::setTheme,
                        onHeightChange = viewModel::setKeyboardHeight,
                        onWidthChange = viewModel::setKeyboardWidthPercent,
                        onKeyScaleChange = viewModel::setKeySizeScale,
                        onFontSizeChange = viewModel::setFontSizeSp,
                        onClarityChange = viewModel::setLetterClarity,
                        onHapticToggle = viewModel::setHapticEnabled,
                        onKeyPopupToggle = viewModel::setKeyPopupEnabled,
                        onLanguageToggle = viewModel::setActiveLanguage,
                        onResetDefaults = viewModel::resetAppearanceDefaults,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
