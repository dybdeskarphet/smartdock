package cu.axel.smartdock.services

import android.content.Context
import android.media.AudioManager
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

    @Test
    fun computeDockSizeMetrics_scalesCompactHeightsWithoutClippingAndPreservesDefault() {
        val defaultMetrics = computeDockSizeMetrics(56)
        assertEquals(40, defaultMetrics.iconSizeDp)
        assertEquals(8, defaultMetrics.iconTopMarginDp)
        assertEquals(52, defaultMetrics.taskItemWidthDp)

        val compact36 = computeDockSizeMetrics(36)
        assertEquals(24, compact36.iconSizeDp)
        // icon + top margin + 3dp indicator + 3dp indicator margin must fit in 36dp
        assertTrue(compact36.iconSizeDp + compact36.iconTopMarginDp + 6 <= 36)
        assertTrue(compact36.navButtonSizeDp + compact36.navButtonMarginDp * 2 <= 36)
        // status_area total height = (margin + padding + trayIconMargin) * 2 + trayIconSize
        val trayHeight36 = (compact36.statusAreaMarginDp + compact36.statusAreaPaddingDp +
            compact36.trayIconMarginDp) * 2 + compact36.trayIconSizeDp
        assertTrue("36dp tray height $trayHeight36 exceeds 36dp", trayHeight36 <= 36)

        val compact44 = computeDockSizeMetrics(44)
        assertTrue(compact44.iconSizeDp in 25..38)
        assertTrue(compact44.iconSizeDp + compact44.iconTopMarginDp + 6 <= 44)
        val trayHeight44 = (compact44.statusAreaMarginDp + compact44.statusAreaPaddingDp +
            compact44.trayIconMarginDp) * 2 + compact44.trayIconSizeDp
        assertTrue("44dp tray height $trayHeight44 exceeds 44dp", trayHeight44 <= 44)
    }

    @Test
    fun computeVolumeAdjustDirection_mapsVerticalScrollToRaiseLowerOrSame() {
        assertEquals(AudioManager.ADJUST_RAISE, computeVolumeAdjustDirection(1.0f))
        assertEquals(AudioManager.ADJUST_LOWER, computeVolumeAdjustDirection(-1.0f))
        assertEquals(AudioManager.ADJUST_SAME, computeVolumeAdjustDirection(0.0f))
    }

    @Test
    fun shouldUsePrivilegedRunningTasks_requiresAliveWrapperWhenNotSystemApp() {
        assertTrue(shouldUsePrivilegedRunningTasks(useSystemApp = true, hasShizuku = false, wrapperAlive = false))
        assertTrue(shouldUsePrivilegedRunningTasks(useSystemApp = false, hasShizuku = true, wrapperAlive = true))
        assertFalse(shouldUsePrivilegedRunningTasks(useSystemApp = false, hasShizuku = true, wrapperAlive = false))
        assertFalse(shouldUsePrivilegedRunningTasks(useSystemApp = false, hasShizuku = false, wrapperAlive = true))
    }
}
