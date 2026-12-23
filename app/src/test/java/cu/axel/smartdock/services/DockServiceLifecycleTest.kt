package cu.axel.smartdock.services

import android.content.res.Configuration
import androidx.preference.PreferenceManager
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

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
}
