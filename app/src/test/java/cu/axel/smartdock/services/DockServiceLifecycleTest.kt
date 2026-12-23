package cu.axel.smartdock.services

import android.app.KeyguardManager
import android.content.Intent
import android.content.res.Configuration
import androidx.preference.PreferenceManager
import cu.axel.smartdock.activities.LAUNCHER_ACTION
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows

@RunWith(RobolectricTestRunner::class)
class DockServiceLifecycleTest {

    @Test
    fun lifecycleCallbacksBeforeServiceConnected_doNotCrash() {
        val controller = Robolectric.buildService(DockService::class.java).create()
        val service = controller.get()

        val landscapeConfig = Configuration().apply {
            orientation = Configuration.ORIENTATION_LANDSCAPE
        }
        service.onConfigurationChanged(landscapeConfig)

        val prefs = PreferenceManager.getDefaultSharedPreferences(service)
        service.onSharedPreferenceChanged(prefs, "theme")
        service.onSharedPreferenceChanged(prefs, "dock_height")
        service.onSharedPreferenceChanged(prefs, "enable_nav_home")

        // Destroying a service that never reached onServiceConnected must also succeed cleanly
        controller.destroy()
    }

    @Test
    fun dockStartedWhileLocked_becomesVisibleAfterUnlockAndUserPresent() {
        val controller = Robolectric.buildService(DockService::class.java).create()
        val service = controller.get()
        val keyguardManager = service.getSystemService(KeyguardManager::class.java)
        val shadowKeyguard = Shadows.shadowOf(keyguardManager)

        shadowKeyguard.setKeyguardLocked(true)
        service.connectForTest()
        assertFalse(service.isDockVisibleForTest())

        // Unlocking and broadcasting ACTION_USER_PRESENT restores the pinned dock
        shadowKeyguard.setKeyguardLocked(false)
        service.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT))
        Shadows.shadowOf(service.mainLooper).idle()
        assertTrue(service.isDockVisibleForTest())

        controller.destroy()
    }

    @Test
    fun restartUiBroadcast_rebuildsDockCleanlyAndKeepsItVisible() {
        val controller = Robolectric.buildService(DockService::class.java).create()
        val service = controller.get()
        service.connectForTest()
        assertTrue(service.isDockVisibleForTest())

        service.sendBroadcast(
            Intent(LAUNCHER_ACTION)
                .setPackage(service.packageName)
                .putExtra("action", ACTION_RESTART_UI)
        )
        Shadows.shadowOf(service.mainLooper).idle()
        assertTrue(service.isDockVisibleForTest())

        controller.destroy()
    }
}
