package cu.axel.smartdock.wrappers

import android.annotation.SuppressLint
import android.net.wifi.IWifiManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.os.IBinder
import android.util.Log
import cu.axel.smartdock.utils.Utils
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.lang.reflect.Method

class WifiManagerWrapper {
    private var getListMethod: Method? = null
    private var getScanResultsMethod: Method? = null
    private var getConnectionInfoMethod: Method? = null
    private var binder: ShizukuBinderWrapper? = null
    private var wifiManager: IWifiManager? = null

    private val deathRecipient = IBinder.DeathRecipient {
        synchronized(this) {
            wifiManager = null
            binder = null
        }
    }

    init {
        init()
    }

    @SuppressLint("BlockedPrivateApi", "PrivateApi")
    fun init() {
        synchronized(this) {
            if (wifiManager != null)
                return
            binder = ShizukuBinderWrapper(SystemServiceHelper.getSystemService("wifi"))
            binder?.linkToDeath(deathRecipient, 0)
            wifiManager = IWifiManager.Stub.asInterface(binder)
            val manager = wifiManager ?: return
            getScanResultsMethod = runCatching {
                manager.javaClass.getDeclaredMethod(
                    "getScanResults",
                    String::class.java, String::class.java
                )
            }.getOrNull()
            getConnectionInfoMethod = runCatching {
                manager.javaClass.getDeclaredMethod(
                    "getConnectionInfo",
                    String::class.java, String::class.java
                )
            }.getOrNull()
            getListMethod = runCatching {
                val parceledListSliceClass =
                    Class.forName("com.android.wifi.x.com.android.modules.utils.ParceledListSlice")
                parceledListSliceClass.getDeclaredMethod("getList")
            }.getOrNull()
        }
    }

    fun isAlive() = binder?.isBinderAlive == true && wifiManager != null

    fun setWifiEnabled(enabled: Boolean): Boolean {
        return runCatching { wifiManager?.setWifiEnabled("com.android.shell", enabled) }
            .getOrNull() ?: false
    }

    fun getConnectionInfo(): WifiInfo? {
        return runCatching {
            val manager = wifiManager ?: return null
            getConnectionInfoMethod?.invoke(manager, "com.android.shell", "") as? WifiInfo
        }.getOrNull()
    }

    @Suppress("UNCHECKED_CAST")
    fun getScanResults(): List<ScanResult> {
        return runCatching {
            val manager = wifiManager ?: return emptyList()
            val results = getScanResultsMethod?.invoke(manager, "com.android.shell", "")
                ?: return emptyList()
            when {
                results is List<*> -> results.filterIsInstance<ScanResult>()
                getListMethod != null -> (getListMethod?.invoke(results) as? List<*>)
                    ?.filterIsInstance<ScanResult>() ?: emptyList()
                else -> emptyList()
            }
        }.getOrDefault(emptyList())
    }

    fun startScan() {
        runCatching { wifiManager?.startScan("com.android.shell", "") }
    }
}