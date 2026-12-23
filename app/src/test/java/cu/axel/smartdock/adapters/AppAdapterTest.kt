package cu.axel.smartdock.adapters

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.Spanned
import android.view.View
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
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
        assertEquals("42.0", adapter.getFirstApp()?.name)
        assertEquals("${context.packageName}.calc", adapter.getFirstApp()?.packageName)
        adapter.onBindViewHolder(holder, 0)
        assertEquals("42.0", holder.nameTv.text.toString())

        // Whitespace around query is trimmed consistently with resolveSearchEnterAction
        adapter.filter("  ter  ")
        assertEquals(1, adapter.itemCount)
        assertEquals("Termux", adapter.getFirstApp()?.name)

        // No match yields null first app
        adapter.filter("zzzzz")
        assertEquals(0, adapter.itemCount)
        assertEquals(null, adapter.getFirstApp())
    }

    @Test
    fun updateApps_usesDiffUtilForNoOpAndDeltaUpdates() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val icon = ColorDrawable(Color.DKGRAY)
        val termux = App("Termux", "com.termux", icon)
        val cromite = App("Cromite", "org.cromite.cromite", icon)
        val files = App("Files", "com.android.documentsui", icon)
        val listener = object : AppAdapter.OnAppClickListener {
            override fun onAppClicked(app: App, item: View) {}
            override fun onAppLongClicked(app: App, item: View) {}
        }

        val adapter = AppAdapter(context, listOf(termux, cromite), listener, large = false, iconPackUtils = null)
        var fullResets = 0
        var inserts = 0
        var removals = 0
        var changes = 0
        adapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() { fullResets++ }
            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) { inserts += itemCount }
            override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) { removals += itemCount }
            override fun onItemRangeChanged(positionStart: Int, itemCount: Int, payload: Any?) { changes += itemCount }
        })

        // Identical list produces zero notifications
        adapter.updateApps(listOf(termux, cromite))
        assertEquals(0, fullResets)
        assertEquals(0, inserts)
        assertEquals(0, removals)
        assertEquals(0, changes)

        // Adding one app emits targeted insert instead of full reset
        adapter.updateApps(listOf(termux, cromite, files))
        assertEquals(0, fullResets)
        assertEquals(1, inserts)
        assertEquals(3, adapter.itemCount)

        // Removing one app emits targeted removal
        adapter.updateApps(listOf(termux, files))
        assertEquals(0, fullResets)
        assertEquals(1, removals)
        assertEquals(2, adapter.itemCount)
    }
}
