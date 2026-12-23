package cu.axel.smartdock.adapters

import android.app.Notification
import android.content.Context
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.view.View
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationAdapterTest {

    private fun fakeSbn(
        pkg: String,
        title: CharSequence,
        clearable: Boolean,
        actionTitle: String? = null
    ): StatusBarNotification {
        val notification = Notification().apply {
            extras = Bundle().apply {
                putCharSequence(Notification.EXTRA_TITLE, title)
                putCharSequence(Notification.EXTRA_TEXT, "Body")
            }
            if (actionTitle != null) {
                actions = arrayOf(Notification.Action(0, actionTitle, null))
            }
        }
        return mockk<StatusBarNotification>().apply {
            every { packageName } returns pkg
            every { this@apply.notification } returns notification
            every { isClearable } returns clearable
            every { key } returns "key:$pkg:$clearable"
            every { postTime } returns 1000L
        }
    }

    @Test
    fun recycledRowForNonClearableNotification_disablesAndClearsCancelButton() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val listener = mockk<NotificationAdapter.OnNotificationClickListener>(relaxed = true)
        val clearable = fakeSbn(context.packageName, "Clearable", clearable = true)
        val ongoing = fakeSbn(context.packageName, "Ongoing", clearable = false)

        val adapter = NotificationAdapter(context, arrayOf(clearable, ongoing), listener)
        val holder = adapter.onCreateViewHolder(FrameLayout(context), 0)

        // First bind clearable notification -> close button visible, enabled, fires callback
        adapter.onBindViewHolder(holder, 0)
        assertEquals(View.VISIBLE, holder.notifCancelBtn.visibility)
        assertTrue(holder.notifCancelBtn.isEnabled)
        holder.notifCancelBtn.performClick()
        verify(exactly = 1) { listener.onNotificationCancelClicked(clearable, holder.notifCancelBtn) }

        // Reuse the SAME ViewHolder for a non-clearable notification -> hidden, disabled, no stale listener
        adapter.onBindViewHolder(holder, 1)
        assertEquals(View.INVISIBLE, holder.notifCancelBtn.visibility)
        assertFalse(holder.notifCancelBtn.isEnabled)
        holder.notifCancelBtn.performClick()
        verify(exactly = 0) { listener.onNotificationCancelClicked(ongoing, any()) }
        verify(exactly = 1) { listener.onNotificationCancelClicked(clearable, any()) }
    }

    @Test
    fun updateNotifications_usesDiffUtilForNoOpAndDeltaUpdates() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val listener = mockk<NotificationAdapter.OnNotificationClickListener>(relaxed = true)
        val n1 = fakeSbn("com.one", "Title 1", clearable = true)
        val n2 = fakeSbn("com.two", "Title 2", clearable = false)
        val n1Updated = fakeSbn("com.one", "Title 1 Updated", clearable = true)

        val adapter = NotificationAdapter(context, arrayOf(n1), listener)
        var fullResets = 0
        var inserts = 0
        var changes = 0
        adapter.registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
            override fun onChanged() { fullResets++ }
            override fun onItemRangeInserted(positionStart: Int, itemCount: Int) { inserts += itemCount }
            override fun onItemRangeChanged(positionStart: Int, itemCount: Int, payload: Any?) { changes += itemCount }
        })

        // Same notification content -> zero notifications
        adapter.updateNotifications(arrayOf(n1))
        assertEquals(0, fullResets)
        assertEquals(0, inserts)
        assertEquals(0, changes)

        // Adding n2 -> targeted insert, no full reset
        adapter.updateNotifications(arrayOf(n1, n2))
        assertEquals(0, fullResets)
        assertEquals(1, inserts)
        assertEquals(2, adapter.itemCount)

        // Updating n1's title with same key -> targeted change, no full reset
        adapter.updateNotifications(arrayOf(n1Updated, n2))
        assertEquals(0, fullResets)
        assertEquals(1, changes)

        // Swapping action label with identical action count (e.g. Play -> Pause) triggers rebind
        val mediaPlay = fakeSbn("com.media", "Track", clearable = false, actionTitle = "Play")
        val mediaPause = fakeSbn("com.media", "Track", clearable = false, actionTitle = "Pause")
        adapter.updateNotifications(arrayOf(mediaPlay))
        changes = 0
        adapter.updateNotifications(arrayOf(mediaPause))
        assertEquals(0, fullResets)
        assertEquals(1, changes)
    }
}
