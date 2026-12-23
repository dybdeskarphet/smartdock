package cu.axel.smartdock.services

import android.content.Intent
import android.service.notification.StatusBarNotification
import cu.axel.smartdock.INotificationCallback
import cu.axel.smartdock.INotificationServiceBridge
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NotificationServiceTest {

    @Test
    fun bindBridge_registersCallbackAndForwardsEvents() {
        val service = Robolectric.buildService(NotificationService::class.java)
            .create()
            .get()

        val binder = service.onBind(Intent(ACTION_BIND_NOTIFICATION_SERVICE))
        assertNotNull(binder)

        val bridge = INotificationServiceBridge.Stub.asInterface(binder)
        val callback = mockk<INotificationCallback>(relaxed = true)
        bridge.registerCallback(callback)

        val sbn = mockk<StatusBarNotification>(relaxed = true)
        service.onNotificationPosted(sbn)
        service.onNotificationRemoved(sbn)

        verify(exactly = 1) { callback.onNotificationPosted(sbn) }
        verify(exactly = 1) { callback.onNotificationRemoved(sbn) }
    }

    @Test
    fun bridgeQueries_returnEmptySafelyBeforeListenerConnected() {
        val service = Robolectric.buildService(NotificationService::class.java)
            .create()
            .get()

        val bridge = INotificationServiceBridge.Stub.asInterface(
            service.onBind(Intent(ACTION_BIND_NOTIFICATION_SERVICE))
        )

        assertTrue(bridge.notifications.isEmpty())
        assertEquals(0, bridge.notificationCount)
    }
}
