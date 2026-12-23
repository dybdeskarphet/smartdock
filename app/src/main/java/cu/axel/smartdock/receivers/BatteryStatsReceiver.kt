package cu.axel.smartdock.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import cu.axel.smartdock.utils.DeviceUtils
import cu.axel.smartdock.utils.Utils

class BatteryStatsReceiver(
    private val context: Context,
    private val batteryBtn: TextView,
    var showLevel: Boolean
) : BroadcastReceiver() {
    var level = 0

    init {
        val batteryManager = context.applicationContext.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        level = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        update(batteryManager.isCharging)
    }

    override fun onReceive(context: Context, intent: Intent) {
        level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, level)
        if (showLevel)
            batteryBtn.text = "$level%"
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        update(plugged)
    }

    private fun update(isPlugged: Boolean) {
        batteryBtn.setCompoundDrawablesWithIntrinsicBounds(
            AppCompatResources.getDrawable(
                context,
                Utils.getBatteryDrawable(level, isPlugged)
            ), null, null, null
        )
        if (isPlugged && level == 100) {
            if (Utils.shouldPlayChargeComplete)
                DeviceUtils.playEventSound(context, "charge_complete_sound")
            Utils.shouldPlayChargeComplete = false
        }
    }
}
