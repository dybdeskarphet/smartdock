package cu.axel.smartdock.receivers

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import cu.axel.smartdock.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows

@RunWith(RobolectricTestRunner::class)
class BatteryStatsReceiverTest {

    @Test
    fun onReceive_updatesLevelAndChargingIconCorrectly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val batteryBtn = TextView(context)
        val receiver = BatteryStatsReceiver(context, batteryBtn, showLevel = true)

        val chargingIntent = Intent(Intent.ACTION_BATTERY_CHANGED).apply {
            putExtra(BatteryManager.EXTRA_LEVEL, 65)
            putExtra(BatteryManager.EXTRA_PLUGGED, BatteryManager.BATTERY_PLUGGED_USB)
        }
        receiver.onReceive(context, chargingIntent)

        assertEquals(65, receiver.level)
        assertEquals("65%", batteryBtn.text.toString())
        val chargingDrawable = batteryBtn.compoundDrawables[0]
        assertEquals(
            R.drawable.battery_charging_60,
            Shadows.shadowOf(chargingDrawable).createdFromResId
        )

        val unpluggedIntent = Intent(Intent.ACTION_BATTERY_CHANGED).apply {
            putExtra(BatteryManager.EXTRA_LEVEL, 65)
            putExtra(BatteryManager.EXTRA_PLUGGED, 0)
        }
        receiver.onReceive(context, unpluggedIntent)

        val dischargingDrawable = batteryBtn.compoundDrawables[0]
        assertEquals(
            R.drawable.battery_60,
            Shadows.shadowOf(dischargingDrawable).createdFromResId
        )
    }

    @Test
    fun onReceive_handlesIntentWithoutExtrasGracefully() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val batteryBtn = TextView(context)
        val receiver = BatteryStatsReceiver(context, batteryBtn, showLevel = false)

        receiver.onReceive(context, Intent(Intent.ACTION_BATTERY_CHANGED))
        assertEquals("", batteryBtn.text.toString())
    }
}
