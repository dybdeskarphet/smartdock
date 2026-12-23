package cu.axel.smartdock.utils

import android.content.Context
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import cu.axel.smartdock.models.App
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

data class PinnedShortcutEntry(
    val packageName: String,
    val shortcutId: String,
    val label: String,
    val userSerial: Long = 0L
)

object PinnedShortcutsRepository {
    private const val SHORTCUTS_FILE = "desktop_shortcuts.json"
    private const val ICONS_DIR = "shortcut_icons"
    private var entryCache: List<PinnedShortcutEntry>? = null
    private var cachedDirPath: String? = null

    @Synchronized
    fun invalidate() {
        entryCache = null
        cachedDirPath = null
    }

    @Synchronized
    fun readEntries(filesDir: File): List<PinnedShortcutEntry> {
        if (entryCache != null && cachedDirPath == filesDir.absolutePath) {
            return entryCache!!
        }
        val file = File(filesDir, SHORTCUTS_FILE)
        if (!file.exists()) {
            entryCache = emptyList()
            cachedDirPath = filesDir.absolutePath
            return emptyList()
        }
        val parsed = runCatching { parseJson(file.readText()) }.getOrDefault(emptyList())
        entryCache = parsed
        cachedDirPath = filesDir.absolutePath
        return parsed
    }

    @Synchronized
    fun writeEntries(filesDir: File, entries: List<PinnedShortcutEntry>) {
        val deduped = entries.distinctBy { Triple(it.packageName, it.shortcutId, it.userSerial) }
        val file = File(filesDir, SHORTCUTS_FILE)
        file.writeText(toJson(deduped).toString())
        entryCache = deduped
        cachedDirPath = filesDir.absolutePath
    }

    @Synchronized
    internal fun addEntry(filesDir: File, entry: PinnedShortcutEntry): Boolean {
        val current = readEntries(filesDir)
        val existingIdx = current.indexOfFirst {
            it.packageName == entry.packageName &&
                it.shortcutId == entry.shortcutId &&
                it.userSerial == entry.userSerial
        }
        val updated = if (existingIdx >= 0) {
            current.toMutableList().apply { set(existingIdx, entry) }
        } else {
            current + entry
        }
        writeEntries(filesDir, updated)
        return existingIdx < 0
    }

    @Synchronized
    internal fun removeEntry(
        filesDir: File,
        packageName: String,
        shortcutId: String,
        userSerial: Long? = null
    ): Boolean {
        val current = readEntries(filesDir)
        val updated = current.filterNot {
            it.packageName == packageName &&
                it.shortcutId == shortcutId &&
                (userSerial == null || it.userSerial == userSerial)
        }
        if (updated.size == current.size) return false
        writeEntries(filesDir, updated)
        iconFile(filesDir, packageName, shortcutId).delete()
        return true
    }

    fun addShortcut(
        context: Context,
        shortcutInfo: ShortcutInfo,
        iconDrawable: Drawable? = null
    ): Boolean {
        val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
        val serial = userManager.getSerialNumberForUser(shortcutInfo.userHandle)
        val label = shortcutInfo.shortLabel?.toString()?.takeIf { it.isNotBlank() }
            ?: shortcutInfo.longLabel?.toString()?.takeIf { it.isNotBlank() }
            ?: shortcutInfo.id
        val entry = PinnedShortcutEntry(
            packageName = shortcutInfo.`package`,
            shortcutId = shortcutInfo.id,
            label = label,
            userSerial = serial
        )
        val added = addEntry(context.filesDir, entry)
        val drawable = iconDrawable ?: DeepShortcutManager.getShortcutIcon(shortcutInfo, context)
        if (drawable != null) {
            saveIconCache(context.filesDir, entry.packageName, entry.shortcutId, drawable)
        }
        BackupManager.scheduleAutoSync(context)
        return added
    }

    fun removeShortcut(
        context: Context,
        packageName: String,
        shortcutId: String,
        userHandle: UserHandle = Process.myUserHandle()
    ): Boolean {
        val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
        val serial = userManager.getSerialNumberForUser(userHandle)
        val removed = removeEntry(context.filesDir, packageName, shortcutId, serial)
        val remainingIds = readEntries(context.filesDir)
            .filter { it.packageName == packageName && it.userSerial == serial }
            .map { it.shortcutId }
        DeepShortcutManager.updatePinnedShortcutsForPackage(
            context,
            packageName,
            remainingIds,
            userHandle
        )
        if (removed) {
            BackupManager.scheduleAutoSync(context)
        }
        return removed
    }

