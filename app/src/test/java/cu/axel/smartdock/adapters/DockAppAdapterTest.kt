package cu.axel.smartdock.adapters

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import cu.axel.smartdock.models.AppTask
import cu.axel.smartdock.models.DockApp
import cu.axel.smartdock.utils.AppUtils
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DockAppAdapterTest {

    @Test
    fun updateApps_skipsRedrawsWhenUnchangedAndNotifiesOnlyWhenStateChanges() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val listener = object : DockAppAdapter.OnDockAppClickListener {
            override fun onDockAppClicked(app: DockApp, view: View) {}
            override fun onDockAppLongClicked(app: DockApp, view: View) {}
        }

        AppUtils.currentApp = "com.example.one"
        val icon = ColorDrawable(Color.GREEN)
        val initial = arrayListOf(
            DockApp(AppTask(1, "One", "com.example.one", icon)),
            DockApp(AppTask(2, "Two", "com.example.two", icon))
        )
        val adapter = DockAppAdapter(context, initial, listener, null)

        var changeEvents = 0
        var insertEvents = 0
        var removeEvents = 0
        adapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onItemRangeChanged(positionStart: Int, itemCount: Int) {
                changeEvents += itemCount
            }

            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) {
                insertEvents += itemCount
            }

            override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) {
                removeEvents += itemCount
            }
        })

        // Identical snapshot -> zero adapter notifications
        adapter.updateApps(
            arrayListOf(
                DockApp(AppTask(1, "One", "com.example.one", icon)),
                DockApp(AppTask(2, "Two", "com.example.two", icon))
            )
        )
        assertEquals(0, changeEvents)
        assertEquals(0, insertEvents)
        assertEquals(0, removeEvents)

        // Switching active app updates only the two affected items
        AppUtils.currentApp = "com.example.two"
        adapter.updateApps(
            arrayListOf(
                DockApp(AppTask(1, "One", "com.example.one", icon)),
                DockApp(AppTask(2, "Two", "com.example.two", icon))
            )
        )
        assertEquals(2, changeEvents)
        assertEquals(0, insertEvents)

        // Adding a third app inserts just 1 item
        adapter.updateApps(
            arrayListOf(
                DockApp(AppTask(1, "One", "com.example.one", icon)),
                DockApp(AppTask(2, "Two", "com.example.two", icon)),
                DockApp(AppTask(3, "Three", "com.example.three", icon))
            )
        )
        assertEquals(1, insertEvents)
    }
}
