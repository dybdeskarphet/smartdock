package cu.axel.smartdock.utils

import android.app.ActivityManager
import android.app.ActivityOptions
import android.app.Notification
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.os.UserManager
import android.view.Display
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.net.toUri
import androidx.preference.PreferenceManager
import cu.axel.smartdock.models.App
import cu.axel.smartdock.models.AppTask
import cu.axel.smartdock.models.DockApp
import cu.axel.smartdock.models.WINDOWING_MODE_FREEFORM
import cu.axel.smartdock.models.WINDOWING_MODE_FULLSCREEN
import cu.axel.smartdock.wrappers.ActivityManagerWrapper
import java.io.File
import kotlin.math.max

object AppUtils {
    const val PINNED_LIST = "pinned.lst"
    const val DOCK_PINNED_LIST = "dock_pinned.lst"
    const val DESKTOP_LIST = "desktop.lst"
    var currentApp = ""
    fun getInstalledPackages(context: Context): List<App> {
        val apps = ArrayList<App>()
        val packages = context.packageManager.getInstalledPackages(0)
        packages.forEach { packageInfo ->
            val appInfo = packageInfo.applicationInfo
            if (appInfo != null) {
                apps.add(
                    App(
                        appInfo.loadLabel(context.packageManager).toString(),
                        appInfo.packageName,
                        appInfo.loadIcon(context.packageManager)
                    )
                )
            }
        }
        return apps.sortedWith(compareBy { it.name })
    }

    fun getInstalledApps(context: Context): ArrayList<App> {
        val apps = ArrayList<App>()
        val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        var appsInfo = mutableListOf<LauncherActivityInfo>()
        for (profile in userManager.userProfiles) appsInfo.addAll(
            launcherApps.getActivityList(
                null,
                profile
            )
        )

        appsInfo = appsInfo.sortedWith(compareBy { it.label.toString() }).toMutableList()

        //TODO: Filter Google App
        for (appInfo in appsInfo) {
            apps.add(
                App(
                    appInfo.label.toString(),
                    appInfo.componentName.packageName,
                    appInfo.getIcon(0),
                    appInfo.componentName,
                    appInfo.user
                )
            )
        }
        return apps
    }

    fun getPinnedApps(context: Context, type: String): ArrayList<App> {
        val file = File(context.filesDir, type)
        val apps = ArrayList<App>()
        val appsInfo = mutableListOf<LauncherActivityInfo>()
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
        if (file.exists()) {
            for (line in file.readLines()) {
                if (line.isBlank()) continue
                val info = line.split(" ")
                val packageName = info[0]
                val userHandle = userManager.getUserForSerialNumber(info[1].toLong())
                val list = launcherApps.getActivityList(packageName, userHandle)
                if (list.isNullOrEmpty()) unpinApp(context, packageName, type)
                appsInfo.addAll(list)
            }
        }

        for (appInfo in appsInfo) {
            apps.add(
                App(
                    appInfo.label.toString(),
                    appInfo.componentName.packageName,
                    appInfo.getIcon(0),
                    appInfo.componentName,
                    appInfo.user
                )
            )
        }
        return apps
    }

    fun pinApp(context: Context, app: App, type: String) {
        val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
        val file = File(context.filesDir, type)
        file.appendText("${app.packageName} ${userManager.getSerialNumberForUser(app.userHandle)}\n")
    }

    fun unpinApp(context: Context, packageName: String, type: String) {
        val file = File(context.filesDir, type)
        val updatedList = file.readLines().filter { it.split(" ")[0] != packageName }
        if (updatedList.isNotEmpty()) file.writeText(updatedList.joinToString("\n") + "\n")
        else {
            file.writeText("")
        }
    }

    fun moveApp(context: Context, app: App, type: String, direction: Int) {
        val file = File(context.filesDir, type)
        val lines = file.readLines().toMutableList()

        val lineIndex = lines.indexOfFirst { it.split(" ")[0] == app.packageName }

        if (lineIndex != -1) {
            if (direction == 0 && lineIndex > 0) {
                val line = lines.removeAt(lineIndex)
                lines.add(lineIndex - 1, line)
            } else if (direction == 1 && lineIndex < lines.size - 1) {
                val line = lines.removeAt(lineIndex)
                lines.add(lineIndex + 1, line)
            }

            file.writeText(lines.joinToString("\n") + "\n")
        }
    }

    fun isPinned(context: Context, app: App, type: String): Boolean {
        val file = File(context.filesDir, type)
        if (!file.exists()) return false
        file.readLines().forEach { line ->
            if (line.split(" ")[0] == app.packageName) return true
        }
        return false
    }

