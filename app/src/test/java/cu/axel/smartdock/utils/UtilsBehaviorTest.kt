package cu.axel.smartdock.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class UtilsBehaviorTest {

    @Test
    fun solve_evaluatesBasicBinaryExpressionsAndHandlesInvalidInputSafely() {
        assertEquals(7.0, Utils.solve("3+4"), 0.0001)
        assertEquals(2.5, Utils.solve("5/2"), 0.0001)
        assertEquals(12.0, Utils.solve("3*4"), 0.0001)
        assertEquals(6.0, Utils.solve("10-4"), 0.0001)
        assertEquals(0.0, Utils.solve("5/0"), 0.0001)
        assertEquals(0.0, Utils.solve("5+"), 0.0001)
        assertEquals(0.0, Utils.solve("not-a-number"), 0.0001)
    }

    @Test
    fun getCircularBitmap_producesValidBitmapWithoutReadingRecycledSource() {
        assertNull(Utils.getCircularBitmap(null))
        val source = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.RED)

        val circular = Utils.getCircularBitmap(source)
        assertNotNull(circular)
        assertEquals(40, circular!!.width)
        assertEquals(20, circular.height)
        assertFalse(circular.isRecycled)
        circular.recycle()
    }

    @Test
    fun backupAndRestorePreferences_roundTripsTypedValuesAndSpaces() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit(commit = true) {
            clear()
            putBoolean("pin_dock", false)
            putInt("dock_layout", 2)
            putString("theme", "black")
            putString("user_name", "Ahmet Arda")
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
        assertEquals("Ahmet Arda", prefs.getString("user_name", ""))
    }
}