    fun getDesktopShortcuts(context: Context): List<App> {
        val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
        val savedEntries = readEntries(context.filesDir)
        val liveShortcuts = DeepShortcutManager.getPinnedShortcuts(context)
        val liveByKey = HashMap<Triple<String, String, Long>, ShortcutInfo>(liveShortcuts.size)
        for (info in liveShortcuts) {
            val serial = userManager.getSerialNumberForUser(info.userHandle)
            liveByKey[Triple(info.`package`, info.id, serial)] = info
        }

        val combinedEntries = ArrayList<PinnedShortcutEntry>(savedEntries.size + liveShortcuts.size)
        val seenKeys = HashSet<Triple<String, String, Long>>()
        for (entry in savedEntries) {
            val key = Triple(entry.packageName, entry.shortcutId, entry.userSerial)
            if (seenKeys.add(key)) {
                combinedEntries.add(entry)
            }
        }
        for ((key, info) in liveByKey) {
            if (seenKeys.add(key)) {
                val label = info.shortLabel?.toString()?.takeIf { it.isNotBlank() }
                    ?: info.longLabel?.toString()?.takeIf { it.isNotBlank() }
                    ?: info.id
                combinedEntries.add(
                    PinnedShortcutEntry(info.`package`, info.id, label, key.third)
                )
            }
        }

        val apps = ArrayList<App>(combinedEntries.size)
        for (entry in combinedEntries) {
            val key = Triple(entry.packageName, entry.shortcutId, entry.userSerial)
            val liveInfo = liveByKey[key]
            val userHandle = liveInfo?.userHandle
                ?: userManager.getUserForSerialNumber(entry.userSerial)
                ?: Process.myUserHandle()
            val label = liveInfo?.shortLabel?.toString()?.takeIf { it.isNotBlank() }
                ?: liveInfo?.longLabel?.toString()?.takeIf { it.isNotBlank() }
                ?: entry.label
            val icon = liveInfo?.let { DeepShortcutManager.getShortcutIcon(it, context) }
                ?: loadIconCache(context, entry.packageName, entry.shortcutId)
                ?: AppUtils.getAppIcon(context, entry.packageName)
            apps.add(
                App(
                    name = label,
                    packageName = entry.packageName,
                    icon = icon,
                    componentName = null,
                    userHandle = userHandle,
                    shortcutId = entry.shortcutId
                )
            )
        }
        return apps
    }

    internal fun toJson(entries: List<PinnedShortcutEntry>): JSONArray {
        val array = JSONArray()
        for (entry in entries) {
            array.put(
                JSONObject().apply {
                    put("packageName", entry.packageName)
                    put("shortcutId", entry.shortcutId)
                    put("label", entry.label)
                    put("userSerial", entry.userSerial)
                }
            )
        }
        return array
    }

    internal fun parseJson(raw: String): List<PinnedShortcutEntry> {
        if (raw.isBlank()) return emptyList()
        val array = JSONArray(raw)
        val result = ArrayList<PinnedShortcutEntry>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val pkg = obj.optString("packageName", "")
            val id = obj.optString("shortcutId", "")
            if (pkg.isEmpty() || id.isEmpty()) continue
            val label = obj.optString("label", id)
            val serial = obj.optLong("userSerial", 0L)
            result.add(PinnedShortcutEntry(pkg, id, label, serial))
        }
        return result
    }

    private fun iconFile(filesDir: File, packageName: String, shortcutId: String): File {
        val dir = File(filesDir, ICONS_DIR)
        if (!dir.exists()) dir.mkdirs()
        val safeName = "${packageName}_${shortcutId}".hashCode().toUInt().toString(16)
        return File(dir, "$safeName.png")
    }

    private fun saveIconCache(
        filesDir: File,
        packageName: String,
        shortcutId: String,
        drawable: Drawable
    ) {
        runCatching {
            val bitmap = if (drawable is BitmapDrawable && drawable.bitmap != null) {
                drawable.bitmap
            } else {
                val width = drawable.intrinsicWidth.coerceIn(48, 192)
                val height = drawable.intrinsicHeight.coerceIn(48, 192)
                createBitmap(width, height).also { bmp ->
                    val canvas = Canvas(bmp)
                    drawable.setBounds(0, 0, canvas.width, canvas.height)
                    drawable.draw(canvas)
                }
            }
            FileOutputStream(iconFile(filesDir, packageName, shortcutId)).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 90, out)
            }
        }
    }

    private fun loadIconCache(context: Context, packageName: String, shortcutId: String): Drawable? {
        val file = iconFile(context.filesDir, packageName, shortcutId)
        if (!file.exists()) return null
        return runCatching {
            BitmapFactory.decodeFile(file.absolutePath)?.toDrawable(context.resources)
        }.getOrNull()
    }
}