    fun isGame(packageManager: PackageManager, packageName: String): Boolean {
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            info.category == ApplicationInfo.CATEGORY_GAME
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private val getWindowingModeMethod by lazy {
        runCatching {
            ActivityManager.RunningTaskInfo::class.java.getMethod("getWindowingMode")
        }.getOrNull()
    }

    private fun getCurrentLauncher(packageManager: PackageManager): String {
        val intent = Intent(Intent.ACTION_MAIN)
        intent.addCategory(Intent.CATEGORY_HOME)
        val resolveInfo = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolveInfo?.activityInfo?.packageName ?: ""
    }

    fun getRunningTasks(
        activityManager: ActivityManager,
        iActivityManager: ActivityManagerWrapper? = null,
        packageManager: PackageManager,
        max: Int
    ): ArrayList<AppTask> {
        val tasksInfo =
            iActivityManager?.getRunningTasks(max) ?: activityManager.getRunningTasks(max)
        if (tasksInfo.isNullOrEmpty()) return ArrayList()
        tasksInfo.firstOrNull()?.baseActivity?.packageName?.let { currentApp = it }
        val currentLauncher = getCurrentLauncher(packageManager)
        val appTasks = ArrayList<AppTask>()
        for (taskInfo in tasksInfo) {
            try {
                val baseActivity = taskInfo.baseActivity ?: continue
                val topActivity = taskInfo.topActivity ?: continue

                //Exclude systemui, launcher and other system apps from the tasklist
                if (baseActivity.packageName.contains("com.android.systemui") || baseActivity.packageName.contains(
                        "com.google.android.packageinstaller"
                    ) || baseActivity.className == "com.android.quickstep.RecentsActivity"
                ) continue

                //Hack to save Dock settings activity from being excluded
                if (!(topActivity.className == "cu.axel.smartdock.activities.MainActivity" || topActivity.className == "cu.axel.smartdock.activities.DebugActivity")
                    && currentLauncher.isNotEmpty()
                    && topActivity.packageName == currentLauncher
                ) continue

                if (!taskInfo.isRunning)
                    continue

                val windowingMode =
                    runCatching { getWindowingModeMethod?.invoke(taskInfo) as? Int }.getOrNull() ?: -1

                appTasks.add(
                    AppTask(
                        taskInfo.id,
                        packageManager.getActivityInfo(topActivity, 0)
                            .loadLabel(packageManager).toString(),
                        topActivity.packageName,
                        packageManager.getActivityIcon(topActivity),
                        windowingMode
                    )
                )
            } catch (_: PackageManager.NameNotFoundException) {
            }
        }
        return appTasks
    }

    fun getRecentTasks(context: Context, max: Int): ArrayList<AppTask> {
        val ignoredApps =
            listOf<String>(context.packageName, getCurrentLauncher(context.packageManager))
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val start = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        val usageStats = usm.queryUsageStats(
            UsageStatsManager.INTERVAL_BEST, start, System.currentTimeMillis()
        ).sortedWith(compareByDescending { it.lastTimeUsed })
            .filterNot { ignoredApps.contains(it.packageName) }
        val appTasks = ArrayList<AppTask>()
        if (usageStats.isNotEmpty())
            currentApp = usageStats[0].packageName
        for (stat in usageStats) {
            val app = stat.packageName
            try {
                if (isLaunchable(context, app)) {
                    appTasks.add(
                        AppTask(
                            -1,
                            getPackageLabel(context, app),
                            app,
                            context.packageManager.getApplicationIcon(app)
                        )
                    )
                }
            } catch (_: PackageManager.NameNotFoundException) {
            }
            if (appTasks.size >= max) break
        }
        return appTasks
    }

    fun isSystemApp(context: Context, app: String): Boolean {
        return try {
            val appInfo = context.packageManager.getApplicationInfo(app, 0)
            appInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun isLaunchable(context: Context, app: String): Boolean {
        val resolveInfo = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(app), 0
        )
        return resolveInfo.isNotEmpty()
    }

    fun getPackageLabel(context: Context, packageName: String): String {
        try {
            val packageManager = context.packageManager
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            return packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: PackageManager.NameNotFoundException) {
        }
        return ""
    }

    fun getAppIcon(context: Context, app: String): Drawable {
        return try {
            context.packageManager.getApplicationIcon(app)
        } catch (_: PackageManager.NameNotFoundException) {
            AppCompatResources.getDrawable(context, android.R.drawable.sym_def_app_icon)!!
        }
    }

    fun makeLaunchBounds(
        context: Context, mode: String, dockHeight: Int, displayId: Int = Display.DEFAULT_DISPLAY
    ): Rect {
        val sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)
        val bounds = DeviceUtils.getDisplayBounds(context, displayId)
        val statusBarHeight = DeviceUtils.getStatusBarHeight(context)
        val navHeight = DeviceUtils.getNavBarHeight(context)
        val scaleFactor = sharedPreferences.getString("scale_factor", "1.0")?.toFloatOrNull() ?: 1.0f
        return computeLaunchBounds(
            mode = mode,
            deviceWidth = bounds.width(),
            deviceHeight = bounds.height(),
            statusBarHeight = statusBarHeight,
            navHeight = navHeight,
            dockHeight = dockHeight,
            applyNavbarFix = DeviceUtils.shouldApplyNavbarFix(),
            scaleFactor = scaleFactor
        )
    }

    internal fun computeLaunchBounds(
        mode: String,
        deviceWidth: Int,
        deviceHeight: Int,
        statusBarHeight: Int,
        navHeight: Int,
        dockHeight: Int,
        applyNavbarFix: Boolean,
        scaleFactor: Float
    ): Rect {
        val safeScale = if (scaleFactor > 0f && scaleFactor.isFinite()) scaleFactor else 1.0f
        val bottomReserve = if (applyNavbarFix) max(dockHeight, navHeight) else dockHeight
        val usableTop = statusBarHeight.coerceAtLeast(0)
        val usableBottom = (deviceHeight - bottomReserve).coerceAtLeast(usableTop)
        val usableHeight = (usableBottom - usableTop).coerceAtLeast(0)

        return when (mode) {
            "fullscreen" -> Rect(0, 0, deviceWidth, deviceHeight)
            "maximized" -> Rect(0, usableTop, deviceWidth, usableBottom)
            "standard" -> {
                val marginX = (deviceWidth / (5f * safeScale)).toInt().coerceIn(0, deviceWidth / 3)
                val marginY = (usableHeight / (7f * safeScale)).toInt().coerceIn(0, usableHeight / 3)
                Rect(marginX, usableTop + marginY, deviceWidth - marginX, usableBottom - marginY)
            }
            "portrait" -> {
                val marginX = deviceWidth / 3
                val marginY = usableHeight / 15
                Rect(marginX, usableTop + marginY, deviceWidth - marginX, usableBottom - marginY)
            }
            "tiled-left" -> Rect(0, usableTop, deviceWidth / 2, usableBottom)
            "tiled-right" -> Rect(deviceWidth / 2, usableTop, deviceWidth, usableBottom)
            "tiled-top" -> Rect(0, usableTop, deviceWidth, usableTop + usableHeight / 2)
            "tiled-bottom" -> Rect(0, usableTop + usableHeight / 2, deviceWidth, usableBottom)
            else -> Rect(0, usableTop, deviceWidth, usableBottom)
        }
    }

    fun makeActivityOptions(
        context: Context, mode: String, dockHeight: Int, displayId: Int
    ): ActivityOptions {
        val sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)
        val secondary = sharedPreferences.getBoolean("prefer_last_display", false)

        val display =
            if (displayId != Display.DEFAULT_DISPLAY)
                displayId
            else
                if (secondary)
                    DeviceUtils.getSecondaryDisplay(context).displayId
                else 0
        val options: ActivityOptions = ActivityOptions.makeBasic()

        val windowMode: Int
        if (mode == "fullscreen")
            windowMode = WINDOWING_MODE_FULLSCREEN
        else {
            windowMode = WINDOWING_MODE_FREEFORM
            options.launchBounds = makeLaunchBounds(
                context, mode, dockHeight, display
            )
        }
        options.launchDisplayId = display
        val methodName = "setLaunchWindowingMode"
        val method = ActivityOptions::class.java.getMethod(methodName, Int::class.javaPrimitiveType)
        method.invoke(options, windowMode)
        return options
    }

