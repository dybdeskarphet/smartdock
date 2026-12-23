package cu.axel.smartdock.adapters

import android.app.Notification
import android.content.Context
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.view.View
import android.widget.FrameLayout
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

    private fun fakeSbn(pkg: String, title: CharSequence, clearable: Boolean): StatusBarNotification {
        val notification = Notification().apply {
            extras = Bundle().apply {
                putCharSequence(Notification.EXTRA_TITLE, title)
                putCharSequence(Notification.EXTRA_TEXT, "Body")
            }
        }
        return mockk<StatusBarNotification>().apply {
            every { packageName } returns pkg
            every { this@apply.notification } returns notification
            every { isClearable } returns clearable
            every { key } returns "key:$pkg:$clearable"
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
}
