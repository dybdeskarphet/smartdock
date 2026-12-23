package cu.axel.smartdock.adapters

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.Spanned
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import cu.axel.smartdock.models.App
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppAdapterTest {

    @Test
    fun filter_matchesAppsAndClearsHighlightWhenBackspacingToSingleChar() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val icon = ColorDrawable(Color.DKGRAY)
        val apps = listOf(
            App("Termux", "com.termux", icon),
            App("Cromite", "org.cromite.cromite", icon)
        )
        val listener = object : AppAdapter.OnAppClickListener {
            override fun onAppClicked(app: App, item: View) {}
            override fun onAppLongClicked(app: App, item: View) {}
        }

        val adapter = AppAdapter(context, apps, listener, large = false, iconPackUtils = null)
        val parent = FrameLayout(context)
        val holder = adapter.onCreateViewHolder(parent, 0)

        adapter.filter("ter")
        assertEquals(1, adapter.itemCount)
        adapter.onBindViewHolder(holder, 0)
        assertTrue(holder.nameTv.text is Spanned)

        // Backspacing from 3 chars to 1 char restores full list AND clears bold highlight
        adapter.filter("t")
        assertEquals(2, adapter.itemCount)
        adapter.onBindViewHolder(holder, 0)
        assertFalse(holder.nameTv.text is Spanned)
        assertEquals("Termux", holder.nameTv.text.toString())

        // Calculator expression yields synthetic .calc entry
        adapter.filter("6*7")
        assertEquals(1, adapter.itemCount)
        adapter.onBindViewHolder(holder, 0)
        assertEquals("42.0", holder.nameTv.text.toString())
    }
}