    fun resizeTask(
        context: Context,
        mode: String,
        taskId: Int,
        dockHeight: Int,
        activityManagerWrapper: ActivityManagerWrapper? = null
    ) {
        if (taskId < 0) return
        val bounds = makeLaunchBounds(context, mode, dockHeight)
        if (activityManagerWrapper?.isAlive() == true) {
            activityManagerWrapper.resizeTask(taskId, bounds)
        } else {
            DeviceUtils.runAsRoot(
                "am task resize $taskId ${bounds.left} ${bounds.top} ${bounds.right} ${bounds.bottom}"
            )
        }
    }

    fun containsTask(apps: ArrayList<DockApp>, task: AppTask): Int {
        for (i in apps.indices) {
            if (apps[i].packageName == task.packageName) return i
        }
        return -1
    }

    fun isMediaNotification(notification: Notification) =
        notification.extras[Notification.EXTRA_TEMPLATE].toString() == "android.app.Notification\$MediaStyle"

    fun uninstallApp(context: Context, packageName: String) {
        if (isSystemApp(context, packageName))
            DeviceUtils.runAsRoot("pm uninstall --user 0 $packageName")
        else context.startActivity(
            Intent(
                Intent.ACTION_UNINSTALL_PACKAGE,
                "package:$packageName".toUri()
            )
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
