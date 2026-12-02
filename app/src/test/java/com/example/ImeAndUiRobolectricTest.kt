package com.example

import android.content.Context
import android.os.Looper
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.KeyboardTheme
import com.example.data.ShortcutEntity
import com.example.data.ShortcutJsonCodec
import com.example.data.ShortcutRepository
import com.example.ime.AbdoPoliceImeService
import com.example.ui.MainViewModel
import com.example.ui.theme.AbdoPoliceTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ImeAndUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var inMemoryDb: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        inMemoryDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        inMemoryDb.close()
    }

    @Test
    fun `json codec exports and imports structured and map formats`() {
        val source = listOf(
            ShortcutEntity(id = 1, trigger = "MS0", replacement = "جملة طويلة للاختبار", isEnabled = true),
            ShortcutEntity(id = 2, trigger = "brb", replacement = "سأعود قريبًا", isEnabled = false)
        )

        val json = ShortcutJsonCodec.exportToJson(source)
        val parsed = ShortcutJsonCodec.importFromJson(json).getOrThrow()
        assertEquals(2, parsed.size)
        assertEquals("MS0", parsed[0].trigger)
        assertEquals("جملة طويلة للاختبار", parsed[0].replacement)
        assertTrue(parsed[0].isEnabled)
        assertFalse(parsed[1].isEnabled)

        val mapImport = ShortcutJsonCodec.importFromJson("""{"MS0":"رد سريع","hi":"أهلًا وسهلًا"}""").getOrThrow()
        assertEquals(2, mapImport.size)
        assertEquals("رد سريع", mapImport[0].replacement)
    }

    @Test
    fun `room repository persists and reloads shortcuts`() = runBlocking {
        val repo = ShortcutRepository(inMemoryDb.shortcutDao())
        repo.upsertShortcut(trigger = "MS0", replacement = "مرحبًا بكم")
        repo.refreshSnapshot()

        val match = repo.snapshot.exactMap["MS0"]
        assertEquals("مرحبًا بكم", match?.replacement)

        val exported = repo.exportJson()
        assertTrue(exported.contains("MS0"))
        assertTrue(exported.contains("مرحبًا بكم"))
    }

    @Test
    fun `external hardware keyboard space expands shortcut via ImeService`() {
        val app = context as AbdoPoliceApplication
        runBlocking {
            app.shortcutRepository.upsertShortcut(trigger = "MS0", replacement = "Abdo")
            app.settingsRepository.updateSettings { it.copy(typingSpeedMs = 1) }
            app.shortcutRepository.refreshSnapshot()
        }

        val editText = EditText(context)
        val editorInfo = EditorInfo()
        val ic = editText.onCreateInputConnection(editorInfo)
        ic.commitText("MS0", 1)
        assertEquals("MS0", editText.text.toString())

        val controller = Robolectric.buildService(AbdoPoliceImeService::class.java).create()
        val service = controller.get()

        @Suppress("DEPRECATION")
        service.onCreateInputMethodInterface().startInput(ic, editorInfo)

        // Pressing Space on external USB/Bluetooth keyboard triggers MS0 expansion and consumes Space
        val spaceDown = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE)
        val consumed = service.onKeyDown(KeyEvent.KEYCODE_SPACE, spaceDown)
        assertTrue(consumed)

        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))

        assertEquals("Abdo", editText.text.toString())

        // Non-matching word + Space must NOT be consumed
        ic.commitText("X", 1)
        val spaceAfterNonShortcut = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE)
        assertFalse(service.onKeyDown(KeyEvent.KEYCODE_SPACE, spaceAfterNonShortcut))
    }

    @Test
    fun `app ui navigation and shortcut creation flow works`() {
        val app = context as AbdoPoliceApplication
        val viewModel = MainViewModel(app)

        composeTestRule.setContent {
            AbdoPoliceTheme(darkTheme = true) {
                AbdoPoliceAppContent(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // Home screen activation buttons visible
        composeTestRule.onNodeWithTag("enable_keyboard_button").assertIsDisplayed()

        // Navigate to Shortcuts tab and add MS0
        composeTestRule.onNodeWithTag("tab_shortcuts").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_shortcut_fab").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("shortcut_trigger_input").performTextInput("MS1")
        composeTestRule.onNodeWithTag("shortcut_replacement_input").performTextInput("أهلاً بكم")
        composeTestRule.onNodeWithTag("save_shortcut_button").performClick()

        composeTestRule.waitUntil(timeoutMillis = 5000) {
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.shortcuts.value.any { it.trigger == "MS1" }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("shortcut_card_MS1").assertIsDisplayed()

        // Navigate to Speed tab and select 20ms
        composeTestRule.onNodeWithTag("tab_speed").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("speed_preset_20ms").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.settings.value.typingSpeedMs == 20
        }
        assertEquals(20, viewModel.settings.value.typingSpeedMs)

        // Navigate to Design tab and switch to Light theme
        composeTestRule.onNodeWithTag("tab_design").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("design_lazy_list")
            .performScrollToNode(hasTestTag("theme_light_card"))
        composeTestRule.onNodeWithTag("theme_light_card").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3000) {
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.settings.value.theme == KeyboardTheme.LIGHT
        }
        assertEquals(KeyboardTheme.LIGHT, viewModel.settings.value.theme)
    }
}
