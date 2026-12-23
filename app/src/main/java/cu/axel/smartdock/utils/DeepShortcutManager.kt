package cu.axel.smartdock.utils

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserHandle
import android.os.UserManager

/**
 * Performs operations related to deep shortcuts, such as querying for them, pinning them, etc.
 */
object DeepShortcutManager {
    //TODO: Add free form support
    fun startShortcut(shortcutInfo: ShortcutInfo, context: Context) {
        startShortcut(context, shortcutInfo.`package`, shortcutInfo.id, shortcutInfo.userHandle)
    }

    fun startShortcut(
        context: Context,
        packageName: String,
        shortcutId: String,
        userHandle: UserHandle = Process.myUserHandle()
    ): Boolean {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        return try {
            launcherApps.startShortcut(packageName, shortcutId, null, null, userHandle)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getShortcutIcon(shortcutInfo: ShortcutInfo, context: Context): Drawable? {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        try {
            val density = context.resources.displayMetrics.density * 48
            return launcherApps.getShortcutIconDrawable(shortcutInfo, density.toInt())
        } catch (_: Exception) {
        }
        return null
    }

    fun getShortcuts(app: String, context: Context): List<ShortcutInfo>? {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val queryParams = LauncherApps.ShortcutQuery()
        queryParams.setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
        )
        queryParams.setPackage(app)
        return try {
            launcherApps.getShortcuts(queryParams, Process.myUserHandle())
        } catch (_: Exception) {
            null
        }
    }

    fun getPinnedShortcuts(context: Context): List<ShortcutInfo> {
        if (!hasHostPermission(context)) return emptyList()
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
        val result = ArrayList<ShortcutInfo>()
        for (profile in userManager.userProfiles) {
            val queryParams = LauncherApps.ShortcutQuery().apply {
                setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
            }
            try {
                launcherApps.getShortcuts(queryParams, profile)?.let { result.addAll(it) }
            } catch (_: Exception) {
            }
        }
        return result
    }

    fun updatePinnedShortcutsForPackage(
        context: Context,
        packageName: String,
        shortcutIds: List<String>,
        userHandle: UserHandle = Process.myUserHandle()
    ) {
        if (!hasHostPermission(context)) return
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        try {
            launcherApps.pinShortcuts(packageName, shortcutIds, userHandle)
        } catch (_: Exception) {
        }
    }

    fun hasHostPermission(context: Context): Boolean {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        return try {
            launcherApps.hasShortcutHostPermission()
        } catch (_: Exception) {
            false
        }
    }
}
