package cu.axel.smartdock.adapters

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import cu.axel.smartdock.models.AppTask
import cu.axel.smartdock.models.DockApp
import cu.axel.smartdock.utils.AppUtils
import cu.axel.smartdock.utils.Utils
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

    @Test
    fun bindViewHolder_setsTooltipCompactSizingAndHandlesMiddleClick() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var middleClickedPkg: String? = null
        val listener = object : DockAppAdapter.OnDockAppClickListener {
            override fun onDockAppClicked(app: DockApp, view: View) {}
            override fun onDockAppLongClicked(app: DockApp, view: View) {}
            override fun onDockAppMiddleClicked(app: DockApp, view: View) {
                middleClickedPkg = app.packageName
            }
        }
        val app = DockApp(AppTask(7, "Termux", "com.termux", ColorDrawable(Color.DKGRAY)))
        val adapter = DockAppAdapter(
            context,
            arrayListOf(app),
            listener,
            iconPackUtils = null,
            iconSizeDp = 28,
            iconTopMarginDp = 3
        )
        val holder = adapter.onCreateViewHolder(FrameLayout(context), 0)
        adapter.onBindViewHolder(holder, 0)

        assertEquals(Utils.dpToPx(context, 28), holder.iconIv.layoutParams.width)
        assertEquals(Utils.dpToPx(context, 28), holder.iconIv.layoutParams.height)
        assertEquals("Termux", holder.itemView.tooltipText?.toString())
        assertEquals("Termux", holder.itemView.contentDescription?.toString())

        val props = arrayOf(MotionEvent.PointerProperties().apply { id = 0 })
        val coords = arrayOf(MotionEvent.PointerCoords().apply { x = 10f; y = 10f })
        val middleClick = MotionEvent.obtain(
            0L, 0L, MotionEvent.ACTION_DOWN, 1, props, coords,
            0, MotionEvent.BUTTON_TERTIARY, 1f, 1f, 0, 0, 0, 0
        )
        try {
            holder.itemView.dispatchTouchEvent(middleClick)
        } finally {
            middleClick.recycle()
        }
        assertEquals("com.termux", middleClickedPkg)
    }

    @Test
    fun rightClick_firesLongClickOnlyOnActionDown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var rightClickCount = 0
        val listener = object : DockAppAdapter.OnDockAppClickListener {
            override fun onDockAppClicked(app: DockApp, view: View) {}
            override fun onDockAppLongClicked(app: DockApp, view: View) {
                rightClickCount++
            }
        }
        val app = DockApp(AppTask(7, "Termux", "com.termux", ColorDrawable(Color.DKGRAY)))
        val adapter = DockAppAdapter(context, arrayListOf(app), listener, iconPackUtils = null)
        val holder = adapter.onCreateViewHolder(FrameLayout(context), 0)
        adapter.onBindViewHolder(holder, 0)

        val props = arrayOf(MotionEvent.PointerProperties().apply { id = 0 })
        val coords = arrayOf(MotionEvent.PointerCoords().apply { x = 10f; y = 10f })
        val down = MotionEvent.obtain(
            0L, 0L, MotionEvent.ACTION_DOWN, 1, props, coords,
            0, MotionEvent.BUTTON_SECONDARY, 1f, 1f, 0, 0, 0, 0
        )
        val move = MotionEvent.obtain(
            0L, 10L, MotionEvent.ACTION_MOVE, 1, props, coords,
            0, MotionEvent.BUTTON_SECONDARY, 1f, 1f, 0, 0, 0, 0
        )
        try {
            holder.itemView.dispatchTouchEvent(down)
            holder.itemView.dispatchTouchEvent(move)
        } finally {
            down.recycle()
            move.recycle()
        }
        assertEquals(1, rightClickCount)
    }
}
