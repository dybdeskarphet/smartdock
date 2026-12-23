package cu.axel.smartdock.services

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.PendingIntent.CanceledException
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.content.SharedPreferences
import android.content.SharedPreferences.OnSharedPreferenceChangeListener
import android.content.pm.ActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.PorterDuff
import android.hardware.display.DisplayManager
import android.hardware.usb.UsbManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.service.notification.StatusBarNotification
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Display
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.View.OnTouchListener
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.Animation
import android.view.animation.AnimationUtils
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.RelativeLayout
import android.widget.SeekBar
import android.widget.SeekBar.OnSeekBarChangeListener
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.core.view.setPadding
import androidx.core.widget.addTextChangedListener
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import cu.axel.smartdock.INotificationCallback
import cu.axel.smartdock.INotificationServiceBridge
import cu.axel.smartdock.R
import cu.axel.smartdock.activities.LAUNCHER_ACTION
import cu.axel.smartdock.activities.LAUNCHER_RESUMED
import cu.axel.smartdock.activities.MainActivity
import cu.axel.smartdock.adapters.AppActionsAdapter
import cu.axel.smartdock.adapters.AppAdapter
import cu.axel.smartdock.adapters.AppAdapter.OnAppClickListener
import cu.axel.smartdock.adapters.AppShortcutAdapter
import cu.axel.smartdock.adapters.AppTaskAdapter
import cu.axel.smartdock.adapters.DisplaysAdapter
import cu.axel.smartdock.adapters.DockAppAdapter
import cu.axel.smartdock.adapters.DockAppAdapter.OnDockAppClickListener
import cu.axel.smartdock.adapters.NotificationAdapter
import cu.axel.smartdock.adapters.NotificationAdapter.OnNotificationClickListener
import cu.axel.smartdock.components.NotificationLayout
import cu.axel.smartdock.db.DBHelper
import cu.axel.smartdock.dialogs.DockDialog
import cu.axel.smartdock.dialogs.DockLayoutDialog
import cu.axel.smartdock.dialogs.NotificationPermissionDialog
import cu.axel.smartdock.models.Action
import cu.axel.smartdock.models.App
import cu.axel.smartdock.models.AppTask
import cu.axel.smartdock.models.DockApp
import cu.axel.smartdock.models.WINDOWING_MODE_FREEFORM
import cu.axel.smartdock.preferences.NAV_LONG_ACTIONS
import cu.axel.smartdock.receivers.BatteryStatsReceiver
import cu.axel.smartdock.receivers.SoundEventsReceiver
import cu.axel.smartdock.utils.AppMetadataCache
import cu.axel.smartdock.utils.AppUtils
import cu.axel.smartdock.utils.ColorUtils
import cu.axel.smartdock.utils.ColorUtils.getMainColors
import cu.axel.smartdock.utils.DeepShortcutManager
import cu.axel.smartdock.utils.DeviceUtils
import cu.axel.smartdock.utils.IconPackUtils
import cu.axel.smartdock.utils.OnSwipeListener
import cu.axel.smartdock.utils.PinnedAppsRepository
import cu.axel.smartdock.utils.PinnedShortcutsRepository
import cu.axel.smartdock.utils.Utils
import cu.axel.smartdock.widgets.HoverInterceptorLayout
import cu.axel.smartdock.wrappers.ActivityManagerWrapper
import cu.axel.smartdock.wrappers.BluetoothManagerWrapper
import cu.axel.smartdock.wrappers.WifiManagerWrapper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.UnsupportedEncodingException
import java.net.URLEncoder

const val DOCK_SERVICE_CONNECTED = "service_connected"
const val ACTION_BIND_NOTIFICATION_SERVICE = "bind_notification_service"
const val ACTION_LAUNCH_APP = "launch_app"
const val ACTION_RESTART_UI = "restart_ui"
const val ACTION_SHORTCUTS_UPDATED = "shortcuts_updated"
const val DESKTOP_APP_PINNED = "desktop_app_pinned"
const val DOCK_SERVICE_ACTION = "dock_service_action"

internal const val ACTION_PIN = "pin"
internal const val ACTION_UNPIN = "unpin"
internal const val ACTION_MOVE = "move"
internal const val ACTION_MOVE_LEFT = "move_left"
internal const val ACTION_MOVE_RIGHT = "move_right"
internal const val ACTION_RESIZE = "resize"
internal const val ACTION_SNAP = "snap"
internal const val ACTION_RESIZE_STANDARD = "resize_standard"
internal const val ACTION_RESIZE_MAXIMIZED = "resize_maximized"
internal const val ACTION_RESIZE_PORTRAIT = "resize_portrait"
internal const val ACTION_RESIZE_FULLSCREEN = "resize_fullscreen"
internal const val ACTION_SNAP_TOP = "snap_top"
internal const val ACTION_SNAP_BOTTOM = "snap_bottom"
internal const val ACTION_SNAP_LEFT = "snap_left"
internal const val ACTION_SNAP_RIGHT = "snap_right"
internal const val ACTION_CLOSE = "close"
internal const val ACTION_BACK = "back"

internal sealed class SearchEnterAction {
    data class LaunchApp(val app: App) : SearchEnterAction()
    data class WebSearch(val query: String) : SearchEnterAction()
    data object None : SearchEnterAction()
}

internal fun resolveSearchEnterAction(
    query: String,
    shiftPressed: Boolean,
    firstMatch: App?
): SearchEnterAction {
    val trimmed = query.trim()
    if (trimmed.length <= 1) return SearchEnterAction.None
    if (shiftPressed) return SearchEnterAction.WebSearch(trimmed)
    return if (firstMatch != null) {
        SearchEnterAction.LaunchApp(firstMatch)
    } else {
        SearchEnterAction.WebSearch(trimmed)
    }
}

internal fun shouldUsePrivilegedRunningTasks(
    useSystemApp: Boolean,
    hasShizuku: Boolean,
    wrapperAlive: Boolean
): Boolean = useSystemApp || (hasShizuku && wrapperAlive)

internal fun computeAccessibilityEventTypes(customToastsEnabled: Boolean): Int {
    var types = AccessibilityEvent.TYPE_WINDOWS_CHANGED
    if (customToastsEnabled) {
        types = types or AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED
    }
    return types
}

internal fun dockActionToResizeMode(actionId: String): String? = when (actionId) {
    ACTION_RESIZE_STANDARD -> "standard"
    ACTION_RESIZE_MAXIMIZED -> "maximized"
    ACTION_RESIZE_PORTRAIT -> "portrait"
    ACTION_RESIZE_FULLSCREEN -> "fullscreen"
    ACTION_SNAP_TOP -> "tiled-top"
    ACTION_SNAP_BOTTOM -> "tiled-bottom"
    ACTION_SNAP_LEFT -> "tiled-left"
    ACTION_SNAP_RIGHT -> "tiled-right"
    else -> null
}

internal data class DockSizeMetrics(
    val iconSizeDp: Int,
    val iconTopMarginDp: Int,
    val navButtonSizeDp: Int,
    val navButtonMarginDp: Int,
    val navButtonPaddingDp: Int,
    val pinButtonSizeDp: Int,
    val pinButtonMarginDp: Int,
    val pinButtonPaddingDp: Int,
    val statusAreaMarginDp: Int,
    val statusAreaPaddingDp: Int,
    val trayIconSizeDp: Int,
    val wifiIconSizeDp: Int,
    val trayIconMarginDp: Int,
    val taskItemWidthDp: Int
)

internal fun computeDockSizeMetrics(dockHeightDp: Int): DockSizeMetrics {
    if (dockHeightDp >= 52) {
        return DockSizeMetrics(
            iconSizeDp = 40,
            iconTopMarginDp = 8,
            navButtonSizeDp = 40,
            navButtonMarginDp = 6,
            navButtonPaddingDp = 10,
            pinButtonSizeDp = 35,
            pinButtonMarginDp = 5,
            pinButtonPaddingDp = 8,
            statusAreaMarginDp = 5,
            statusAreaPaddingDp = 4,
            trayIconSizeDp = 22,
            wifiIconSizeDp = 20,
            trayIconMarginDp = 3,
            taskItemWidthDp = 52
        )
    }
    val clamped = dockHeightDp.coerceIn(36, 51)
    val iconSize = (clamped - 12).coerceIn(24, 38)
    val topMargin = if (clamped <= 42) 3 else 5
    val navSize = (clamped - 10).coerceIn(26, 38)
    val navMargin = if (clamped <= 42) 3 else 5
    val navPadding = (navSize / 4).coerceIn(5, 9)
    val pinSize = (clamped - 12).coerceIn(24, 34)
    val pinMargin = if (clamped <= 42) 2 else 4
    val pinPadding = (pinSize / 4).coerceIn(5, 8)
    val statusAreaMargin = if (clamped <= 42) 2 else 3
    val statusAreaPadding = if (clamped <= 42) 2 else 3
    val trayIconMargin = 2
    val trayIconSize = (clamped - (statusAreaMargin + statusAreaPadding + trayIconMargin) * 2 - 4)
        .coerceIn(16, 22)
    val wifiIconSize = (trayIconSize - 2).coerceIn(14, 20)
    val itemWidth = (iconSize + 12).coerceAtLeast(36)
    return DockSizeMetrics(
        iconSizeDp = iconSize,
        iconTopMarginDp = topMargin,
        navButtonSizeDp = navSize,
        navButtonMarginDp = navMargin,
        navButtonPaddingDp = navPadding,
        pinButtonSizeDp = pinSize,
        pinButtonMarginDp = pinMargin,
        pinButtonPaddingDp = pinPadding,
        statusAreaMarginDp = statusAreaMargin,
        statusAreaPaddingDp = statusAreaPadding,
        trayIconSizeDp = trayIconSize,
        wifiIconSizeDp = wifiIconSize,
        trayIconMarginDp = trayIconMargin,
        taskItemWidthDp = itemWidth
    )
}

internal fun computeVolumeAdjustDirection(vScroll: Float): Int = when {
    vScroll > 0f -> AudioManager.ADJUST_RAISE
    vScroll < 0f -> AudioManager.ADJUST_LOWER
    else -> AudioManager.ADJUST_SAME
}

internal fun computeDockTasksWidth(
    appCount: Int,
    itemWidth: Int,
    dockWidth: Int,
    navWidth: Int,
    trayWidth: Int,
    padding: Int
): Int {
    val desired = (itemWidth * appCount).coerceAtLeast(0)
    if (dockWidth <= 0) return desired
    val available = (dockWidth - navWidth - trayWidth - padding).coerceAtLeast(itemWidth)
    return desired.coerceAtMost(available)
}

internal fun clampPopupPosition(
    x: Int,
    y: Int,
    popupWidth: Int,
    popupHeight: Int,
    displayWidth: Int,
    displayHeight: Int,
    bottomReserve: Int
): Pair<Int, Int> {
    val maxX = (displayWidth - popupWidth).coerceAtLeast(0)
    val maxY = (displayHeight - bottomReserve - popupHeight).coerceAtLeast(0)
    return x.coerceIn(0, maxX) to y.coerceIn(0, maxY)
}

