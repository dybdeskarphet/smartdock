package cu.axel.smartdock.services

import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import androidx.test.core.app.ApplicationProvider
import cu.axel.smartdock.utils.DeviceUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DockEfficiencyTest {

    @Test
    fun computeAccessibilityEventTypes_onlySubscribesToNotificationsWhenCustomToastsEnabled() {
        assertEquals(
            AccessibilityEvent.TYPE_WINDOWS_CHANGED,
            computeAccessibilityEventTypes(customToastsEnabled = false)
        )
        assertEquals(
            AccessibilityEvent.TYPE_WINDOWS_CHANGED or AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED,
            computeAccessibilityEventTypes(customToastsEnabled = true)
        )
    }

    @Test
    fun areAnimationsEnabled_reflectsSystemAnimatorDurationScale() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        assertFalse(DeviceUtils.areAnimationsEnabled(context))

        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        assertTrue(DeviceUtils.areAnimationsEnabled(context))
    }
}
