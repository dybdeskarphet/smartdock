package cu.axel.smartdock.utils

import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.UserManager
import cu.axel.smartdock.models.App
import java.io.File

internal data class PinnedEntry(val packageName: String, val userSerial: Long)

object PinnedAppsRepository {
    private val entryCache = HashMap<String, List<PinnedEntry>>()

    @Synchronized
    fun invalidate(type: String? = null) {
        if (type == null) entryCache.clear() else entryCache.remove(type)
    }

    @Synchronized
    internal fun readEntries(filesDir: File, type: String): List<PinnedEntry> {
        val key = "${filesDir.absolutePath}/$type"
        entryCache[key]?.let { return it }

        val file = File(filesDir, type)
        if (!file.exists()) {
            entryCache[key] = emptyList()
            return emptyList()
        }

        val entries = ArrayList<PinnedEntry>()
        val seen = HashSet<PinnedEntry>()
        for (line in file.readLines()) {
            if (line.isBlank()) continue
            val parts = line.trim().split(" ")
            if (parts.size < 2) continue
            val serial = parts[1].toLongOrNull() ?: continue
            val entry = PinnedEntry(parts[0], serial)
            if (seen.add(entry)) {
                entries.add(entry)
            }
        }
        entryCache[key] = entries
        return entries
    }

    @Synchronized
    private fun writeEntries(filesDir: File, type: String, entries: List<PinnedEntry>) {
        val key = "${filesDir.absolutePath}/$type"
        val file = File(filesDir, type)
        val content = if (entries.isEmpty()) {
            ""
        } else {
            entries.joinToString("\n") { "${it.packageName} ${it.userSerial}" } + "\n"
        }
        file.writeText(content)
        entryCache[key] = entries.toList()
    }

    @Synchronized
    internal fun replaceEntries(filesDir: File, type: String, entries: List<PinnedEntry>) {
        writeEntries(filesDir, type, entries.distinct())
    }

    @Synchronized
    internal fun pinEntry(filesDir: File, packageName: String, userSerial: Long, type: String): Boolean {
        val current = readEntries(filesDir, type)
        val candidate = PinnedEntry(packageName, userSerial)
        if (current.contains(candidate)) return false
        writeEntries(filesDir, type, current + candidate)
        return true
    }

    @Synchronized
    internal fun unpinEntry(filesDir: File, packageName: String, type: String) {
        val current = readEntries(filesDir, type)
        val updated = current.filter { it.packageName != packageName }
        if (updated.size != current.size || File(filesDir, type).exists()) {
            writeEntries(filesDir, type, updated)
        }
    }

    @Synchronized
    internal fun moveEntry(filesDir: File, packageName: String, type: String, direction: Int): Boolean {
        val current = readEntries(filesDir, type).toMutableList()
        val index = current.indexOfFirst { it.packageName == packageName }
        if (index == -1) return false

        val targetIndex = when (direction) {
            0 -> if (index > 0) index - 1 else return false
            1 -> if (index < current.size - 1) index + 1 else return false
            else -> return false
        }
        val moved = current.removeAt(index)
        current.add(targetIndex, moved)
        writeEntries(filesDir, type, current)
        return true
    }

    @Synchronized
    internal fun isPinnedEntry(filesDir: File, packageName: String, type: String): Boolean {
        return readEntries(filesDir, type).any { it.packageName == packageName }
    }

    fun getPinnedApps(context: Context, type: String): ArrayList<App> {
        val apps = ArrayList<App>()
        val appsInfo = mutableListOf<LauncherActivityInfo>()
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
        val entries = readEntries(context.filesDir, type)
        val missingPackages = mutableListOf<String>()

        for (entry in entries) {
            val userHandle = userManager.getUserForSerialNumber(entry.userSerial)
            if (userHandle == null) {
                missingPackages.add(entry.packageName)
                continue
            }
            val list = launcherApps.getActivityList(entry.packageName, userHandle)
            if (list.isNullOrEmpty()) {
                missingPackages.add(entry.packageName)
            } else {
                appsInfo.addAll(list)
            }
        }

        for (pkg in missingPackages) {
            unpinEntry(context.filesDir, pkg, type)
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
        val serial = userManager.getSerialNumberForUser(app.userHandle)
        if (pinEntry(context.filesDir, app.packageName, serial, type)) {
            BackupManager.scheduleAutoSync(context)
        }
    }

    fun unpinApp(context: Context, packageName: String, type: String) {
        unpinEntry(context.filesDir, packageName, type)
        BackupManager.scheduleAutoSync(context)
    }

    fun moveApp(context: Context, app: App, type: String, direction: Int) {
        if (moveEntry(context.filesDir, app.packageName, type, direction)) {
            BackupManager.scheduleAutoSync(context)
        }
    }

    fun isPinned(context: Context, app: App, type: String): Boolean {
        return isPinnedEntry(context.filesDir, app.packageName, type)
    }
}
