package cu.axel.smartdock.services

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.view.KeyEvent
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import cu.axel.smartdock.models.App
import cu.axel.smartdock.models.AppTask
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KeyboardShortcutHandlerTest {

    private lateinit var handler: KeyboardShortcutHandler
    private lateinit var callbacks: KeyboardShortcutHandler.Callbacks
    private val topTask = AppTask(12, "Termux", "com.termux", ColorDrawable(0))

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit(commit = true) {
            clear()
            putBoolean("enable_open_terminal", true)
            putString("app_terminal", "com.termux")
            putString("app_music", "")
        }
        callbacks = mockk(relaxed = true)
        every { callbacks.getTopTask() } returns topTask
        handler = KeyboardShortcutHandler(prefs, callbacks)
    }

    private fun keyUp(keyCode: Int, metaState: Int = 0): KeyEvent =
        KeyEvent(0, 0, KeyEvent.ACTION_UP, keyCode, 0, metaState)

    @Test
    fun altShortcuts_dispatchResizeNewInstanceDisplayMoveAndIgnoreEmptyAppPrefs() {
        assertTrue(handler.handleKeyEvent(keyUp(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.META_ALT_ON)))
        verify(exactly = 1) { callbacks.resizeTask("tiled-left", topTask) }

        assertTrue(
            handler.handleKeyEvent(
                keyUp(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.META_ALT_ON or KeyEvent.META_SHIFT_ON)
            )
        )
        verify(exactly = 1) { callbacks.launchTaskNewInstance("tiled-right", "com.termux", false) }

        assertTrue(
            handler.handleKeyEvent(
                keyUp(KeyEvent.KEYCODE_2, KeyEvent.META_ALT_ON or KeyEvent.META_SHIFT_ON)
            )
        )
        verify(exactly = 1) { callbacks.moveTaskToDisplayIndex("com.termux", 1) }

        assertTrue(handler.handleKeyEvent(keyUp(KeyEvent.KEYCODE_T, KeyEvent.META_ALT_ON)))
        verify(exactly = 1) { callbacks.launchPackage("com.termux") }

        // Empty app_music preference must not fire launchPackage("")
        assertFalse(handler.handleKeyEvent(keyUp(KeyEvent.KEYCODE_M, KeyEvent.META_ALT_ON)))
        verify(exactly = 0) { callbacks.launchPackage("") }
    }

    @Test
    fun directShortcuts_dispatchBackSplitMenuAndIgnoreKeyDown() {
        assertFalse(handler.handleKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_META_LEFT)))

        assertTrue(handler.handleKeyEvent(keyUp(KeyEvent.KEYCODE_META_LEFT)))
        verify(exactly = 1) { callbacks.toggleAppMenu() }

        assertTrue(handler.handleKeyEvent(keyUp(KeyEvent.KEYCODE_CTRL_RIGHT)))
        verify(exactly = 1) {
            callbacks.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }

        assertTrue(handler.handleKeyEvent(keyUp(KeyEvent.KEYCODE_F10)))
        verify(exactly = 1) {
            callbacks.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
        }
    }

    @Test
    fun escapeKey_consumesEventOnlyWhenOverlayDismissed() {
        every { callbacks.dismissActiveOverlay() } returns false
        assertFalse(handler.handleKeyEvent(keyUp(KeyEvent.KEYCODE_ESCAPE)))

        every { callbacks.dismissActiveOverlay() } returns true
        assertTrue(handler.handleKeyEvent(keyUp(KeyEvent.KEYCODE_ESCAPE)))
        verify(exactly = 2) { callbacks.dismissActiveOverlay() }
    }

    @Test
    fun resolveSearchEnterAction_launchesTopMatchOrCalcAndWebSearchesOnShiftOrNoMatch() {
        val termux = App("Termux", "com.termux", ColorDrawable(0))
        val calc = App("42.0", "cu.axel.smartdock.calc", ColorDrawable(0))

        // Enter with matched app launches top app
        assertEquals(
            SearchEnterAction.LaunchApp(termux),
            resolveSearchEnterAction("ter", shiftPressed = false, firstMatch = termux)
        )
        // Enter with calculator result selects calc entry (copies result via onAppClicked)
        assertEquals(
            SearchEnterAction.LaunchApp(calc),
            resolveSearchEnterAction("6*7", shiftPressed = false, firstMatch = calc)
        )
        // Shift+Enter forces web search even when an app matches
        assertEquals(
            SearchEnterAction.WebSearch("ter"),
            resolveSearchEnterAction("ter", shiftPressed = true, firstMatch = termux)
        )
        // Enter with no matched app falls back to web search
        assertEquals(
            SearchEnterAction.WebSearch("weather"),
            resolveSearchEnterAction("weather", shiftPressed = false, firstMatch = null)
        )
        // Short/empty query does nothing
        assertEquals(
            SearchEnterAction.None,
            resolveSearchEnterAction("t", shiftPressed = false, firstMatch = termux)
        )
        assertEquals(
            SearchEnterAction.None,
            resolveSearchEnterAction("   ", shiftPressed = true, firstMatch = null)
        )
    }
}
