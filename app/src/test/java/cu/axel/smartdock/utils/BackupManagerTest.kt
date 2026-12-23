package cu.axel.smartdock.utils

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import cu.axel.smartdock.db.DBHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class BackupManagerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PreferenceManager.getDefaultSharedPreferences(context).edit(commit = true) { clear() }
        PinnedAppsRepository.invalidate()
        PinnedShortcutsRepository.invalidate()
    }

    @Test
    fun completeBackupAndRestore_roundTripsPreferencesSetsPinnedListsLaunchModesAndShortcuts() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit(commit = true) {
            putBoolean("hide_status_bar", true)
            putInt("dock_layout", 1)
            putString("user_name", "Tab S10 FE")
            putStringSet("hidden_apps_grid", setOf("com.bloat.one", "com.bloat.two"))
        }

        PinnedAppsRepository.replaceEntries(
            context.filesDir,
            AppUtils.DOCK_PINNED_LIST,
            listOf(PinnedEntry("com.termux", 0L), PinnedEntry("org.cromite.cromite", 0L))
        )
        PinnedAppsRepository.replaceEntries(
            context.filesDir,
            AppUtils.DESKTOP_LIST,
            listOf(PinnedEntry("md.obsidian", 0L))
        )

        val db = DBHelper(context)
        db.saveLaunchMode("com.termux", "maximized")
        db.saveLaunchMode("org.cromite.cromite", "fullscreen")
        db.close()

        val shortcut = PinnedShortcutEntry("org.cromite.cromite", "pwa_docs", "Docs", 0L)
        PinnedShortcutsRepository.writeEntries(context.filesDir, listOf(shortcut))

        val backupFile = File(context.cacheDir, "complete_backup_${System.nanoTime()}.sdp")
        val uri = Uri.fromFile(backupFile)
        assertTrue(BackupManager.writeBackupToUri(context, uri))

        // Wipe all state
        prefs.edit(commit = true) { clear() }
        PinnedAppsRepository.replaceEntries(context.filesDir, AppUtils.DOCK_PINNED_LIST, emptyList())
        PinnedAppsRepository.replaceEntries(context.filesDir, AppUtils.DESKTOP_LIST, emptyList())
        DBHelper(context).use { it.replaceAllLaunchModes(emptyMap()) }
        PinnedShortcutsRepository.writeEntries(context.filesDir, emptyList())

        // Restore from backup file
        assertTrue(BackupManager.readAndRestoreFromUri(context, uri))

        assertTrue(prefs.getBoolean("hide_status_bar", false))
        assertEquals(1, prefs.getInt("dock_layout", -1))
        assertEquals("Tab S10 FE", prefs.getString("user_name", ""))
        assertEquals(
            setOf("com.bloat.one", "com.bloat.two"),
            prefs.getStringSet("hidden_apps_grid", emptySet())
        )
        assertEquals(
            listOf(PinnedEntry("com.termux", 0L), PinnedEntry("org.cromite.cromite", 0L)),
            PinnedAppsRepository.readEntries(context.filesDir, AppUtils.DOCK_PINNED_LIST)
        )
        assertEquals(
            listOf(PinnedEntry("md.obsidian", 0L)),
            PinnedAppsRepository.readEntries(context.filesDir, AppUtils.DESKTOP_LIST)
        )
        DBHelper(context).use { restoredDb ->
            assertEquals("maximized", restoredDb.getLaunchMode("com.termux"))
            assertEquals("fullscreen", restoredDb.getLaunchMode("org.cromite.cromite"))
        }
        assertEquals(listOf(shortcut), PinnedShortcutsRepository.readEntries(context.filesDir))
    }

    @Test
    fun deserializeAndRestore_supportsLegacyV1SdpFormat() {
        val legacy = """
            boolean pin_dock false
            integer dock_layout 2
            string user_name Legacy User
        """.trimIndent()

        assertTrue(BackupManager.deserializeAndRestore(context, legacy))
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        assertFalse(prefs.getBoolean("pin_dock", true))
        assertEquals(2, prefs.getInt("dock_layout", -1))
        assertEquals("Legacy User", prefs.getString("user_name", ""))
    }

    @Test
    fun linkSyncFileAndSyncNow_updatesLinkedBackupFileWhenSettingsChange() {
        val syncFile = File(context.cacheDir, "auto_sync_${System.nanoTime()}.sdp")
        val uri = Uri.fromFile(syncFile)

        BackupManager.linkSyncFile(context, uri, enableAutoSync = true)
        assertTrue(BackupManager.isAutoSyncActive(context))

        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit(commit = true) { putString("dock_height", "40") }
        assertTrue(BackupManager.syncNow(context))
        assertTrue(syncFile.readText().contains("\"40\""))

        // Updating to a shorter value overwrites cleanly without trailing corruption
        prefs.edit(commit = true) { putString("dock_height", "38") }
        assertTrue(BackupManager.syncNow(context))
        val updatedContent = syncFile.readText()
        assertTrue(updatedContent.contains("\"38\""))
        assertFalse(updatedContent.contains("\"40\""))

        // Disabling auto-sync prevents syncNow from overwriting
        prefs.edit(commit = true) { putBoolean(BackupManager.PREF_SYNC_ENABLED, false) }
        assertFalse(BackupManager.syncNow(context))
    }

    @Test
    fun deserializeAndRestore_rejectsInvalidFilesAndClearsStalePreferencesOnV2() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit(commit = true) {
            putString(BackupManager.PREF_SYNC_URI, "content://example/backup.sdp")
            putBoolean(BackupManager.PREF_SYNC_ENABLED, true)
            putInt("launch_count", 5)
            putString("stale_key", "should_be_cleared")
            putString("kept_key", "old")
        }

        // Unrelated JSON and garbage text must fail without wiping preferences
        assertFalse(BackupManager.deserializeAndRestore(context, """{"unrelated": true}"""))
        assertFalse(BackupManager.deserializeAndRestore(context, "not a backup file"))
        assertEquals("should_be_cleared", prefs.getString("stale_key", null))

        // Valid v2 backup clears stale_key while preserving sync URI/enabled and launch_count
        val validV2 = """
            {
              "version": 2,
              "preferences": {
                "kept_key": { "type": "string", "value": "restored" }
              }
            }
        """.trimIndent()
        assertTrue(BackupManager.deserializeAndRestore(context, validV2))
        assertEquals("restored", prefs.getString("kept_key", null))
        assertFalse(prefs.contains("stale_key"))
        assertEquals("content://example/backup.sdp", prefs.getString(BackupManager.PREF_SYNC_URI, null))
        assertTrue(prefs.getBoolean(BackupManager.PREF_SYNC_ENABLED, false))
        assertEquals(5, prefs.getInt("launch_count", -1))
    }
}
