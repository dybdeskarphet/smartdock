package cu.axel.smartdock.utils

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.test.core.app.ApplicationProvider
import cu.axel.smartdock.activities.LauncherActivity
import cu.axel.smartdock.activities.PinShortcutActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class PinnedShortcutsRepositoryTest {

    private lateinit var tempDir: File

    @Before
    fun setUp() {
        PinnedShortcutsRepository.invalidate()
        val context = ApplicationProvider.getApplicationContext<Context>()
        tempDir = File(context.cacheDir, "shortcuts_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @Test
    fun addReadDeduplicateAndRemoveEntries_persistsCleanly() {
        val webApp = PinnedShortcutEntry("org.cromite.cromite", "pwa_github", "GitHub", 0L)
        val termuxWidget = PinnedShortcutEntry("com.termux", "script_sync", "Sync Notes", 0L)

        assertTrue(PinnedShortcutsRepository.addEntry(tempDir, webApp))
        assertTrue(PinnedShortcutsRepository.addEntry(tempDir, termuxWidget))
        // Re-adding same shortcut updates label without creating duplicate
        assertFalse(
            PinnedShortcutsRepository.addEntry(
                tempDir,
                webApp.copy(label = "GitHub Mobile")
            )
        )

        PinnedShortcutsRepository.invalidate()
        val loaded = PinnedShortcutsRepository.readEntries(tempDir)
        assertEquals(2, loaded.size)
        assertEquals("GitHub Mobile", loaded[0].label)
        assertEquals("script_sync", loaded[1].shortcutId)

        assertTrue(PinnedShortcutsRepository.removeEntry(tempDir, "org.cromite.cromite", "pwa_github", 0L))
        assertFalse(PinnedShortcutsRepository.removeEntry(tempDir, "org.cromite.cromite", "pwa_github", 0L))
        assertEquals(listOf(termuxWidget), PinnedShortcutsRepository.readEntries(tempDir))
    }

    @Test
    fun getDesktopShortcuts_returnsShortcutAppsWithShortcutIdSet() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PinnedShortcutsRepository.invalidate()
        val entry = PinnedShortcutEntry(context.packageName, "shortcut_1", "My Web App", 0L)
        PinnedShortcutsRepository.writeEntries(context.filesDir, listOf(entry))

        val shortcuts = PinnedShortcutsRepository.getDesktopShortcuts(context)
        assertEquals(1, shortcuts.size)
        assertTrue(shortcuts[0].isShortcut)
        assertEquals("shortcut_1", shortcuts[0].shortcutId)
        assertEquals("My Web App", shortcuts[0].name)

        // Clean up
        PinnedShortcutsRepository.writeEntries(context.filesDir, emptyList())
    }

    @Test
    fun pinShortcutActivity_usesIsolatedTaskAffinitySoClearTaskDoesNotClearHomeTask() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager
        val pinInfo = pm.getActivityInfo(ComponentName(context, PinShortcutActivity::class.java), 0)
        val homeInfo = pm.getActivityInfo(ComponentName(context, LauncherActivity::class.java), 0)

        assertNotEquals(homeInfo.taskAffinity, pinInfo.taskAffinity)
        assertEquals(ActivityInfo.LAUNCH_SINGLE_INSTANCE, pinInfo.launchMode)
    }

    @Test
    fun safeAcceptPin_guardsInvalidAndThrowingRequests() {
        assertTrue(PinShortcutActivity.safeAcceptPin(isValid = { true }, accept = { true }))
        assertFalse(PinShortcutActivity.safeAcceptPin(isValid = { false }, accept = { true }))
        assertFalse(
            PinShortcutActivity.safeAcceptPin(
                isValid = { true },
                accept = { throw IllegalStateException("caller gone") }
            )
        )
        assertFalse(
            PinShortcutActivity.safeAcceptPin(
                isValid = { throw SecurityException("revoked") },
                accept = { true }
            )
        )
    }

    @Test
    fun pinShortcutActivity_handlesNewIntentWithNoRequestSafely() {
        val controller = Robolectric.buildActivity(PinShortcutActivity::class.java, Intent()).setup()
        assertTrue(controller.get().isFinishing)
        controller.newIntent(Intent())
        controller.destroy()
    }

    @Test
    fun computeRemainingPinnedIds_preservesLiveShortcutsOutsideSavedList() {
        val remaining = PinnedShortcutsRepository.computeRemainingPinnedIds(
            savedIds = listOf("a", "b"),
            liveIds = listOf("b", "c"),
            removedId = "a"
        )
        assertEquals(listOf("b", "c"), remaining)
    }

    @Test
    fun iconFile_isolatesProfilesAndSeparatesDifferentShortcuts() {
        val user0 = PinnedShortcutsRepository.iconFile(tempDir, "org.cromite.cromite", "s1", 0L)
        val user10 = PinnedShortcutsRepository.iconFile(tempDir, "org.cromite.cromite", "s1", 10L)
        val other = PinnedShortcutsRepository.iconFile(tempDir, "org.cromite.cromite", "s2", 0L)
        assertNotEquals(user0.name, user10.name)
        assertNotEquals(user0.name, other.name)
    }
}
