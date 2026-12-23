package cu.axel.smartdock.utils

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class UtilsBehaviorTest {

    @Test
    fun solve_evaluatesBasicBinaryExpressions() {
        assertEquals(7.0, Utils.solve("3+4"), 0.0001)
        assertEquals(2.5, Utils.solve("5/2"), 0.0001)
        assertEquals(12.0, Utils.solve("3*4"), 0.0001)
        assertEquals(6.0, Utils.solve("10-4"), 0.0001)
    }

    @Test
    fun backupAndRestorePreferences_roundTripsTypedValues() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit(commit = true) {
            clear()
            putBoolean("pin_dock", false)
            putInt("dock_layout", 2)
            putString("theme", "black")
        }

        val backupFile = File(context.cacheDir, "prefs_test.sdp")
        val uri = Uri.fromFile(backupFile)
        Utils.backupPreferences(context, uri)

        prefs.edit(commit = true) { clear() }
        assertTrue(prefs.all.isEmpty())

        Utils.restorePreferences(context, uri)

        assertFalse(prefs.getBoolean("pin_dock", true))
        assertEquals(2, prefs.getInt("dock_layout", -1))
        assertEquals("black", prefs.getString("theme", ""))
    }
}