class DockService : AccessibilityService(), OnSharedPreferenceChangeListener, OnTouchListener,
    OnAppClickListener, OnDockAppClickListener, OnNotificationClickListener {

    private var bluetoothButton: ImageView? = null
    private var wifiButton: ImageView? = null
    private var notificationsLv: RecyclerView? = null
    private var cancelAllNotificationsBtn: ImageView? = null
    private var emptyNotificationsTv: TextView? = null
    private lateinit var navPanel: LinearLayout
    private lateinit var systemTray: LinearLayout
    private var wifiManagerWrapper: WifiManagerWrapper? = null
    private var bluetoothManagerWrapper: BluetoothManagerWrapper? = null
    private var activityManagerWrapper: ActivityManagerWrapper? = null
    private var orientationValue: String = ""
    private var orientation = -1
    private lateinit var sharedPreferences: SharedPreferences
    private lateinit var activityManager: ActivityManager
    private lateinit var appsBtn: ImageView
    private lateinit var backBtn: ImageView
    private lateinit var homeBtn: ImageView
    private lateinit var recentBtn: ImageView
    private lateinit var assistBtn: ImageView
    private lateinit var powerBtn: ImageView
    private lateinit var bluetoothBtn: ImageView
    private lateinit var wifiBtn: ImageView
    private lateinit var batteryBtn: TextView
    private lateinit var volumeBtn: ImageView
    private lateinit var pinBtn: ImageView
    private lateinit var notificationBtn: TextView
    private lateinit var searchTv: TextView
    private var topRightCorner: Button? = null
    private var bottomRightCorner: Button? = null
    private var dockHandle: Button? = null
    private var appMenu: LinearLayout? = null
    private lateinit var searchLayout: LinearLayout
    private var powerMenu: LinearLayout? = null
    private var quickSettingsPanel: LinearLayout? = null
    private lateinit var searchEntry: LinearLayout
    private lateinit var dockLayout: RelativeLayout
    private lateinit var windowManager: WindowManager
    private lateinit var appsSeparator: View
    private var appMenuVisible = false
    private var powerMenuVisible = false
    private var isPinned = false
    private var quickSettingsPanelVisible = false
    private var systemApp = false
    private var preferSecondaryDisplay = false
    private lateinit var dockLayoutParams: WindowManager.LayoutParams
    private lateinit var searchEt: EditText
    private lateinit var tasksGv: RecyclerView
    private lateinit var favoritesGv: RecyclerView
    private lateinit var appsGv: RecyclerView
    private lateinit var wifiManager: WifiManager
    private lateinit var batteryReceiver: BatteryStatsReceiver
    private lateinit var soundEventsReceiver: SoundEventsReceiver
    private lateinit var gestureDetector: GestureDetector
    private lateinit var db: DBHelper
    private lateinit var dockHandler: Handler
    private var dock: HoverInterceptorLayout? = null
    internal fun isDockVisibleForTest(): Boolean =
        dock?.isVisible == true && ::dockLayout.isInitialized && dockLayout.isVisible

    internal fun connectForTest() = onServiceConnected()
    private lateinit var bluetoothManager: BluetoothManager
    private lateinit var pinnedApps: ArrayList<App>
    private lateinit var dateTv: TextClock
    private var maxApps = 0
    private var maxAppsLandscape = 0
    private lateinit var context: Context
    private lateinit var tasks: ArrayList<AppTask>
    private var lastUpdate: Long = 0
    private var dockHeight: Int = 0
    private var dockHeightDp: Int = 56
    private lateinit var handleLayoutParams: WindowManager.LayoutParams
    private lateinit var launcherApps: LauncherApps
    private lateinit var displayManager: DisplayManager
    private lateinit var displayListener: DisplayManager.DisplayListener
    private lateinit var keyguardManager: KeyguardManager
    private var iconPackUtils: IconPackUtils? = null
    private var notificationBridge: INotificationServiceBridge? = null
    private lateinit var connectivityManager: ConnectivityManager
    private var notificationLayout: NotificationLayout? = null
    private lateinit var statusArea: LinearLayout
    private var viewsInitialized = false
    private lateinit var keyboardShortcutHandler: KeyboardShortcutHandler
    private var notificationServiceBound = false
    private var wifiNetworkCallbackRegistered = false
    private val registeredReceivers = mutableListOf<BroadcastReceiver>()
    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(serviceJob + Dispatchers.Main.immediate)
    private var runningTasksJob: Job? = null
    private var hideDockRunnable: Runnable? = null
    private var iconPackJob: Job? = null
    private var avatarLoadJob: Job? = null
    private var cachedInstalledApps: List<App>? = null
    private var cachedAvatarUri: String? = null
    private var cachedAvatarBitmap: Bitmap? = null
    private var lastAppMenuLarge: Boolean? = null
    private var lastFavoritesLarge: Boolean? = null
    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        initWrappers()
        if (viewsInitialized) {
            dockHandler.post { updateRunningTasks(force = true) }
        }
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener { destroyWrappers() }
    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { _, grantResult ->
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                initWrappers()
                if (viewsInitialized) {
                    dockHandler.post { updateRunningTasks(force = true) }
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
        db = DBHelper(this)
        activityManager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(this)
        sharedPreferences.registerOnSharedPreferenceChangeListener(this)
        displayManager = getSystemService(DISPLAY_SERVICE) as DisplayManager
        connectivityManager = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        wifiManager = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
        bluetoothManager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        keyguardManager = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        launcherApps = getSystemService(LAUNCHER_APPS_SERVICE) as LauncherApps
        dockHandler = Handler(Looper.getMainLooper())
        keyboardShortcutHandler = KeyboardShortcutHandler(
            sharedPreferences,
            object : KeyboardShortcutHandler.Callbacks {
                override fun lockScreen() = this@DockService.lockScreen()
                override fun launchPackage(packageName: String) = launchApp(null, packageName)
                override fun launchIntent(intent: Intent) = launchApp(null, null, intent)
                override fun performGlobalAction(action: Int) {
                    this@DockService.performGlobalAction(action)
                }

                override fun togglePin() = this@DockService.togglePin()
                override fun goHome() {
                    startActivity(
                        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }

                override fun toggleSoftKeyboard() = this@DockService.toggleSoftKeyboard()
                override fun softReboot() = DeviceUtils.softReboot()
                override fun getTopTask(): AppTask? =
                    if (::tasks.isInitialized && tasks.isNotEmpty()) tasks[0] else null

                override fun getRunningTasks(): List<AppTask> =
                    if (::tasks.isInitialized) tasks.toList() else emptyList()

                override fun focusTask(task: AppTask) {
                    if (!viewsInitialized) return
                    if (task.id != -1) {
                        activityManager.moveTaskToFront(task.id, 0)
                    } else {
                        launchApp(null, task.packageName)
                    }
                    dockHandler.postDelayed({ updateRunningTasks(force = true) }, 250)
                }

                override fun closeTask(task: AppTask): Boolean {
                    if (!viewsInitialized || task.id == -1) return false
                    val wrapper = activityManagerWrapper ?: return false
                    if (!wrapper.isAlive()) return false
                    wrapper.removeTask(task.id)
                    dockHandler.postDelayed({ updateRunningTasks(force = true) }, 250)
                    return true
                }

                override fun activateDockApp(index: Int): Boolean {
                    if (!viewsInitialized) return false
                    val adapter = tasksGv.adapter as? DockAppAdapter ?: return false
                    val app = adapter.getAppAt(index) ?: return false
                    val existingTask = app.tasks.firstOrNull { it.id != -1 }
                    if (existingTask != null) {
                        activityManager.moveTaskToFront(existingTask.id, 0)
                    } else {
                        launchApp(getDefaultLaunchMode(app.packageName), app.packageName)
                    }
                    return true
                }

                override fun resizeTask(mode: String, task: AppTask) {
                    if (!viewsInitialized) return
                    AppUtils.resizeTask(context, mode, task.id, dockHeight, activityManagerWrapper)
                }

                override fun launchTaskNewInstance(
                    mode: String?,
                    packageName: String,
                    rememberMode: Boolean
                ) {
                    if (!viewsInitialized) return
                    launchApp(mode, packageName, newInstance = true, rememberMode = rememberMode)
                }

                override fun moveTaskToDisplayIndex(packageName: String, displayIndex: Int) {
                    if (!viewsInitialized) return
                    val displays = DeviceUtils.getDisplays(this@DockService)
                    if (displays.size > displayIndex) {
                        launchApp(null, packageName, displayId = displays[displayIndex].displayId)
                    }
                }

                override fun toggleAppMenu() {
                    if (viewsInitialized) this@DockService.toggleAppMenu()
                }

                override fun dismissActiveOverlay(): Boolean {
                    return if (viewsInitialized) this@DockService.dismissActiveOverlay() else false
                }
            }
        )
        loadIconPackAsync(sharedPreferences.getString("icon_pack", "")!!)
        //Shizuku stuff
        initWrappers()
        Shizuku.addBinderReceivedListener(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
    }

    private fun loadIconPackAsync(iconPackName: String) {
        iconPackJob?.cancel()
        if (iconPackName.isEmpty()) {
            iconPackUtils = null
            if (viewsInitialized) {
                updateRunningTasks(true)
                updateAppMenu(true)
                loadFavoriteApps(true)
            }
            return
        }
        iconPackJob = serviceScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { IconPackUtils(this@DockService) }
                    .onFailure { Log.e(packageName, "IconPackUtils load failed", it) }
                    .getOrNull()
            }
            iconPackUtils = loaded
            if (viewsInitialized) {
                updateRunningTasks(true)
                updateAppMenu(true)
                loadFavoriteApps(true)
            }
        }
    }

    private fun destroyWrappers() {
        activityManagerWrapper = null
        wifiManagerWrapper = null
        bluetoothManagerWrapper = null
    }

    private fun initWrappers() {
        if (!DeviceUtils.hasShizukuPermission()) return
        activityManagerWrapper = runCatching { ActivityManagerWrapper() }
            .onFailure { Log.e(packageName, "ActivityManagerWrapper init failed", it) }
            .getOrNull()
        wifiManagerWrapper = runCatching { WifiManagerWrapper() }
            .onFailure { Log.e(packageName, "WifiManagerWrapper init failed", it) }
            .getOrNull()
        bluetoothManagerWrapper = runCatching { BluetoothManagerWrapper() }
            .onFailure { Log.e(packageName, "BluetoothManagerWrapper init failed", it) }
            .getOrNull()
    }

    private fun registerManagedReceiver(receiver: BroadcastReceiver, filter: IntentFilter) {
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        registeredReceivers.add(receiver)
    }

    private fun safeRemoveView(target: View?, immediate: Boolean = false) {
        if (target == null || !::windowManager.isInitialized) return
        try {
            if (immediate) windowManager.removeViewImmediate(target)
            else windowManager.removeView(target)
        } catch (_: IllegalArgumentException) {
        } catch (_: IllegalStateException) {
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Utils.startupTime = System.currentTimeMillis()
        systemApp = AppUtils.isSystemApp(this, packageName)
        maxApps = sharedPreferences.getString("max_running_apps", "10")!!.toInt()
        maxAppsLandscape = sharedPreferences.getString("max_running_apps_landscape", "10")!!.toInt()
        preferSecondaryDisplay = sharedPreferences.getBoolean("prefer_last_display", false)
        syncAccessibilityEventTypes()
        createViews()

        //Listen for launcher messages
        registerManagedReceiver(object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.getStringExtra("action")) {
                    LAUNCHER_RESUMED -> pinDock()
                    ACTION_LAUNCH_APP -> intent.getStringExtra("app")?.let { appPkg ->
                        launchApp(intent.getStringExtra("mode"), appPkg)
                    }
                    ACTION_RESTART_UI -> if (viewsInitialized) restartUI()
                    ACTION_SHORTCUTS_UPDATED -> {
                        PinnedShortcutsRepository.invalidate()
                        cachedInstalledApps = null
                        if (viewsInitialized && appMenuVisible) {
                            updateAppMenu()
                        }
                    }
                }
            }
        }, IntentFilter(LAUNCHER_ACTION))

        //Tell the launcher the service has connected
        sendBroadcast(
            Intent(DOCK_SERVICE_ACTION)
                .setPackage(packageName)
                .putExtra("action", DOCK_SERVICE_CONNECTED)
        )

        //Register receivers
        registerManagedReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(p1: Context, intent: Intent) {
                    when (intent.getStringExtra("action")) {
                        NOTIFICATION_SERVICE_CONNECTED -> {
                            bindNotificationService()
                        }
                    }
                }
            }, IntentFilter(NOTIFICATION_SERVICE_ACTION)
        )

        soundEventsReceiver = SoundEventsReceiver()
        val soundEventsFilter = IntentFilter()
        soundEventsFilter.addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
        soundEventsFilter.addAction(Intent.ACTION_POWER_CONNECTED)
        registerManagedReceiver(soundEventsReceiver, soundEventsFilter)

        registerManagedReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(p1: Context, intent: Intent) {
                    applyTheme()
                }
            }, IntentFilter(Intent.ACTION_WALLPAPER_CHANGED)
        )

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_FULLY_REMOVED)
            addDataScheme("package")
        }
        registerManagedReceiver(object : BroadcastReceiver() {
            override fun onReceive(
                context: Context?,
                intent: Intent?
            ) {
                val pkg = intent?.data?.schemeSpecificPart
                if (pkg != null) {
                    AppMetadataCache.invalidatePackage(pkg)
                } else {
                    AppMetadataCache.invalidateAll()
                }
                cachedInstalledApps = null
                PinnedShortcutsRepository.invalidate()
                ColorUtils.clearDominantColorCache()
                PinnedAppsRepository.invalidate()
                loadPinnedApps()
                updateRunningTasks()
                if (appMenuVisible) {
                    updateAppMenu()
                    loadFavoriteApps()
                }
            }
        }, filter)

        displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {
                Log.e(packageName, "Display added $displayId")
                if (preferSecondaryDisplay)
                    restartUI()
            }

            override fun onDisplayRemoved(displayId: Int) {
                Log.e(packageName, "Display removed $displayId")
                if (preferSecondaryDisplay) {
                    restartUI()
                }
            }

            override fun onDisplayChanged(displayId: Int) {
            }
        }

        displayManager.registerDisplayListener(displayListener, null)

        batteryReceiver = BatteryStatsReceiver(
            context,
            batteryBtn,
            sharedPreferences.getBoolean("show_battery_level$orientationValue", false)
        )
        updateBatteryBtn()
        registerManagedReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

        registerManagedReceiver(object : BroadcastReceiver() {
            override fun onReceive(p0: Context?, p1: Intent?) {
                updateWiFiStatus()
            }

        }, IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION))

        registerManagedReceiver(object : BroadcastReceiver() {
            override fun onReceive(p0: Context?, p1: Intent?) {
                updateBluetoothStatus()
            }

        }, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))

        registerManagedReceiver(object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (viewsInitialized && isPinned) {
                    showDock()
                }
            }
        }, IntentFilter(Intent.ACTION_USER_PRESENT))

        connectivityManager.registerNetworkCallback(
            NetworkRequest.Builder().addTransportType(
                NetworkCapabilities.TRANSPORT_WIFI
            ).build(), wifiNetworkCallback
        )
        wifiNetworkCallbackRegistered = true


        bindNotificationService()

        //Play startup sound
        DeviceUtils.playEventSound(this, "startup_sound")

        //Show the dock
        if (sharedPreferences.getBoolean("pin_dock", true))
            pinDock()
        else
            Toast.makeText(context, R.string.start_message, Toast.LENGTH_LONG).show()

    }

    private fun getAppActions(app: App): ArrayList<Action> {
        val actions = ArrayList<Action>()
        if (app.isShortcut) {
            actions.add(Action(R.drawable.ic_remove_from_desktop, getString(R.string.remove)))
            return actions
        }
        if (DeepShortcutManager.hasHostPermission(context)) {
            if (!DeepShortcutManager.getShortcuts(app.packageName, context).isNullOrEmpty())
                actions.add(Action(R.drawable.ic_shortcuts, getString(R.string.shortcuts)))
        }
        actions.add(Action(R.drawable.ic_manage, getString(R.string.manage)))
        actions.add(Action(R.drawable.ic_launch_mode, getString(R.string.open_as)))
        if (DeviceUtils.getDisplays(this).size > 1)
            actions.add(Action(R.drawable.ic_add_to_desktop, getString(R.string.launch_in)))
        if (AppUtils.isPinned(context, app, AppUtils.PINNED_LIST))
            actions.add(Action(R.drawable.ic_remove_favorite, getString(R.string.remove)))
        if (getPinActions(app).isNotEmpty())
            actions.add(Action(R.drawable.ic_pin, getString(R.string.add_to)))

        return actions
    }

    private fun getDockAppActions(app: DockApp): ArrayList<Action> {
        val actions = ArrayList<Action>()
        if (AppUtils.isPinned(this, app, AppUtils.DOCK_PINNED_LIST)) {
            actions.add(Action(R.drawable.ic_unpin, getString(R.string.unpin), ACTION_UNPIN))
            actions.add(Action(R.drawable.ic_arrow_right, getString(R.string.move), ACTION_MOVE))
        } else
            actions.add(Action(R.drawable.ic_pin, getString(R.string.pin), ACTION_PIN))

        if (app.tasks.isNotEmpty() && app.tasks[0].id != -1 && DeviceUtils.hasShizukuPermission()) {
            if (app.tasks[0].windowingMode == WINDOWING_MODE_FREEFORM) {
                actions.add(Action(R.drawable.ic_launch_mode, getString(R.string.resize), ACTION_RESIZE))
                actions.add(Action(R.drawable.ic_snap_top, getString(R.string.snap), ACTION_SNAP))
            }
            actions.add(Action(R.drawable.ic_close, getString(R.string.close), ACTION_CLOSE))
        }
        return actions
    }

    private fun getPinActions(app: App): ArrayList<Action> {
        val actions = ArrayList<Action>()
        if (!AppUtils.isPinned(context, app, AppUtils.PINNED_LIST))
            actions.add(Action(R.drawable.ic_add_favorite, getString(R.string.favorites)))
        if (!AppUtils.isPinned(context, app, AppUtils.DESKTOP_LIST))
            actions.add(Action(R.drawable.ic_add_to_desktop, getString(R.string.desktop)))
        if (!AppUtils.isPinned(context, app, AppUtils.DOCK_PINNED_LIST))
            actions.add(Action(R.drawable.ic_pin, getString(R.string.dock)))

        return actions
    }

    override fun onDockAppClicked(app: DockApp, anchor: View) {
        val tasks = app.tasks
        if (tasks.size == 1) {
            val taskId = tasks[0].id
            if (taskId == -1)
                launchApp(null, app.packageName)
            else
                activityManager.moveTaskToFront(taskId, 0)
        } else if (tasks.size > 1) {
            val view = LayoutInflater.from(context).inflate(R.layout.task_list, null)
            val layoutParams = Utils.makeWindowParams(-2, -2, context, preferSecondaryDisplay)
            ColorUtils.applyMainColor(context, sharedPreferences, view)
            layoutParams.gravity = Gravity.BOTTOM or Gravity.START
            layoutParams.flags = (WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
            layoutParams.y = Utils.dpToPx(context, 2) + dockHeight
            val location = IntArray(2)
            anchor.getLocationOnScreen(location)
            val displayId =
                if (preferSecondaryDisplay) DeviceUtils.getSecondaryDisplay(context).displayId else Display.DEFAULT_DISPLAY
            val displayBounds = DeviceUtils.getDisplayBounds(context, displayId)
            val popupWidth = Utils.dpToPx(context, 200)
            layoutParams.x = clampPopupPosition(
                location[0], 0, popupWidth, 0, displayBounds.width(), displayBounds.height(), 0
            ).first
            view.setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_OUTSIDE) {
                    safeRemoveView(view)
                }
                false
            }
            val tasksLv = view.findViewById<ListView>(R.id.tasks_lv)
            tasksLv.adapter = AppTaskAdapter(context, tasks)
            tasksLv.setOnItemClickListener { adapterView, _, position, _ ->
                activityManager.moveTaskToFront(
                    (adapterView.getItemAtPosition(position) as AppTask).id, 0
                )
                safeRemoveView(view)
            }
            windowManager.addView(view, layoutParams)
        } else launchApp(getDefaultLaunchMode(app.packageName), app.packageName)
        if (getDefaultLaunchMode(app.packageName) == "fullscreen") {
            if (isPinned && sharedPreferences.getBoolean("auto_unpin", true)) {
                unpinDock()
            }
        } else {
            if (!isPinned && sharedPreferences.getBoolean("auto_pin", true)) {
                pinDock()
            }
        }
    }

    override fun onDockAppLongClicked(app: DockApp, view: View) {
        showDockAppContextMenu(app, view)
    }

    override fun onDockAppMiddleClicked(app: DockApp, view: View) {
        launchApp(getDefaultLaunchMode(app.packageName), app.packageName, newInstance = true)
    }

    override fun onAppClicked(app: App, item: View) {
        if (app.packageName == "$packageName.calc") {
            val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("results", app.name))
            Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
        } else if (app.isShortcut) {
            DeepShortcutManager.startShortcut(
                context,
                app.packageName,
                app.shortcutId!!,
                app.userHandle
            )
            if (appMenuVisible) hideAppMenu()
        } else launchApp(null, app.packageName, null, app)
    }

    override fun onAppLongClicked(app: App, view: View) {
        if (app.packageName != "$packageName.calc") {
            showAppContextMenu(app, view)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!isPinned)
            return

        if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            if (event.windowChanges.and(AccessibilityEvent.WINDOWS_CHANGE_REMOVED) == AccessibilityEvent.WINDOWS_CHANGE_REMOVED ||
                event.windowChanges.and(
                    AccessibilityEvent.WINDOWS_CHANGE_ADDED
                ) == AccessibilityEvent.WINDOWS_CHANGE_ADDED
            )
                updateRunningTasks()
        } else if (sharedPreferences.getBoolean(
                "custom_toasts",
                false
            ) && event.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED && event.parcelableData !is Notification && event.text.isNotEmpty()
        ) {
            val text = event.text[0].toString()
            val app = event.packageName.toString()
            showToast(app, text)
        }
    }

    private fun showToast(app: String, text: String) {
        val layoutParams = Utils.makeWindowParams(-2, -2, context, preferSecondaryDisplay)
        layoutParams.gravity = Gravity.BOTTOM or Gravity.CENTER
        layoutParams.y = dock!!.measuredHeight + Utils.dpToPx(context, 4)
        val toast = LayoutInflater.from(context).inflate(R.layout.toast, null)
        ColorUtils.applyMainColor(context, sharedPreferences, toast)
        val textTv = toast.findViewById<TextView>(R.id.toast_tv)
        val iconIv = toast.findViewById<ImageView>(R.id.toast_iv)
        textTv.text = text
        val notificationIcon = AppUtils.getAppIcon(context, app)
        iconIv.setImageDrawable(notificationIcon)
        ColorUtils.applyColor(iconIv, ColorUtils.getDrawableDominantColor(notificationIcon))
        toast.alpha = 0f
        toast.animate().alpha(1f).setDuration(250).interpolator = AccelerateDecelerateInterpolator()
        dockHandler.postDelayed({
            toast.animate().alpha(0f).setDuration(400)
                .setInterpolator(AccelerateDecelerateInterpolator())
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        safeRemoveView(toast)
                    }
                })
        }, 5000)
        windowManager.addView(toast, layoutParams)
    }

    override fun onInterrupt() {}

    //Handle keyboard shortcuts
    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (::keyboardShortcutHandler.isInitialized && keyboardShortcutHandler.handleKeyEvent(event)) {
            return true
        }
        return super.onKeyEvent(event)
    }

    private fun toggleSoftKeyboard() {
        //TODO
        val kc = softKeyboardController
        val mode = kc.showMode
        if (mode == SHOW_MODE_AUTO || mode == SHOW_MODE_HIDDEN)
            kc.showMode = SHOW_MODE_IGNORE_HARD_KEYBOARD
        else
            kc.showMode = SHOW_MODE_HIDDEN
    }

    private fun togglePin() {
        if (isPinned) unpinDock() else pinDock()
    }

    private fun syncAccessibilityEventTypes() {
        val info = serviceInfo ?: return
        val desired = computeAccessibilityEventTypes(
            sharedPreferences.getBoolean("custom_toasts", false)
        )
        if (info.eventTypes != desired) {
            info.eventTypes = desired
            serviceInfo = info
        }
    }

    private fun showDock() {
        val unlocked = !keyguardManager.isKeyguardLocked
        dock?.isVisible = unlocked
        dockHandle?.visibility = View.GONE
        if (!unlocked) {
            dockLayout.visibility = View.GONE
            return
        }

        if (dockLayoutParams.height != dockHeight) {
            dockLayoutParams.height = dockHeight
            windowManager.updateViewLayout(dock, dockLayoutParams)
        }

        hideDockRunnable?.let { dockHandler.removeCallbacks(it) }
        hideDockRunnable = null
        updateRunningTasks()
        dockLayout.clearAnimation()
        dockLayout.visibility = View.VISIBLE
        if (DeviceUtils.areAnimationsEnabled(context)) {
            val anim = AnimationUtils.loadAnimation(context, R.anim.slide_up)
            dockLayout.startAnimation(anim)
        }
    }

    fun pinDock() {
        isPinned = true
        pinBtn.setImageResource(R.drawable.ic_pin)
        if (dockLayout.isGone || dock?.isVisible != true)
            showDock()
    }

    private fun unpinDock() {
        pinBtn.setImageResource(R.drawable.ic_unpin)
        isPinned = false
        if (dockLayout.isVisible)
            hideDock(500)
    }

    private fun finishHideDock() {
        dockLayout.visibility = View.GONE
        val activationMethod =
            sharedPreferences.getString("activation_method", "swipe")!!
        if (activationMethod == "swipe") {
            val height =
                sharedPreferences.getString("dock_activation_area", "10")!!.toInt()
            dockLayoutParams.height = Utils.dpToPx(context, height)
            windowManager.updateViewLayout(dock, dockLayoutParams)
        } else {
            dock?.visibility = View.GONE
            dockHandle?.visibility = View.VISIBLE
        }
        if (sharedPreferences.getBoolean("first_hide", true))
            showFirstDockHideDialog(activationMethod)
    }

    private fun hideDock(delay: Int) {
        hideDockRunnable?.let { dockHandler.removeCallbacks(it) }
        val runnable = Runnable {
            hideDockRunnable = null
            if (!isPinned) {
                if (DeviceUtils.areAnimationsEnabled(context)) {
                    val animation = AnimationUtils.loadAnimation(context, R.anim.slide_down)
                    animation.setAnimationListener(object : Animation.AnimationListener {
                        override fun onAnimationStart(p1: Animation) {}
                        override fun onAnimationEnd(p1: Animation) {
                            finishHideDock()
                        }

                        override fun onAnimationRepeat(p1: Animation) {}
                    })
                    dockLayout.startAnimation(animation)
                } else {
                    dockLayout.clearAnimation()
                    finishHideDock()
                }
            }
        }
        hideDockRunnable = runnable
        dockHandler.postDelayed(runnable, delay.toLong())
    }

    private fun getDefaultLaunchMode(app: String?): String {
        if (app == null)
            return "standard"
        val mode: String? = db.getLaunchMode(app)
        return if (sharedPreferences.getBoolean("remember_launch_mode", true) && mode != null)
            mode
        else if (AppUtils.isGame(
                packageManager,
                app
            ) && sharedPreferences.getBoolean("launch_games_fullscreen", true)
        )
            "fullscreen"
        else
            sharedPreferences.getString("launch_mode", "standard")!!
    }

    private fun launchApp(
        mode: String?,
        packageName: String?,
        intent: Intent? = null,
        app: App? = null,
        displayId: Int = Display.DEFAULT_DISPLAY,
        newInstance: Boolean = false,
        rememberMode: Boolean = true
    ) {
        var launchMode = mode
        if (launchMode == null)
            launchMode = getDefaultLaunchMode(packageName)
        else
            if (rememberMode && sharedPreferences.getBoolean(
                    "remember_launch_mode",
                    true
                ) && packageName != null
            )
                db.saveLaunchMode(packageName, launchMode)

        val options = AppUtils.makeActivityOptions(context, launchMode, dockHeight, displayId)

        //Used only for work apps
        if (app != null && app.userHandle != Process.myUserHandle())
            launcherApps.startMainActivity(
                app.componentName,
                app.userHandle,
                null,
                options.toBundle()
            )
        else {
            val launchIntent: Intent? = if (intent == null && packageName != null)
                packageManager.getLaunchIntentForPackage(packageName)
            else
                intent!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

            if (launchIntent == null)
                return

            if (newInstance)
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)

            context.startActivity(launchIntent, options.toBundle())
        }

        if (appMenuVisible)
            hideAppMenu()

        if (launchMode == "fullscreen" && sharedPreferences.getBoolean("auto_unpin", true)) {
            if (isPinned)
                unpinDock()
        } else {
            if (!isPinned && sharedPreferences.getBoolean("auto_pin", true))
                pinDock()
        }
        //Hack to ensure the launched app is already on the top of the stack
        dockHandler.postDelayed({ updateRunningTasks() }, 1200)

        if (quickSettingsPanelVisible)
            hideQuickSettingsPanel()
    }

    private fun setOrientation() {
        dockLayoutParams.screenOrientation =
            if (sharedPreferences.getBoolean("lock_landscape", false))
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

        windowManager.updateViewLayout(dock, dockLayoutParams)
    }

    private fun dismissActiveOverlay(): Boolean {
        return when {
            appMenuVisible -> {
                hideAppMenu()
                true
            }
            quickSettingsPanelVisible -> {
                hideQuickSettingsPanel()
                true
            }
            powerMenuVisible -> {
                hidePowerMenu()
                true
            }
            else -> false
        }
    }

    private fun launchWebSearch(query: String) {
        try {
            launchApp(
                null, null,
                Intent(
                    Intent.ACTION_VIEW,
                    ("https://www.google.com/search?q="
                            + URLEncoder.encode(query, "UTF-8")).toUri()
                )
            )
        } catch (e: UnsupportedEncodingException) {
            throw RuntimeException(e)
        }
    }

    private fun toggleAppMenu() {
        if (appMenuVisible)
            hideAppMenu()
        else
            showAppMenu()
    }

    fun showAppMenu() {
        if (quickSettingsPanelVisible) hideQuickSettingsPanel()
        if (powerMenuVisible) hidePowerMenu()
        val layoutParams: WindowManager.LayoutParams?
        val displayId =
            if (preferSecondaryDisplay) DeviceUtils.getSecondaryDisplay(context).displayId else Display.DEFAULT_DISPLAY
        val deviceWidth = DeviceUtils.getDisplayBounds(context, displayId).width()
        val deviceHeight = DeviceUtils.getDisplayBounds(context, displayId).height()
        val margins = Utils.dpToPx(context, 2)
        val statusBarHeight = DeviceUtils.getStatusBarHeight(context)
        val usableHeight = deviceHeight - dockHeight - statusBarHeight - margins
        if (sharedPreferences.getBoolean("app_menu_fullscreen", false)) {
            layoutParams =
                Utils.makeWindowParams(
                    -1,
                    usableHeight + margins,
                    context,
                    preferSecondaryDisplay
                )
            layoutParams.y = dockHeight
            if (sharedPreferences.getInt("dock_layout", -1) != 0) {
                val padding = Utils.dpToPx(context, 24)
                appMenu!!.setPadding(padding, padding, padding, padding)
                searchEntry.gravity = Gravity.CENTER
                searchLayout.gravity = Gravity.CENTER
                appsGv.layoutManager = GridLayoutManager(context, 10)
                favoritesGv.layoutManager = GridLayoutManager(context, 10)
            } else {
                appsGv.layoutManager = GridLayoutManager(context, 5)
                favoritesGv.layoutManager = GridLayoutManager(context, 5)
            }
            appMenu!!.setBackgroundResource(R.drawable.rect)
        } else {
            val width = Utils.dpToPx(
                context,
                sharedPreferences.getString("app_menu_width", "650")!!.toInt()
            )
            val height = Utils.dpToPx(
                context,
                sharedPreferences.getString("app_menu_height", "540")!!.toInt()
            )
            layoutParams = Utils.makeWindowParams(
                width.coerceAtMost(deviceWidth - margins * 2), height.coerceAtMost(usableHeight),
                context, preferSecondaryDisplay
            )
            layoutParams.x = margins
            layoutParams.y = margins + dockHeight
            appsGv.layoutManager = GridLayoutManager(
                context,
                sharedPreferences.getString("num_columns", "5")!!.toInt()
            )
            favoritesGv.layoutManager = GridLayoutManager(
                context,
                sharedPreferences.getString("num_columns", "5")!!.toInt()
            )
            val padding = Utils.dpToPx(context, 10)
            appMenu!!.setPadding(padding, padding, padding, padding)
            searchEntry.gravity = Gravity.START
            searchLayout.gravity = Gravity.START
            appMenu!!.setBackgroundResource(R.drawable.round_rect)
        }
        layoutParams.flags = (WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
        val hAlign = if (sharedPreferences.getBoolean(
                "center_app_menu",
                false
            )
        ) Gravity.CENTER_HORIZONTAL else Gravity.START
        layoutParams.gravity = Gravity.BOTTOM or hAlign
        ColorUtils.applyMainColor(context, sharedPreferences, appMenu!!)
        ColorUtils.applyColor(appsSeparator, getMainColors(sharedPreferences, this)[4])

        //Load apps
        updateAppMenu()
        loadFavoriteApps()

        //Load user info
        val avatarIv = appMenu!!.findViewById<ImageView>(R.id.avatar_iv)
        val userNameTv = appMenu!!.findViewById<TextView>(R.id.user_name_tv)

        if (AppUtils.isSystemApp(context, packageName)) {
            val name = DeviceUtils.getUserName(context)
            if (name != null) userNameTv.text = name
            val icon = DeviceUtils.getUserIcon(context)
            if (icon != null) avatarIv.setImageBitmap(icon)
        } else {
            val name = sharedPreferences.getString("user_name", "")
            if (name!!.isNotEmpty()) userNameTv.text = name
            val iconUri = sharedPreferences.getString("user_icon_uri", "default")
            if (iconUri != null && iconUri != "default") {
                val cached = cachedAvatarBitmap
                if (iconUri == cachedAvatarUri && cached != null && !cached.isRecycled) {
                    avatarIv.setImageBitmap(cached)
                } else {
                    avatarIv.setImageResource(R.drawable.ic_user)
                    val targetMenu = appMenu
                    avatarLoadJob?.cancel()
                    avatarLoadJob = serviceScope.launch {
                        val icon = withContext(Dispatchers.IO) {
                            val bitmap = Utils.getBitmapFromUri(context, Uri.parse(iconUri))
                            Utils.getCircularBitmap(bitmap)
                        }
                        if (icon != null && !icon.isRecycled) {
                            cachedAvatarUri = iconUri
                            cachedAvatarBitmap = icon
                            if (appMenuVisible && appMenu === targetMenu) {
                                avatarIv.setImageBitmap(icon)
                            }
                        }
                    }
                }
            } else {
                avatarIv.setImageResource(R.drawable.ic_user)
            }
        }

        //Work around android showing the ime system ui bar
        val softwareKeyboard =
            context.resources.configuration.keyboard == Configuration.KEYBOARD_NOKEYS
        val tabletMode = sharedPreferences.getInt("dock_layout", -1) == 1

        searchEt.showSoftInputOnFocus = softwareKeyboard || tabletMode
        searchEt.requestFocus()

        windowManager.addView(appMenu, layoutParams)
        appMenuVisible = true
    }

    fun hideAppMenu() {
        avatarLoadJob?.cancel()
        searchEt.setText("")
        // Reset filter
        val adapter = appsGv.adapter
        if (adapter is AppAdapter) {
            adapter.filter("")
        }
        safeRemoveView(appMenu)
        appMenuVisible = false
    }

    private suspend fun fetchInstalledApps(forceRefresh: Boolean = false): List<App> {
        if (!forceRefresh) {
            cachedInstalledApps?.let { return it }
        }
        val fetched = withContext(Dispatchers.Default) {
            val apps = AppUtils.getInstalledApps(context)
            val shortcuts = PinnedShortcutsRepository.getDesktopShortcuts(context)
            if (shortcuts.isEmpty()) {
                apps
            } else {
                (apps + shortcuts).sortedBy { it.name.lowercase() }
            }
        }
        cachedInstalledApps = fetched
        return fetched
    }

    private fun updateAppMenu(recreateAdapter: Boolean = false) {
        serviceScope.launch {
            val hiddenApps = sharedPreferences.getStringSet(
                "hidden_apps_grid",
                setOf()
            )!!
            val apps = fetchInstalledApps().filterNot { hiddenApps.contains(it.packageName) }
            if (!viewsInitialized) return@launch

            val menuFullscreen = sharedPreferences.getBoolean("app_menu_fullscreen", false)
            val phoneLayout = sharedPreferences.getInt("dock_layout", -1) == 0
            val large = menuFullscreen && !phoneLayout
            val existingAdapter = appsGv.adapter
            if (existingAdapter is AppAdapter && !recreateAdapter && lastAppMenuLarge == large) {
                existingAdapter.updateApps(apps)
            } else {
                lastAppMenuLarge = large
                appsGv.adapter = AppAdapter(
                    context, apps, this@DockService,
                    large, iconPackUtils
                )
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showDockAppContextMenu(app: DockApp, anchor: View) {
        val view = LayoutInflater.from(context).inflate(R.layout.task_list, null)
        val layoutParams = Utils.makeWindowParams(-2, -2, context, preferSecondaryDisplay)
        view.setBackgroundResource(R.drawable.round_rect)
        ColorUtils.applyMainColor(context, sharedPreferences, view)
        layoutParams.gravity = Gravity.BOTTOM or Gravity.START
        layoutParams.flags =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        layoutParams.y = Utils.dpToPx(context, 2) + dockHeight
        val location = IntArray(2)
        anchor.getLocationOnScreen(location)
        val displayId =
            if (preferSecondaryDisplay) DeviceUtils.getSecondaryDisplay(context).displayId else Display.DEFAULT_DISPLAY
        val displayBounds = DeviceUtils.getDisplayBounds(context, displayId)
        val popupWidth = Utils.dpToPx(context, 200)
        layoutParams.x = clampPopupPosition(
            location[0], 0, popupWidth, 0, displayBounds.width(), displayBounds.height(), 0
        ).first
        view.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE)
                safeRemoveView(view)

            false
        }
        val actionsLv = view.findViewById<ListView>(R.id.tasks_lv)
        actionsLv.adapter = AppActionsAdapter(context, getDockAppActions(app))
        actionsLv.setOnItemClickListener { adapterView, _, position, _ ->
            if (adapterView.getItemAtPosition(position) is Action) {
                val action = adapterView.getItemAtPosition(position) as Action
                when (action.id) {
                    ACTION_PIN, ACTION_UNPIN -> {
                        if (AppUtils.isPinned(context, app, AppUtils.DOCK_PINNED_LIST))
                            AppUtils.unpinApp(
                                context,
                                app.packageName,
                                AppUtils.DOCK_PINNED_LIST
                            ) else
                            AppUtils.pinApp(context, app, AppUtils.DOCK_PINNED_LIST)
                        loadPinnedApps()
                        if (isPinned)
                            updateRunningTasks()
                        safeRemoveView(view)
                    }

                    ACTION_MOVE_LEFT -> {
                        AppUtils.moveApp(this, app, AppUtils.DOCK_PINNED_LIST, 0)
                        loadPinnedApps()
                        updateRunningTasks()
                    }

                    ACTION_MOVE_RIGHT -> {
                        AppUtils.moveApp(this, app, AppUtils.DOCK_PINNED_LIST, 1)
                        loadPinnedApps()
                        updateRunningTasks()
                    }

                    ACTION_MOVE -> {
                        val actions = arrayListOf(
                            Action(R.drawable.ic_arrow_back, "", ACTION_BACK),
                            Action(R.drawable.ic_arrow_back, getString(R.string.left), ACTION_MOVE_LEFT),
                            Action(R.drawable.ic_arrow_right, getString(R.string.right), ACTION_MOVE_RIGHT)
                        )
                        actionsLv.adapter = AppActionsAdapter(context, actions)
                    }

                    ACTION_RESIZE -> {
                        val actions = arrayListOf(
                            Action(R.drawable.ic_arrow_back, "", ACTION_BACK),
                            Action(R.drawable.ic_standard, getString(R.string.standard), ACTION_RESIZE_STANDARD),
                            Action(R.drawable.ic_maximized, getString(R.string.maximized), ACTION_RESIZE_MAXIMIZED),
                            Action(R.drawable.ic_portrait, getString(R.string.portrait), ACTION_RESIZE_PORTRAIT),
                            Action(R.drawable.ic_fullscreen, getString(R.string.fullscreen), ACTION_RESIZE_FULLSCREEN)
                        )
                        actionsLv.adapter = AppActionsAdapter(context, actions)
                    }

                    ACTION_SNAP -> {
                        val actions = arrayListOf(
                            Action(R.drawable.ic_arrow_back, "", ACTION_BACK),
                            Action(R.drawable.ic_snap_top, getString(R.string.top), ACTION_SNAP_TOP),
                            Action(R.drawable.ic_snap_bottom, getString(R.string.bottom), ACTION_SNAP_BOTTOM),
                            Action(R.drawable.ic_snap_left, getString(R.string.left), ACTION_SNAP_LEFT),
                            Action(R.drawable.ic_snap_right, getString(R.string.right), ACTION_SNAP_RIGHT)
                        )
                        actionsLv.adapter = AppActionsAdapter(context, actions)
                    }

                    ACTION_CLOSE -> {
                        if (app.tasks.isNotEmpty()) {
                            activityManagerWrapper?.removeTask(app.tasks[0].id)
                        }
                        safeRemoveView(view)
                    }

                    ACTION_BACK -> {
                        actionsLv.adapter = AppActionsAdapter(context, getDockAppActions(app))
                    }

                    else -> {
                        val resizeMode = dockActionToResizeMode(action.id)
                        if (resizeMode != null && app.tasks.isNotEmpty()) {
                            AppUtils.resizeTask(
                                this,
                                resizeMode,
                                app.tasks[0].id,
                                dockHeight,
                                activityManagerWrapper
                            )
                            safeRemoveView(view)
                        }
                    }
                }
            }
        }
        windowManager.addView(view, layoutParams)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showAppContextMenu(app: App, anchor: View) {
        val view = LayoutInflater.from(context).inflate(R.layout.task_list, null)
        val layoutParams = Utils.makeWindowParams(-2, -2, context, preferSecondaryDisplay)
        ColorUtils.applyMainColor(context, sharedPreferences, view)
        layoutParams.gravity = Gravity.START or Gravity.TOP
        layoutParams.flags =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        val location = IntArray(2)
        anchor.getLocationOnScreen(location)
        val displayId =
            if (preferSecondaryDisplay) DeviceUtils.getSecondaryDisplay(context).displayId else Display.DEFAULT_DISPLAY
        val displayBounds = DeviceUtils.getDisplayBounds(context, displayId)
        val (clampedX, clampedY) = clampPopupPosition(
            x = location[0],
            y = location[1] + anchor.measuredHeight / 2,
            popupWidth = Utils.dpToPx(context, 200),
            popupHeight = Utils.dpToPx(context, 240),
            displayWidth = displayBounds.width(),
            displayHeight = displayBounds.height(),
            bottomReserve = dockHeight
        )
        layoutParams.x = clampedX
        layoutParams.y = clampedY
        view.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE)
                safeRemoveView(view)

            false
        }
        val actionsLv = view.findViewById<ListView>(R.id.tasks_lv)
        actionsLv.adapter = AppActionsAdapter(context, getAppActions(app))
        actionsLv.setOnItemClickListener { adapterView, _, position, _ ->
            if (adapterView.getItemAtPosition(position) is Action) {
                val action = adapterView.getItemAtPosition(position) as Action
                if (action.text == getString(R.string.manage)) {
                    val actions = ArrayList<Action>()
                    actions.add(Action(R.drawable.ic_arrow_back, ""))
                    actions.add(Action(R.drawable.ic_info, getString(R.string.app_info)))
                    if (sharedPreferences.getBoolean("enable_app_hiding_grid", false))
                        actions.add(
                            Action(
                                R.drawable.ic_hide,
                                getString(R.string.hide)
                            )
                        )
                    if (!AppUtils.isSystemApp(
                            context,
                            app.packageName
                        ) || sharedPreferences.getBoolean("allow_sysapp_uninstall", false)
                    ) actions.add(Action(R.drawable.ic_uninstall, getString(R.string.uninstall)))
                    if (sharedPreferences.getBoolean("allow_app_freeze", false))
                        actions.add(
                            Action(
                                R.drawable.ic_freeze,
                                getString(R.string.freeze)
                            )
                        )
                    actionsLv.adapter = AppActionsAdapter(context, actions)
                } else if (action.text == getString(R.string.shortcuts)) {
                    actionsLv.adapter = AppShortcutAdapter(
                        context,
                        DeepShortcutManager.getShortcuts(app.packageName, context)!!
                    )
                } else if (action.text == "") {
                    actionsLv.adapter = AppActionsAdapter(context, getAppActions(app))
                } else if (action.text == getString(R.string.open_as)) {
                    val actions = ArrayList<Action>()
                    actions.add(Action(R.drawable.ic_arrow_back, ""))
                    actions.add(Action(R.drawable.ic_standard, getString(R.string.standard)))
                    actions.add(Action(R.drawable.ic_maximized, getString(R.string.maximized)))
                    actions.add(Action(R.drawable.ic_portrait, getString(R.string.portrait)))
                    actions.add(Action(R.drawable.ic_fullscreen, getString(R.string.fullscreen)))
                    actionsLv.adapter = AppActionsAdapter(context, actions)
                } else if (action.text == getString(R.string.add_to)) {
                    val actions = ArrayList<Action>()
                    actions.add(Action(R.drawable.ic_arrow_back, ""))
                    actions.addAll(getPinActions(app))
                    actionsLv.adapter = AppActionsAdapter(context, actions)
                } else if (action.text == getString(R.string.launch_in)) {
                    actionsLv.adapter = DisplaysAdapter(context, DeviceUtils.getDisplays(this))
                } else if (action.text == getString(R.string.app_info)) {
                    launchApp(
                        null, null, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData("package:${app.packageName}".toUri())
                    )
                    safeRemoveView(view)
                } else if (action.text == getString(R.string.hide)) {
                    val savedApps = sharedPreferences.getStringSet(
                        "hidden_apps_grid",
                        setOf()
                    )!!
                    val hiddenApps = mutableSetOf<String>()
                    hiddenApps.addAll(savedApps)
                    hiddenApps.add(app.packageName)

                    sharedPreferences.edit {
                        putStringSet("hidden_apps_grid", hiddenApps)
                    }

                    if (AppUtils.isPinned(this, app, AppUtils.PINNED_LIST))
                        AppUtils.unpinApp(this, app.packageName, AppUtils.PINNED_LIST)
                    if (AppUtils.isPinned(this, app, AppUtils.DOCK_PINNED_LIST))
                        AppUtils.unpinApp(this, app.packageName, AppUtils.DOCK_PINNED_LIST)
                    if (AppUtils.isPinned(this, app, AppUtils.DESKTOP_LIST))
                        AppUtils.unpinApp(this, app.packageName, AppUtils.DESKTOP_LIST)
                    updateAppMenu()
                    loadFavoriteApps()
                    safeRemoveView(view)
                } else if (action.text == getString(R.string.uninstall)) {
                    AppUtils.uninstallApp(this, app.packageName)
                    if (appMenuVisible)
                        hideAppMenu()
                    safeRemoveView(view)
                } else if (action.text == getString(R.string.freeze)) {
                    val status = DeviceUtils.runAsRoot("pm disable ${app.packageName}")
                    if (status != "error") Toast.makeText(
                        context,
                        R.string.app_frozen,
                        Toast.LENGTH_SHORT
                    ).show() else Toast.makeText(
                        context,
                        R.string.something_wrong,
                        Toast.LENGTH_SHORT
                    ).show()
                    safeRemoveView(view)
                    if (appMenuVisible) hideAppMenu()
                } else if (action.text == getString(R.string.favorites)) {
                    AppUtils.pinApp(context, app, AppUtils.PINNED_LIST)
                    safeRemoveView(view)
                    loadFavoriteApps()
                } else if (action.text == getString(R.string.remove)) {
                    if (app.isShortcut) {
                        PinnedShortcutsRepository.removeShortcut(
                            context,
                            app.packageName,
                            app.shortcutId!!,
                            app.userHandle
                        )
                        cachedInstalledApps = null
                        sendBroadcast(
                            Intent(DOCK_SERVICE_ACTION)
                                .setPackage(packageName)
                                .putExtra("action", DESKTOP_APP_PINNED)
                        )
                        updateAppMenu()
                    } else {
                        AppUtils.unpinApp(context, app.packageName, AppUtils.PINNED_LIST)
                        loadFavoriteApps()
                    }
                    safeRemoveView(view)
                } else if (action.text == getString(R.string.desktop)) {
                    AppUtils.pinApp(context, app, AppUtils.DESKTOP_LIST)
                    sendBroadcast(
                        Intent(DOCK_SERVICE_ACTION)
                            .setPackage(packageName)
                            .putExtra("action", DESKTOP_APP_PINNED)
                    )
                    safeRemoveView(view)
                } else if (action.text == getString(R.string.dock)) {
                    AppUtils.pinApp(context, app, AppUtils.DOCK_PINNED_LIST)
                    loadPinnedApps()
                    updateRunningTasks()
                    safeRemoveView(view)
                } else if (action.text == getString(R.string.standard)) {
                    safeRemoveView(view)
                    launchApp("standard", app.packageName, null, app, newInstance = true)
                } else if (action.text == getString(R.string.maximized)) {
                    safeRemoveView(view)
                    launchApp("maximized", app.packageName, null, app, newInstance = true)
                } else if (action.text == getString(R.string.portrait)) {
                    safeRemoveView(view)
                    launchApp("portrait", app.packageName, null, app, newInstance = true)
                } else if (action.text == getString(R.string.fullscreen)) {
                    safeRemoveView(view)
                    launchApp("fullscreen", app.packageName, null, app, newInstance = true)
                }
            } else if (adapterView.getItemAtPosition(position) is ShortcutInfo) {
                val shortcut = adapterView.getItemAtPosition(position) as ShortcutInfo
                safeRemoveView(view)
                DeepShortcutManager.startShortcut(shortcut, context)
            } else if (adapterView.getItemAtPosition(position) is Display) {
                val display = adapterView.getItemAtPosition(position) as Display
                safeRemoveView(view)
                launchApp(
                    null,
                    app.packageName,
                    null,
                    app,
                    display.displayId,
                    sharedPreferences.getBoolean("launch_new_instance_secondary", true)
                )
            }
        }
        windowManager.addView(view, layoutParams)
    }

    override fun onSharedPreferenceChanged(p1: SharedPreferences, preference: String?) {
        if (preference == null || !viewsInitialized)
            return
        if (preference.startsWith("theme"))
            applyTheme()
        else if (preference == "menu_icon_uri")
            updateMenuIcon()
        else if (preference == "user_icon_uri") {
            cachedAvatarUri = null
            cachedAvatarBitmap = null
        } else if (preference.startsWith("icon_")) {
            ColorUtils.clearDominantColorCache()
            AppMetadataCache.invalidateAll()
            cachedInstalledApps = null
            val iconPack = sharedPreferences.getString("icon_pack", "")!!
            if (preference == "icon_pack" || (iconPack.isNotEmpty() && iconPackUtils == null)) {
                loadIconPackAsync(iconPack)
            } else {
                updateRunningTasks(true)
                updateAppMenu(true)
                loadFavoriteApps(true)
            }
        } else if (preference == "tint_indicators") {
            updateRunningTasks(true)
        } else if (preference == "lock_landscape")
            setOrientation()
        else if (preference == "center_running_apps") {
            placeRunningApps()
            updateRunningTasks()
        } else if (preference == "dock_activation_area")
            updateDockTrigger()
        else if (preference.startsWith("enable_corner_"))
            updateCorners()
        else if (preference.startsWith("enable_nav_")) {
            updateNavigationBar()
        } else if (preference.startsWith("enable_qs_")) {
            updateQuickSettings()
        } else if (preference == "round_dock")
            updateDockShape()
        else if (preference.startsWith("max_running_apps")) {
            maxApps = sharedPreferences.getString("max_running_apps", "10")!!.toInt()
            maxAppsLandscape =
                sharedPreferences.getString("max_running_apps_landscape", "10")!!.toInt()
            updateRunningTasks()
        } else if (preference == "activation_method") {
            updateActivationMethod()
        } else if (preference == "handle_opacity")
            dockHandle!!.alpha = sharedPreferences.getString("handle_opacity", "0.5")!!.toFloat()
        else if (preference == "dock_height")
            updateDockHeight()
        else if (preference == "handle_position")
            updateHandlePosition()
        else if (preference.startsWith("show_battery_level"))
            updateBatteryBtn()
        else if (preference == "dock_background_alpha")
            applyDockAlpha()
        else if (preference == "override_dock_background_alpha")
            updateDockBackgroundColor()
        else if (preference == "prefer_last_display") {
            preferSecondaryDisplay = sharedPreferences.getBoolean("prefer_last_display", false)
            if (DeviceUtils.getDisplays(this).size > 1)
                restartUI()
        } else if (preference == "custom_toasts") {
            syncAccessibilityEventTypes()
        }
    }

    private fun updateDockTrigger() {
        if (!isPinned) {
            val height = sharedPreferences.getString("dock_activation_area", "10")!!.toInt()
            dockLayoutParams.height = Utils.dpToPx(context, height)
            windowManager.updateViewLayout(dock, dockLayoutParams)
        }
    }

    private fun updateActivationMethod() {
        if (!isPinned) {
            val method = sharedPreferences.getString("activation_method", "swipe")
            if (method == "swipe") {
                dockHandle!!.visibility = View.GONE
                updateDockTrigger()
                dock!!.visibility = View.VISIBLE
            } else {
                dock!!.visibility = View.GONE
                dockHandle!!.visibility = View.VISIBLE
            }
        }
    }

    private fun applyCompactDockSizing() {
        val metrics = computeDockSizeMetrics(dockHeightDp)
        val navPx = Utils.dpToPx(context, metrics.navButtonSizeDp)
        val navMarginPx = Utils.dpToPx(context, metrics.navButtonMarginDp)
        val navPadPx = Utils.dpToPx(context, metrics.navButtonPaddingDp)
        val assistPadPx = Utils.dpToPx(context, (metrics.navButtonPaddingDp - 2).coerceAtLeast(4))

        fun applyNavSize(view: View, paddingPx: Int) {
            val lp = view.layoutParams
            lp.width = navPx
            lp.height = navPx
            if (lp is ViewGroup.MarginLayoutParams) {
                lp.setMargins(navMarginPx, navMarginPx, navMarginPx, navMarginPx)
            }
            view.layoutParams = lp
            if (paddingPx >= 0) view.setPadding(paddingPx)
        }

        applyNavSize(appsBtn, -1)
        applyNavSize(backBtn, navPadPx)
        applyNavSize(homeBtn, navPadPx)
        applyNavSize(recentBtn, navPadPx)
        applyNavSize(assistBtn, assistPadPx)

        val pinPx = Utils.dpToPx(context, metrics.pinButtonSizeDp)
        val pinMarginPx = Utils.dpToPx(context, metrics.pinButtonMarginDp)
        val pinPadPx = Utils.dpToPx(context, metrics.pinButtonPaddingDp)
        val pinLp = pinBtn.layoutParams
        pinLp.width = pinPx
        pinLp.height = pinPx
        if (pinLp is ViewGroup.MarginLayoutParams) {
            pinLp.setMargins(pinMarginPx, pinMarginPx, pinMarginPx, pinMarginPx)
        }
        pinBtn.layoutParams = pinLp
        pinBtn.setPadding(pinPadPx)

        val statusMarginPx = Utils.dpToPx(context, metrics.statusAreaMarginDp)
        val statusPadPx = Utils.dpToPx(context, metrics.statusAreaPaddingDp)
        val statusLp = statusArea.layoutParams
        if (statusLp is ViewGroup.MarginLayoutParams) {
            statusLp.setMargins(statusMarginPx, statusMarginPx, statusMarginPx, statusMarginPx)
            statusArea.layoutParams = statusLp
        }
        statusArea.setPadding(statusPadPx)

        val trayIconPx = Utils.dpToPx(context, metrics.trayIconSizeDp)
        val wifiIconPx = Utils.dpToPx(context, metrics.wifiIconSizeDp)
        val trayMarginPx = Utils.dpToPx(context, metrics.trayIconMarginDp)
        fun applyTrayIconSize(view: View, widthPx: Int, heightPx: Int) {
            val lp = view.layoutParams
            if (widthPx > 0) lp.width = widthPx
            lp.height = heightPx
            if (lp is ViewGroup.MarginLayoutParams) {
                lp.setMargins(trayMarginPx, trayMarginPx, trayMarginPx, trayMarginPx)
            }
            view.layoutParams = lp
        }
        applyTrayIconSize(notificationBtn, trayIconPx, trayIconPx)
        applyTrayIconSize(volumeBtn, trayIconPx, trayIconPx)
        applyTrayIconSize(bluetoothBtn, trayIconPx, trayIconPx)
        applyTrayIconSize(wifiBtn, wifiIconPx, wifiIconPx)
        applyTrayIconSize(batteryBtn, -1, trayIconPx)
    }

    private fun updateDockHeight() {
        dockHeightDp = (sharedPreferences.getString("dock_height", "56")?.toIntOrNull() ?: 56)
            .coerceIn(36, 70)
        dockHeight = Utils.dpToPx(context, dockHeightDp)
        applyCompactDockSizing()
        notificationLayout?.let { nl ->
            nl.updateDockHeight(dockHeight)
            if (nl.notificationLayout.isAttachedToWindow) {
                windowManager.updateViewLayout(nl.notificationLayout, nl.notificationLayoutParams)
            }
        }
        if (isPinned) {
            dockLayoutParams.height = dockHeight
            windowManager.updateViewLayout(dock, dockLayoutParams)
        }
        updateRunningTasks(recreateAdapter = true)
    }

    private fun placeRunningApps() {
        val layoutParams = RelativeLayout.LayoutParams(
            RelativeLayout.LayoutParams.MATCH_PARENT,
            RelativeLayout.LayoutParams.WRAP_CONTENT
        )
        if (sharedPreferences.getBoolean("center_running_apps", true)) {
            layoutParams.addRule(RelativeLayout.CENTER_IN_PARENT)
        } else {
            layoutParams.addRule(RelativeLayout.END_OF, R.id.nav_panel)
            layoutParams.addRule(RelativeLayout.START_OF, R.id.system_tray)
        }
        tasksGv.layoutParams = layoutParams
    }

    private fun loadPinnedApps() {
        pinnedApps = AppUtils.getPinnedApps(context, AppUtils.DOCK_PINNED_LIST)
    }

    private fun updateRunningTasks(recreateAdapter: Boolean = false, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (now - lastUpdate < 500 && !recreateAdapter && !force)
            return
        lastUpdate = now

        val pinnedSnapshot = if (::pinnedApps.isInitialized) pinnedApps.toList() else emptyList()
        val nApps =
            if (orientation == Configuration.ORIENTATION_PORTRAIT) maxApps else maxAppsLandscape
        val useSystemApp = systemApp
        val hasShizuku = DeviceUtils.hasShizukuPermission()
        if (hasShizuku && activityManagerWrapper?.isAlive() != true) {
            initWrappers()
        }
        val amWrapper = activityManagerWrapper
        val usePrivilegedTasks = shouldUsePrivilegedRunningTasks(
            useSystemApp = useSystemApp,
            hasShizuku = hasShizuku,
            wrapperAlive = amWrapper?.isAlive() == true
        )

        runningTasksJob?.cancel()
        runningTasksJob = serviceScope.launch {
            val (fetchedTasks, dockApps) = withContext(Dispatchers.Default) {
                val apps = ArrayList<DockApp>(pinnedSnapshot.size + nApps)
                for (pinnedApp in pinnedSnapshot) {
                    apps.add(DockApp(pinnedApp.name, pinnedApp.packageName, pinnedApp.icon))
                }

                val taskList: ArrayList<AppTask> = if (usePrivilegedTasks) {
                    val running = if (useSystemApp) {
                        AppUtils.getRunningTasks(activityManager, null, packageManager, nApps)
                    } else {
                        AppUtils.getRunningTasks(activityManager, amWrapper, packageManager, nApps)
                    }
                    for (j in 1..running.size) {
                        val task = running[running.size - j]
                        val index = AppUtils.containsTask(apps, task)
                        if (index != -1)
                            apps[index].addTask(task)
                        else
                            apps.add(DockApp(task))
                    }
                    running
                } else {
                    val recent = AppUtils.getRecentTasks(context, nApps)
                    recent.reversed().forEach { task ->
                        val index = AppUtils.containsTask(apps, task)
                        if (index == -1)
                            apps.add(DockApp(task))
                    }
                    recent
                }
                taskList to apps
            }

            if (!viewsInitialized) return@launch
            tasks = fetchedTasks

            val metrics = computeDockSizeMetrics(dockHeightDp)
            val gridSize = Utils.dpToPx(context, metrics.taskItemWidthDp)
            val targetWidth = computeDockTasksWidth(
                appCount = dockApps.size,
                itemWidth = gridSize,
                dockWidth = dockLayout.width,
                navWidth = if (::navPanel.isInitialized) navPanel.width else 0,
                trayWidth = if (::systemTray.isInitialized) systemTray.width else 0,
                padding = Utils.dpToPx(context, 16)
            )
            if (tasksGv.layoutParams.width != targetWidth) {
                tasksGv.layoutParams.width = targetWidth
                tasksGv.requestLayout()
            }
            val adapter = tasksGv.adapter
            if (adapter is DockAppAdapter && !recreateAdapter)
                adapter.updateApps(dockApps)
            else
                tasksGv.adapter = DockAppAdapter(
                    context,
                    dockApps,
                    this@DockService,
                    iconPackUtils,
                    metrics.iconSizeDp,
                    metrics.iconTopMarginDp
                )
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        orientation = newConfig.orientation
        orientationValue =
            if (orientation == Configuration.ORIENTATION_PORTRAIT) "" else "_landscape"
        if (!viewsInitialized)
            return
        updateRunningTasks()
        updateNavigationBar()
        updateQuickSettings()
        if (::batteryReceiver.isInitialized)
            updateBatteryBtn()
        if (appMenuVisible)
            hideAppMenu()
    }

    private fun updateDockShape() {
        dockLayout.setBackgroundResource(
            if (sharedPreferences.getBoolean(
                    "round_dock",
                    false
                )
            ) R.drawable.round_rect else R.drawable.rect
        )
        updateDockBackgroundColor()
    }

    private fun updateNavigationBar() {
        appsBtn.visibility =
            if (sharedPreferences.getBoolean(
                    "enable_nav_apps$orientationValue",
                    true
                )
            ) View.VISIBLE else View.GONE
        backBtn.visibility =
            if (sharedPreferences.getBoolean(
                    "enable_nav_back$orientationValue",
                    true
                )
            ) View.VISIBLE else View.GONE
        homeBtn.visibility =
            if (sharedPreferences.getBoolean(
                    "enable_nav_home$orientationValue",
                    true
                )
            ) View.VISIBLE else View.GONE
        recentBtn.visibility = if (sharedPreferences.getBoolean(
                "enable_nav_recents$orientationValue",
                true
            )
        ) View.VISIBLE else View.GONE
        assistBtn.visibility = if (sharedPreferences.getBoolean(
                "enable_nav_assist$orientationValue",
                false
            )
        ) View.VISIBLE else View.GONE
    }

    private fun updateQuickSettings() {
        val notifEnabled = sharedPreferences.getBoolean("enable_qs_notif$orientationValue", true)
        notificationBtn.isVisible = notifEnabled

        val bluetoothEnabled =
            sharedPreferences.getBoolean("enable_qs_bluetooth$orientationValue", false)
        bluetoothBtn.isVisible = bluetoothEnabled

        val batteryEnabled =
            sharedPreferences.getBoolean("enable_qs_battery$orientationValue", false)
        batteryBtn.isVisible = batteryEnabled

        val wifiEnabled = sharedPreferences.getBoolean("enable_qs_wifi$orientationValue", true)
        wifiBtn.isVisible = wifiEnabled

        pinBtn.isVisible = sharedPreferences.getBoolean("enable_qs_pin$orientationValue", true)

        val volumeEnabled = sharedPreferences.getBoolean("enable_qs_vol$orientationValue", true)
        volumeBtn.isVisible = volumeEnabled

        dateTv.isVisible = sharedPreferences.getBoolean("enable_qs_date$orientationValue", true)

        val statusEnabled = bluetoothEnabled || batteryEnabled || wifiEnabled || volumeEnabled
        statusArea.isVisible = notifEnabled || statusEnabled
        statusArea.setPadding(if (statusEnabled) Utils.dpToPx(context, 4) else 0)
    }

    private fun launchAssistant() {
        val assistant = sharedPreferences.getString("app_assistant", "")
        if (assistant!!.isNotEmpty()) launchApp(null, assistant) else {
            try {
                startActivity(Intent(Intent.ACTION_ASSIST).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: ActivityNotFoundException) {
            }
        }
    }

    private fun openBluetoothSettings() {
        launchApp(
            null, null,
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        )
    }

    private fun openWiFiSettings() {
        launchApp(
            null, null,
            Intent(Settings.ACTION_WIFI_SETTINGS)
        )
    }

    private fun showSystemWiFiPanel() {
        startActivity(Intent(Settings.Panel.ACTION_WIFI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun toggleQuickSettingsPanel(selectedTab: Int = 0) {
        if (!quickSettingsPanelVisible)
            showQuickSettingsPanel(selectedTab)
        else
            hideQuickSettingsPanel()
    }

    private fun hideQuickSettingsPanel() {
        safeRemoveView(quickSettingsPanel)
        quickSettingsPanelVisible = false
        quickSettingsPanel = null
        notificationsLv = null
        cancelAllNotificationsBtn = null
        emptyNotificationsTv = null
        wifiButton = null
        bluetoothButton = null
    }

    @SuppressLint("ClickableViewAccessibility", "MissingPermission")
    private fun showQuickSettingsPanel(selectedTab: Int = 0) {
        if (appMenuVisible) hideAppMenu()
        if (powerMenuVisible) hidePowerMenu()
        val audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        val layoutParams = Utils.makeWindowParams(
            Utils.dpToPx(context, 400), Utils.dpToPx(context, 305), context,
            preferSecondaryDisplay
        )
        layoutParams.flags =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        layoutParams.y = Utils.dpToPx(context, 2) + dockHeight
        layoutParams.x = Utils.dpToPx(context, 2)
        layoutParams.gravity = Gravity.BOTTOM or Gravity.END
        quickSettingsPanel =
            LayoutInflater.from(ContextThemeWrapper(context, R.style.AppTheme_Dock))
                .inflate(R.layout.quick_settings_panel, null) as LinearLayout
        quickSettingsPanel!!.setOnTouchListener { _, event ->
            val panel = quickSettingsPanel
            if (event.action == MotionEvent.ACTION_OUTSIDE && panel != null
                && (event.y < panel.measuredHeight || event.x < 0f)
            )
                hideQuickSettingsPanel()

            false
        }
        val tabLayout = quickSettingsPanel!!.findViewById<TabLayout>(R.id.qs_tab_layout)
        val notificationArea =
            quickSettingsPanel!!.findViewById<LinearLayout>(R.id.notifications_layout)
        val quickSettingsArea =
            quickSettingsPanel!!.findViewById<LinearLayout>(R.id.quick_settings_layout)
        val cancelAllButton = quickSettingsPanel!!.findViewById<ImageView>(R.id.cancel_all_n_btn)
        cancelAllNotificationsBtn = cancelAllButton
        emptyNotificationsTv = quickSettingsPanel!!.findViewById(R.id.empty_notifications_tv)
        cancelAllButton.setOnClickListener {
            if (cancelAllButton.isEnabled) {
                notificationBridge?.cancelAll()
            }
        }
        val volumeButton = quickSettingsPanel!!.findViewById<ImageView>(R.id.volume_btn)
        val volumeSeekbar = quickSettingsPanel!!.findViewById<SeekBar>(R.id.volume_seekbar)
        val brightnessButton = quickSettingsPanel!!.findViewById<ImageView>(R.id.brightness_btn)
        val brightnessSeekbar = quickSettingsPanel!!.findViewById<SeekBar>(R.id.brightness_seekbar)
        brightnessSeekbar.max = 255
        brightnessSeekbar.progress =
            DeviceUtils.getSystemSetting(this, Settings.System.SCREEN_BRIGHTNESS, "0")
                .toIntOrNull()
                ?.coerceIn(0, 255) ?: 0
        val canWriteSettings = DeviceUtils.canWriteSettings(this)
        brightnessSeekbar.setOnSeekBarChangeListener(object : OnSeekBarChangeListener {
            override fun onProgressChanged(
                seekBar: SeekBar?,
                progress: Int,
                fromUser: Boolean
            ) {
                if (fromUser && canWriteSettings) {
                    DeviceUtils.putSystemSetting(
                        this@DockService,
                        Settings.System.SCREEN_BRIGHTNESS,
                        progress.toString()
                    )
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                if (!canWriteSettings)
                    showSettingsPermissionDialog()
            }

            override fun onStopTrackingTouch(seekBar: SeekBar?) {

            }
        })
        volumeSeekbar.max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        volumeSeekbar.progress = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        volumeSeekbar.setOnSeekBarChangeListener(object : OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, progress, 0)
            }

            override fun onStartTrackingTouch(p1: SeekBar) {}
            override fun onStopTrackingTouch(p1: SeekBar) {}
        })

        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(p0: TabLayout.Tab?) {
                notificationArea.isVisible = p0!!.position == 0
                cancelAllButton.isVisible = p0.position == 0
                quickSettingsArea.isVisible = p0.position == 1
            }

            override fun onTabUnselected(p0: TabLayout.Tab?) {

            }

            override fun onTabReselected(p0: TabLayout.Tab?) {

            }

        })
        tabLayout.selectTab(tabLayout.getTabAt(selectedTab))
        ColorUtils.applySecondaryColor(context, sharedPreferences, volumeButton)
        wifiButton = quickSettingsPanel!!.findViewById(R.id.wifi_btn)
        val wifiTile = quickSettingsPanel!!.findViewById<LinearLayout>(R.id.wifi_tile)
        bluetoothButton = quickSettingsPanel!!.findViewById<ImageView>(R.id.bluetooth_btn)
        val bluetoothTile = quickSettingsPanel!!.findViewById<LinearLayout>(R.id.bluetooth_tile)
        val notificationsBtn = quickSettingsPanel!!.findViewById<ImageView>(R.id.notifications_btn)
        val orientationBtn = quickSettingsPanel!!.findViewById<ImageView>(R.id.btn_orientation)
        val touchModeBtn = quickSettingsPanel!!.findViewById<ImageView>(R.id.btn_touch_mode)
        val screenshotBtn = quickSettingsPanel!!.findViewById<ImageView>(R.id.btn_screenshot)
        val screencapBtn = quickSettingsPanel!!.findViewById<ImageView>(R.id.btn_screencast)
        val settingsBtn = quickSettingsPanel!!.findViewById<ImageView>(R.id.btn_settings)
        wifiButton!!.setOnClickListener {
            if (DeviceUtils.hasShizukuPermission() && wifiManagerWrapper?.isAlive() == true)
                wifiManagerWrapper?.setWifiEnabled(!wifiManager.isWifiEnabled)
            else {
                showSystemWiFiPanel()
                hideQuickSettingsPanel()
            }
        }
        wifiTile.setOnClickListener {
            showSystemWiFiPanel()
            hideQuickSettingsPanel()
        }

        bluetoothButton?.setOnClickListener {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                if (!bluetoothManager.adapter.isEnabled)
                    bluetoothManager.adapter?.enable()
                else
                    bluetoothManager.adapter?.disable()
            } else {
                if (DeviceUtils.hasShizukuPermission() && bluetoothManagerWrapper?.isAlive() == true)
                    bluetoothManagerWrapper?.setBluetoothEnabled(!bluetoothManager.adapter.isEnabled)
                else {
                    openBluetoothSettings()
                }
            }
        }
        bluetoothTile.setOnClickListener {
            openBluetoothSettings()
        }

        notificationsLv = quickSettingsPanel!!.findViewById(R.id.notification_lv)

        ColorUtils.applySecondaryColor(context, sharedPreferences, wifiTile)
        ColorUtils.applySecondaryColor(context, sharedPreferences, bluetoothTile)
        ColorUtils.applySecondaryColor(context, sharedPreferences, brightnessButton)
        ColorUtils.applySecondaryColor(context, sharedPreferences, notificationsBtn)
        ColorUtils.applySecondaryColor(context, sharedPreferences, orientationBtn)
        ColorUtils.applySecondaryColor(context, sharedPreferences, touchModeBtn)
        ColorUtils.applySecondaryColor(context, sharedPreferences, screencapBtn)
        ColorUtils.applySecondaryColor(context, sharedPreferences, screenshotBtn)
        ColorUtils.applySecondaryColor(context, sharedPreferences, settingsBtn)
        touchModeBtn.setOnClickListener {
            hideQuickSettingsPanel()
            DockLayoutDialog(context, true)
        }
        orientationBtn.setImageResource(
            if (sharedPreferences.getBoolean(
                    "lock_landscape",
                    false
                )
            ) R.drawable.ic_screen_rotation_off else R.drawable.ic_screen_rotation_on
        )
        orientationBtn.setOnClickListener {
            val newLocked = !sharedPreferences.getBoolean("lock_landscape", false)
            sharedPreferences.edit {
                putBoolean("lock_landscape", newLocked)
            }
            orientationBtn.setImageResource(
                if (newLocked) R.drawable.ic_screen_rotation_off else R.drawable.ic_screen_rotation_on
            )
        }
        screenshotBtn.setOnClickListener {
            hideQuickSettingsPanel()
            takeScreenshot()
        }
        screencapBtn.setOnClickListener {
            hideQuickSettingsPanel()
            launchApp("standard", sharedPreferences.getString("app_rec", "")!!)
        }
        settingsBtn.setOnClickListener {
            hideQuickSettingsPanel()
            launchApp("standard", packageName)
        }
        notificationsBtn.setImageResource(
            if (sharedPreferences.getBoolean(
                    "show_notifications",
                    true
                )
            ) R.drawable.ic_notifications else R.drawable.ic_notifications_off
        )
        notificationsBtn.setOnClickListener {
            val showNotifications = sharedPreferences.getBoolean("show_notifications", true)
            sharedPreferences.edit { putBoolean("show_notifications", !showNotifications) }
            notificationsBtn.setImageResource(
                if (!showNotifications) R.drawable.ic_notifications else R.drawable.ic_notifications_off
            )
            if (showNotifications) Toast.makeText(
                context,
                R.string.popups_disabled,
                Toast.LENGTH_LONG
            ).show()
        }
        ColorUtils.applyMainColor(context, sharedPreferences, quickSettingsPanel!!)
        windowManager.addView(quickSettingsPanel, layoutParams)
        quickSettingsPanelVisible = true
        updateNotificationArea()
        updateWiFiStatus()
        updateBluetoothStatus()
    }

    private fun updateNotificationArea() {
        val lv = notificationsLv ?: return
        val ignoredApps =
            sharedPreferences.getStringSet("ignored_notifications_panel", setOf())!!
        val notifications = notificationBridge?.notifications
            ?.filterNotNull()
            ?.filterNot { ignoredApps.contains(it.packageName) }
            ?.sortedWith(
                compareByDescending { AppUtils.isMediaNotification(it.notification) && it.isOngoing }
            )
            ?.toTypedArray()
            ?: emptyArray()

        val hasClearable = notifications.any { it.isClearable }
        cancelAllNotificationsBtn?.let { btn ->
            btn.isEnabled = hasClearable
            btn.alpha = if (hasClearable) 1f else 0.3f
        }
        emptyNotificationsTv?.isVisible = notifications.isEmpty()
        lv.isVisible = notifications.isNotEmpty()

        val adapter = lv.adapter
        if (adapter is NotificationAdapter)
            adapter.updateNotifications(notifications)
        else {
            lv.adapter = NotificationAdapter(
                context,
                notifications,
                this
            )
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showPowerMenu() {
        if (quickSettingsPanelVisible) hideQuickSettingsPanel()
        val layoutParams = Utils.makeWindowParams(
            Utils.dpToPx(context, 400),
            Utils.dpToPx(context, 120), context, preferSecondaryDisplay
        )
        layoutParams.gravity = Gravity.CENTER
        layoutParams.flags = (WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
        powerMenu = LayoutInflater.from(context).inflate(R.layout.power_menu, null) as LinearLayout
        powerMenu!!.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE)
                hidePowerMenu()

            false
        }
        val powerOffBtn = powerMenu!!.findViewById<ImageButton>(R.id.power_off_btn)
        val restartBtn = powerMenu!!.findViewById<ImageButton>(R.id.restart_btn)
        val softRestartBtn = powerMenu!!.findViewById<ImageButton>(R.id.soft_restart_btn)
        val lockBtn = powerMenu!!.findViewById<ImageButton>(R.id.lock_btn)
        ColorUtils.applySecondaryColor(context, sharedPreferences, powerOffBtn)
        ColorUtils.applySecondaryColor(context, sharedPreferences, restartBtn)
        ColorUtils.applySecondaryColor(context, sharedPreferences, softRestartBtn)
        ColorUtils.applySecondaryColor(context, sharedPreferences, lockBtn)
        powerOffBtn.setOnClickListener {
            hidePowerMenu()
            DeviceUtils.shutdown()
        }
        restartBtn.setOnClickListener {
            hidePowerMenu()
            DeviceUtils.reboot()
        }
        softRestartBtn.setOnClickListener {
            hidePowerMenu()
            DeviceUtils.softReboot()
        }
        lockBtn.setOnClickListener {
            hidePowerMenu()
            lockScreen()
        }
        ColorUtils.applyMainColor(context, sharedPreferences, powerMenu!!)
        windowManager.addView(powerMenu, layoutParams)
        topRightCorner!!.visibility = if (sharedPreferences.getBoolean(
                "enable_corner_top_right",
                false
            )
        ) View.VISIBLE else View.GONE
        powerMenuVisible = true
    }

    private fun hidePowerMenu() {
        safeRemoveView(powerMenu)
        powerMenuVisible = false
        powerMenu = null
    }

    fun applyTheme() {
        updateDockBackgroundColor()
        ColorUtils.applyMainColor(context, sharedPreferences, appMenu!!)
        ColorUtils.applySecondaryColor(context, sharedPreferences, searchEntry)
        ColorUtils.applySecondaryColor(context, sharedPreferences, backBtn)
        ColorUtils.applySecondaryColor(context, sharedPreferences, homeBtn)
        ColorUtils.applySecondaryColor(context, sharedPreferences, recentBtn)
        ColorUtils.applySecondaryColor(context, sharedPreferences, assistBtn)
        ColorUtils.applySecondaryColor(context, sharedPreferences, pinBtn)
        ColorUtils.applySecondaryColor(context, sharedPreferences, powerBtn)
        ColorUtils.applySecondaryColor(context, sharedPreferences, statusArea)
    }

    private fun updateCorners() {
        topRightCorner!!.visibility = if (sharedPreferences.getBoolean(
                "enable_corner_top_right",
                false
            )
        ) View.VISIBLE else View.GONE
        bottomRightCorner!!.visibility = if (sharedPreferences.getBoolean(
                "enable_corner_bottom_right",
                false
            )
        ) View.VISIBLE else View.GONE
    }

    private fun updateMenuIcon() {
        val iconUri = sharedPreferences.getString("menu_icon_uri", "default")
        if (iconUri == "default") appsBtn.setImageResource(R.drawable.ic_apps_menu) else {
            try {
                val icon = iconUri?.toUri()
                if (icon != null)
                    appsBtn.setImageURI(icon)
            } catch (_: Exception) {
            }
        }
    }

    private fun updateBatteryBtn() {
        if (sharedPreferences.getBoolean("show_battery_level$orientationValue", false)) {
            batteryReceiver.showLevel = true
            batteryBtn.text = "${batteryReceiver.level}%"
        } else {
            batteryReceiver.showLevel = false
            batteryBtn.text = ""
        }
    }

    private var hasFavoriteApps = false

    private fun toggleFavorites(visible: Boolean) {
        favoritesGv.visibility = if (visible) View.VISIBLE else View.GONE
        appsSeparator.visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun loadFavoriteApps(recreateAdapter: Boolean = false) {
        val apps = AppUtils.getPinnedApps(context, AppUtils.PINNED_LIST)
        hasFavoriteApps = apps.isNotEmpty()
        toggleFavorites(hasFavoriteApps)
        val menuFullscreen = sharedPreferences.getBoolean("app_menu_fullscreen", false)
        val phoneLayout = sharedPreferences.getInt("dock_layout", -1) == 0
        val large = menuFullscreen && !phoneLayout
        val existingAdapter = favoritesGv.adapter
        if (existingAdapter is AppAdapter && !recreateAdapter && lastFavoritesLarge == large) {
            existingAdapter.updateApps(apps)
        } else {
            lastFavoritesLarge = large
            favoritesGv.adapter =
                AppAdapter(context, apps, this, large, iconPackUtils)
        }
    }

    fun takeScreenshot() {
        performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
    }

    private fun lockScreen() {
        performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
    }

    private fun updateHandlePositionValues() {
        val position = sharedPreferences.getString("handle_position", "start")
        handleLayoutParams.gravity =
            Gravity.BOTTOM or if (position == "start") Gravity.START else Gravity.END
        if (position == "end") {
            dockHandle!!.setBackgroundResource(R.drawable.dock_handle_bg_end)
            dockHandle!!.setCompoundDrawablesRelativeWithIntrinsicBounds(
                R.drawable.ic_expand_left,
                0,
                0,
                0
            )
        } else {
            dockHandle!!.setBackgroundResource(R.drawable.dock_handle_bg_start)
            dockHandle!!.setCompoundDrawablesRelativeWithIntrinsicBounds(
                R.drawable.ic_expand_right,
                0,
                0,
                0
            )
        }
    }

    private fun updateHandlePosition() {
        updateHandlePositionValues()
        windowManager.updateViewLayout(dockHandle, handleLayoutParams)
    }

    private fun updateDockBackgroundColor() {
        ColorUtils.applyMainColor(context, sharedPreferences, dockLayout)
        if (sharedPreferences.getBoolean("override_dock_background_alpha", false))
            applyDockAlpha()
    }

    private fun applyDockAlpha() {
        val alpha = sharedPreferences.getInt("dock_background_alpha", 255)
        dockLayout.background.alpha = alpha
    }

    override fun onTouch(view: View, motionEvent: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(motionEvent)
        return false
    }

    override fun onDestroy() {
        serviceJob.cancel()
        if (::dockHandler.isInitialized)
            dockHandler.removeCallbacksAndMessages(null)
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        if (::sharedPreferences.isInitialized)
            sharedPreferences.unregisterOnSharedPreferenceChangeListener(this)
        registeredReceivers.forEach { receiver ->
            try {
                unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
            }
        }
        registeredReceivers.clear()
        if (::displayListener.isInitialized && ::displayManager.isInitialized)
            displayManager.unregisterDisplayListener(displayListener)
        if (wifiNetworkCallbackRegistered && ::connectivityManager.isInitialized) {
            try {
                connectivityManager.unregisterNetworkCallback(wifiNetworkCallback)
            } catch (_: IllegalArgumentException) {
            }
            wifiNetworkCallbackRegistered = false
        }
        removeAllViews()
        if (notificationServiceBound) {
            try {
                unbindService(notificationServiceConnection)
            } catch (_: IllegalArgumentException) {
            }
            notificationServiceBound = false
        }
        notificationBridge = null
        destroyWrappers()
        super.onDestroy()
    }

    fun performNavAction(key: String) {
        val action = sharedPreferences.getString("${key}_long_action", "none")
        when (action) {
            NAV_LONG_ACTIONS[0] -> return
            NAV_LONG_ACTIONS[1] -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            NAV_LONG_ACTIONS[2] -> launchAssistant()
            NAV_LONG_ACTIONS[3] -> lockScreen()
            NAV_LONG_ACTIONS[4] -> performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
        }
    }

    private fun createViews() {
        context = DeviceUtils.getDisplayContext(this, preferSecondaryDisplay)
        windowManager = context.getSystemService(WINDOW_SERVICE) as WindowManager
        orientation = context.resources.configuration.orientation
        orientationValue =
            if (orientation == Configuration.ORIENTATION_PORTRAIT) "" else "_landscape"

        createDock()
        createHotCorners()
        createAppMenu()
        notificationLayout = NotificationLayout(
            context,
            sharedPreferences,
            object : NotificationLayout.NotificationCancelListener {
                override fun onNotificationCancel(key: String) {
                    notificationBridge?.mCancelNotification(key)
                }
            })
        windowManager.addView(
            notificationLayout!!.notificationLayout,
            notificationLayout!!.notificationLayoutParams
        )
        applyTheme()
        viewsInitialized = true
    }

    private fun createDock() {
        dock = LayoutInflater.from(
            androidx.appcompat.view.ContextThemeWrapper(
                context,
                R.style.AppTheme_Dock
            )
        ).inflate(R.layout.dock, null) as HoverInterceptorLayout

        dockLayout = dock!!.findViewById(R.id.dock_layout)
        navPanel = dock!!.findViewById(R.id.nav_panel)
        systemTray = dock!!.findViewById(R.id.system_tray)
        dockHandle = LayoutInflater.from(context).inflate(R.layout.dock_handle, null) as Button
        appsBtn = dock!!.findViewById(R.id.apps_btn)
        tasksGv = dock!!.findViewById(R.id.apps_lv)
        val layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
        tasksGv.layoutManager = layoutManager
        backBtn = dock!!.findViewById(R.id.back_btn)
        homeBtn = dock!!.findViewById(R.id.home_btn)
        recentBtn = dock!!.findViewById(R.id.recents_btn)
        assistBtn = dock!!.findViewById(R.id.assist_btn)
        notificationBtn = dock!!.findViewById(R.id.notifications_btn)
        pinBtn = dock!!.findViewById(R.id.pin_btn)
        statusArea = dock!!.findViewById(R.id.status_area)
        bluetoothBtn = dock!!.findViewById(R.id.bluetooth_btn)
        wifiBtn = dock!!.findViewById(R.id.wifi_btn)
        volumeBtn = dock!!.findViewById(R.id.volume_btn)
        batteryBtn = dock!!.findViewById(R.id.battery_btn)
        dateTv = dock!!.findViewById(R.id.date_btn)
        dock!!.setOnHoverListener { _, event ->
            if (event.action == MotionEvent.ACTION_HOVER_ENTER) {
                if (dockLayout.isGone) showDock()
            } else if (event.action == MotionEvent.ACTION_HOVER_EXIT) if (dockLayout.isVisible) {
                hideDock(500)
            }
            false
        }
        gestureDetector = GestureDetector(context, object : OnSwipeListener() {
            override fun onSwipe(direction: Direction): Boolean {
                if (direction == Direction.DOWN) {
                    if (appMenuVisible) hideAppMenu() else unpinDock()
                } else if (direction == Direction.LEFT) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
                return true
            }
        })
        dock!!.setOnTouchListener(this)
        dockLayout.setOnTouchListener(this)
        dockHandle!!.alpha = sharedPreferences.getString("handle_opacity", "0.5")!!.toFloat()
        dockHandle!!.setOnClickListener { pinDock() }
        appsBtn.setOnClickListener { toggleAppMenu() }
        appsBtn.setOnLongClickListener {
            launchApp(
                null, null,
                Intent(Settings.ACTION_APPLICATION_SETTINGS)
            )
            true
        }
        assistBtn.setOnClickListener { launchAssistant() }

        backBtn.setOnClickListener { performGlobalAction(GLOBAL_ACTION_BACK) }
        backBtn.setOnLongClickListener {
            performNavAction("enable_nav_back")
            true
        }
        homeBtn.setOnClickListener { performGlobalAction(GLOBAL_ACTION_HOME) }
        homeBtn.setOnLongClickListener {
            performNavAction("enable_nav_home")
            true
        }
        recentBtn.setOnClickListener { performGlobalAction(GLOBAL_ACTION_RECENTS) }
        recentBtn.setOnLongClickListener {
            performNavAction("enable_nav_recents")
            true
        }

        notificationBtn.setOnClickListener {
            if (sharedPreferences.getBoolean("enable_notif_panel", true)) {
                if (DeviceUtils.isServiceRunning(this, NotificationService::class.java)) {
                    toggleQuickSettingsPanel()
                } else {
                    NotificationPermissionDialog(this, true)
                }
            } else performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
        }
        pinBtn.setOnClickListener { togglePin() }
        statusArea.setOnClickListener {
            toggleQuickSettingsPanel(1)
        }
        val volumeScrollListener = View.OnGenericMotionListener { _, event ->
            if (event.action == MotionEvent.ACTION_SCROLL) {
                val direction = computeVolumeAdjustDirection(
                    event.getAxisValue(MotionEvent.AXIS_VSCROLL)
                )
                if (direction != AudioManager.ADJUST_SAME) {
                    val audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        direction,
                        AudioManager.FLAG_SHOW_UI
                    )
                    return@OnGenericMotionListener true
                }
            }
            false
        }
        statusArea.setOnGenericMotionListener(volumeScrollListener)
        volumeBtn.setOnGenericMotionListener(volumeScrollListener)
        dateTv.setOnClickListener {
            launchApp(
                null,
                sharedPreferences.getString("app_clock", "com.android.deskclock")!!
            )
        }
        dateTv.setOnLongClickListener {
            launchApp(
                null, null,
                Intent(Settings.ACTION_DATE_SETTINGS)
            )
            true
        }

        dockHeightDp = (sharedPreferences.getString("dock_height", "56")!!.toIntOrNull() ?: 56)
            .coerceIn(36, 70)
        dockHeight = Utils.dpToPx(context, dockHeightDp)
        applyCompactDockSizing()
        dockLayoutParams =
            Utils.makeWindowParams(-1, dockHeight, context, preferSecondaryDisplay)
        dockLayoutParams.screenOrientation =
            if (sharedPreferences.getBoolean("lock_landscape", false))
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            else
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED


        updateNavigationBar()
        updateQuickSettings()
        updateDockShape()
        updateMenuIcon()
        loadPinnedApps()
        placeRunningApps()

        dockLayoutParams.gravity = Gravity.BOTTOM or Gravity.START
        windowManager.addView(dock, dockLayoutParams)

        //Dock handle
        handleLayoutParams = Utils.makeWindowParams(
            Utils.dpToPx(context, 22), -2, context,
            preferSecondaryDisplay
        )
        updateHandlePositionValues()
        windowManager.addView(dockHandle, handleLayoutParams)
    }

    private fun createHotCorners() {
        topRightCorner = Button(context)
        topRightCorner!!.setBackgroundResource(R.drawable.corner_background)
        bottomRightCorner = Button(context)
        bottomRightCorner!!.setBackgroundResource(R.drawable.corner_background)
        topRightCorner!!.setOnHoverListener(HotCornersHoverListener("enable_corner_top_right"))
        bottomRightCorner!!.setOnHoverListener(HotCornersHoverListener("enable_corner_bottom_right"))
        updateCorners()
        val cornersLayoutParams = Utils.makeWindowParams(
            Utils.dpToPx(context, 2), -2, context,
            preferSecondaryDisplay
        )
        cornersLayoutParams.gravity = Gravity.TOP or Gravity.END
        windowManager.addView(topRightCorner, cornersLayoutParams)
        cornersLayoutParams.gravity = Gravity.BOTTOM or Gravity.END
        windowManager.addView(bottomRightCorner, cornersLayoutParams)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createAppMenu() {
        appMenu = LayoutInflater.from(ContextThemeWrapper(context, R.style.AppTheme_Dock))
            .inflate(R.layout.apps_menu, null) as LinearLayout
        searchEntry = appMenu!!.findViewById(R.id.search_entry)
        searchEt = appMenu!!.findViewById(R.id.menu_et)
        powerBtn = appMenu!!.findViewById(R.id.power_btn)
        appsGv = appMenu!!.findViewById(R.id.menu_applist_lv)
        appsGv.setHasFixedSize(true)
        appsGv.layoutManager = GridLayoutManager(context, 5)
        favoritesGv = appMenu!!.findViewById(R.id.fav_applist_lv)
        favoritesGv.layoutManager = GridLayoutManager(context, 5)
        searchLayout = appMenu!!.findViewById(R.id.search_layout)
        searchTv = appMenu!!.findViewById(R.id.search_tv)
        appsSeparator = appMenu!!.findViewById(R.id.apps_separator)
        val avatarIv = appMenu!!.findViewById<ImageView>(R.id.avatar_iv)
        powerBtn.setOnClickListener {
            if (sharedPreferences.getBoolean("enable_power_menu", false)) {
                if (powerMenuVisible) hidePowerMenu() else showPowerMenu()
            } else performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
            hideAppMenu()
        }
        searchTv.setOnClickListener {
            launchWebSearch(searchEt.text.toString())
        }

        searchEt.addTextChangedListener { text ->
            if (text != null) {
                val appAdapter = appsGv.adapter as? AppAdapter
                appAdapter?.filter(text.toString())
                if (text.length > 1) {
                    searchLayout.visibility = View.VISIBLE
                    searchTv.text =
                        getString(R.string.search_for) + " \"" + text + "\" " + getString(R.string.on_google)
                    toggleFavorites(false)
                } else {
                    searchLayout.visibility = View.GONE
                    toggleFavorites(hasFavoriteApps)
                }
            }
        }

        searchEt.setOnKeyListener { _, code, event ->
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (code == KeyEvent.KEYCODE_ESCAPE) {
                    hideAppMenu()
                    return@setOnKeyListener true
                } else if (code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                    val appAdapter = appsGv.adapter as? AppAdapter
                    when (val action = resolveSearchEnterAction(
                        searchEt.text.toString(),
                        event.isShiftPressed,
                        appAdapter?.getFirstApp()
                    )) {
                        is SearchEnterAction.LaunchApp -> {
                            onAppClicked(action.app, searchEt)
                            return@setOnKeyListener true
                        }
                        is SearchEnterAction.WebSearch -> {
                            launchWebSearch(action.query)
                            return@setOnKeyListener true
                        }
                        SearchEnterAction.None -> Unit
                    }
                } else if (code == KeyEvent.KEYCODE_DPAD_DOWN)
                    appsGv.requestFocus()
            }
            false
        }

        avatarIv.setOnClickListener {
            if (AppUtils.isSystemApp(context, packageName))
                launchApp(null, null, Intent("android.settings.USER_SETTINGS"))
            else
                launchApp(null, null, Intent(this, MainActivity::class.java))
        }

        updateAppMenu()

        //TODO: Filter app button menu click only
        appMenu!!.setOnTouchListener { _, event ->
            val menu = appMenu
            if (event.action == MotionEvent.ACTION_OUTSIDE && menu != null
                && (event.y < menu.measuredHeight || event.x > menu.measuredWidth || event.x < 0f)
            ) {
                hideAppMenu()
            }
            false
        }
    }

    private fun restartUI() {
        runningTasksJob?.cancel()
        avatarLoadJob?.cancel()
        hideDockRunnable?.let { dockHandler.removeCallbacks(it) }
        hideDockRunnable = null
        cachedInstalledApps = null
        cachedAvatarUri = null
        cachedAvatarBitmap = null
        lastAppMenuLarge = null
        lastFavoritesLarge = null
        PinnedAppsRepository.invalidate()
        PinnedShortcutsRepository.invalidate()
        AppMetadataCache.invalidateAll()
        ColorUtils.clearDominantColorCache()
        removeAllViews()
        createViews()
        updateBatteryBtn()
        loadIconPackAsync(sharedPreferences.getString("icon_pack", "")!!)
        if (sharedPreferences.getBoolean("pin_dock", true))
            pinDock()
        else
            Toast.makeText(context, R.string.start_message, Toast.LENGTH_LONG).show()
    }

    fun showFirstDockHideDialog(activationMethod: String) {
        val dialog = DockDialog(context, true)
        dialog.setTitle(R.string.dock_hidden)
        val message =
            if (activationMethod == "swipe") R.string.dock_hidden_message_swipe else R.string.dock_hidden_message_handle
        dialog.setMessage(message)
        dialog.setPositiveButton(R.string.close, null)
        dialog.setCancelable(false)
        dialog.show()
        sharedPreferences.edit { putBoolean("first_hide", false) }
    }

    private fun updateWiFiStatus() {
        val wifiIcon = AppCompatResources.getDrawable(this, R.drawable.ic_wifi_on)!!
        val enabled = wifiManager.isWifiEnabled
        if (quickSettingsPanelVisible) {
            if (enabled) {
                wifiIcon.setColorFilter(
                    getMainColors(sharedPreferences, context)[0],
                    PorterDuff.Mode.SRC_ATOP
                )
                ColorUtils.applyColor(wifiButton!!, getColor(R.color.action))
            } else {
                ColorUtils.applyMainColor(context, sharedPreferences, wifiButton!!)
            }
            wifiButton?.setImageDrawable(wifiIcon)
            val wifiSsidTv = quickSettingsPanel!!.findViewById<TextView>(R.id.wifi_ssid_tv)
            wifiManagerWrapper?.getConnectionInfo()?.let {
                if (it.ssid.startsWith("<") && it.ssid.endsWith(">"))
                    wifiSsidTv.isVisible = false
                else {
                    wifiSsidTv.isVisible = true
                    wifiSsidTv.text = it.ssid.replace("\"", "")
                }
            }
        }
        wifiBtn.setImageResource(if (enabled) R.drawable.ic_wifi_on else R.drawable.ic_wifi_off)
    }

    private fun updateBluetoothStatus() {
        val bluetoothIcon = AppCompatResources.getDrawable(this, R.drawable.ic_bluetooth)!!
        val enabled = bluetoothManager.adapter?.isEnabled ?: false
        if (quickSettingsPanelVisible) {
            if (enabled) {
                bluetoothIcon.setColorFilter(
                    getMainColors(sharedPreferences, context)[0],
                    PorterDuff.Mode.SRC_ATOP
                )
                ColorUtils.applyColor(bluetoothButton!!, getColor(R.color.action))
            } else {
                ColorUtils.applyMainColor(context, sharedPreferences, bluetoothButton!!)
            }
            bluetoothButton?.setImageDrawable(bluetoothIcon)
        }
        bluetoothBtn.setImageResource(if (enabled) R.drawable.ic_bluetooth else R.drawable.ic_bluetooth_off)
    }

    private fun removeAllViews() {
        viewsInitialized = false
        safeRemoveView(dock, immediate = true)
        safeRemoveView(dockHandle, immediate = true)
        safeRemoveView(appMenu, immediate = true)
        safeRemoveView(quickSettingsPanel, immediate = true)
        safeRemoveView(powerMenu, immediate = true)
        safeRemoveView(topRightCorner, immediate = true)
        safeRemoveView(bottomRightCorner, immediate = true)
        safeRemoveView(notificationLayout?.notificationLayout, immediate = true)

        dock = null
        dockHandle = null
        appMenu = null
        quickSettingsPanel = null
        powerMenu = null
        notificationsLv = null
        cancelAllNotificationsBtn = null
        emptyNotificationsTv = null
        wifiButton = null
        bluetoothButton = null
        topRightCorner = null
        bottomRightCorner = null
        notificationLayout = null
        appMenuVisible = false
        quickSettingsPanelVisible = false
        powerMenuVisible = false
    }

    inner class HotCornersHoverListener(val key: String) : View.OnHoverListener {
        override fun onHover(
            v: View?,
            event: MotionEvent
        ): Boolean {
            if (event.action == MotionEvent.ACTION_HOVER_ENTER && v != null) {
                val delay =
                    sharedPreferences.getString("hot_corners_delay", "300")?.toLongOrNull() ?: 300L
                dockHandler.postDelayed({
                    if (v.isHovered)
                        performNavAction(key)
                }, delay)
            }
            return false
        }
    }

    private fun bindNotificationService() {
        if (notificationBridge != null)
            return
        notificationServiceBound = bindService(
            Intent(
                this,
                NotificationService::class.java
            ).setAction(ACTION_BIND_NOTIFICATION_SERVICE), notificationServiceConnection,
            BIND_AUTO_CREATE
        )
    }

    private val notificationServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(
            p0: ComponentName?,
            p1: IBinder?
        ) {
            notificationBridge = INotificationServiceBridge.Stub.asInterface(p1)
            dockHandler.post {
                if (!viewsInitialized) return@post
                updateNotificationCount()
                if (quickSettingsPanelVisible)
                    updateNotificationArea()
            }
            notificationBridge?.registerCallback(object : INotificationCallback.Stub() {
                override fun onNotificationPosted(sbn: StatusBarNotification?) {
                    if (sbn == null) return
                    dockHandler.post {
                        if (!viewsInitialized) return@post
                        if (quickSettingsPanelVisible)
                            updateNotificationArea()
                        updateNotificationCount()
                        notificationLayout?.let {
                            it.updateNotificationLayout(sbn)
                            if (it.notificationLayout.isAttachedToWindow) {
                                windowManager.updateViewLayout(
                                    it.notificationLayout,
                                    it.notificationLayoutParams
                                )
                            }
                        }
                    }
                }

                override fun onNotificationRemoved(sbn: StatusBarNotification?) {
                    dockHandler.post {
                        if (!viewsInitialized) return@post
                        if (quickSettingsPanelVisible)
                            updateNotificationArea()
                        updateNotificationCount()
                    }
                }

            })
        }

        override fun onServiceDisconnected(p0: ComponentName?) {
            notificationBridge = null
        }

    }

    override fun onNotificationClicked(sbn: StatusBarNotification, item: View) {
        val notification = sbn.notification
        if (notification.contentIntent != null) {
            try {
                notification.contentIntent.send()
                if (sbn.isClearable)
                    notificationBridge?.mCancelNotification(sbn.key)
            } catch (_: CanceledException) {
            }
        }
    }

    override fun onNotificationLongClicked(notification: StatusBarNotification, item: View) {
        item.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val dialog = DockDialog(context, true)
        dialog.setTitle(R.string.hide_notifications)
        dialog.setMessage(R.string.hide_notification_panel)
        dialog.setNegativeButton(R.string.cancel, null)
        dialog.setPositiveButton(
            R.string.hide
        ) { dialog, which ->
            val savedApps = sharedPreferences.getStringSet(
                "ignored_notifications_panel",
                setOf()
            )!!
            val ignoredApps = mutableSetOf<String>()
            ignoredApps.addAll(savedApps)
            ignoredApps.add(notification.packageName)
            sharedPreferences.edit { putStringSet("ignored_notifications_panel", ignoredApps) }
            Toast.makeText(
                this@DockService,
                R.string.silenced_notifications,
                Toast.LENGTH_LONG
            )
                .show()
        }
        dialog.show()
    }

    override fun onNotificationCancelClicked(notification: StatusBarNotification, item: View) {
        notificationBridge?.mCancelNotification(notification.key)
    }

    private fun updateNotificationCount() {
        val count = notificationBridge?.notificationCount ?: 0
        if (count > 0) {
            notificationBtn.setBackgroundResource(R.drawable.circle)
            notificationBtn.text = count.toString()
        } else {
            notificationBtn.setBackgroundResource(R.drawable.ic_expand_up_circle)
            notificationBtn.text = ""
        }
    }

    private fun showSettingsPermissionDialog() {
        val dialog = DockDialog(context, true)
        dialog.setTitle(R.string.missing_permission)
        dialog.setMessage(R.string.write_settings_desc)
        dialog.setNegativeButton(R.string.cancel, null)
        dialog.setPositiveButton(
            R.string.manage
        ) { dialog, which ->
            launchApp(
                null, null, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData("package:${packageName}".toUri())
            )
        }
        dialog.show()
    }

    private val wifiNetworkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            serviceScope.launch {
                if (viewsInitialized && quickSettingsPanelVisible)
                    updateWiFiStatus()
            }
        }

        override fun onLost(network: Network) {
            serviceScope.launch {
                if (viewsInitialized && quickSettingsPanelVisible)
                    updateWiFiStatus()
            }
        }

    }
}
