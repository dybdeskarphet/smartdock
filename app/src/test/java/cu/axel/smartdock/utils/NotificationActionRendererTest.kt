package cu.axel.smartdock.utils

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationActionRendererTest {

    @Test
    fun renderActions_handlesMissingMediaActionIconWithoutCrashing() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val actionsLayout = LinearLayout(context)
        val textView = TextView(context)

        val pi = PendingIntent.getBroadcast(
            context,
            0,
            Intent("cu.axel.smartdock.TEST_MEDIA"),
            PendingIntent.FLAG_IMMUTABLE
        )
        @Suppress("DEPRECATION")
        val brokenAction = Notification.Action.Builder(999999, "Play", pi).build()
        val notification = Notification().apply {
            actions = arrayOf(brokenAction)
            extras = Bundle().apply {
                putString(Notification.EXTRA_TEMPLATE, "android.app.Notification\$MediaStyle")
            }
        }
        val sbn = mockk<StatusBarNotification>()
        every { sbn.packageName } returns "com.example.nonexistent"
        every { sbn.notification } returns notification

        NotificationActionRenderer.renderActions(context, sbn, actionsLayout, textView, 40)

        assertEquals(0, actionsLayout.childCount)
    }

    @Test
    fun renderActions_rendersStandardTextActionsAndInvokesCallback() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val actionsLayout = LinearLayout(context)
        val textView = TextView(context)

        val pi = PendingIntent.getBroadcast(
            context,
            1,
            Intent("cu.axel.smartdock.TEST_ACTION"),
            PendingIntent.FLAG_IMMUTABLE
        )
        @Suppress("DEPRECATION")
        val replyAction = Notification.Action.Builder(0, "Reply", pi).build()
        val notification = Notification().apply {
            actions = arrayOf(replyAction)
            extras = Bundle()
        }
        val sbn = mockk<StatusBarNotification>()
        every { sbn.packageName } returns context.packageName
        every { sbn.notification } returns notification

        var invoked = false
        NotificationActionRenderer.renderActions(
            context = context,
            sbn = sbn,
            actionsLayout = actionsLayout,
            textView = textView,
            actionsHeight = 40,
            onStandardActionInvoked = { invoked = true }
        )

        assertEquals(1, actionsLayout.childCount)
        val child = actionsLayout.getChildAt(0) as TextView
        assertEquals("Reply", child.text.toString())
        child.performClick()
        assertTrue(invoked)
    }
}
