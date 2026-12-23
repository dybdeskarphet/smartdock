package cu.axel.smartdock.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.preference.PreferenceManager
import cu.axel.smartdock.activities.LAUNCHER_ACTION
import cu.axel.smartdock.db.DBHelper
import cu.axel.smartdock.services.ACTION_RESTART_UI
import cu.axel.smartdock.services.ACTION_SHORTCUTS_UPDATED
import cu.axel.smartdock.services.DESKTOP_APP_PINNED
import cu.axel.smartdock.services.DOCK_SERVICE_ACTION
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.util.concurrent.Executors

object BackupManager {
    const val PREF_SYNC_URI = "backup_sync_uri"
    const val PREF_SYNC_ENABLED = "backup_sync_enabled"
    private const val BACKUP_VERSION = 2
    private const val AUTO_SYNC_DEBOUNCE_MS = 1500L

    private val INTERNAL_EXCLUDED_KEYS = setOf(
        PREF_SYNC_URI,
        PREF_SYNC_ENABLED,
        "launch_count"
    )

    private val PINNED_LIST_KEYS = listOf(
        AppUtils.PINNED_LIST,
        AppUtils.DOCK_PINNED_LIST,
        AppUtils.DESKTOP_LIST
    )

    @Volatile
    internal var isRestoring = false

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val ioExecutor by lazy { Executors.newSingleThreadExecutor() }
    private var pendingSyncRunnable: Runnable? = null

    fun serializeBackup(context: Context): String {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val prefsJson = JSONObject()
        for ((key, value) in prefs.all) {
            if (value == null || key in INTERNAL_EXCLUDED_KEYS) continue
            if (value is String && value.startsWith("content://")) continue
            val entry = JSONObject()
            when (value) {
                is Boolean -> {
                    entry.put("type", "boolean")
                    entry.put("value", value)
                }
                is Int -> {
                    entry.put("type", "int")
                    entry.put("value", value)
                }
                is Long -> {
                    entry.put("type", "long")
                    entry.put("value", value)
                }
                is Float -> {
                    entry.put("type", "float")
                    entry.put("value", value.toDouble())
                }
                is Set<*> -> {
                    entry.put("type", "string_set")
                    val arr = JSONArray()
                    value.filterIsInstance<String>().forEach { arr.put(it) }
                    entry.put("value", arr)
                }
                else -> {
                    entry.put("type", "string")
                    entry.put("value", value.toString())
                }
            }
            prefsJson.put(key, entry)
        }

        val pinnedListsJson = JSONObject()
        for (listName in PINNED_LIST_KEYS) {
            val entries = PinnedAppsRepository.readEntries(context.filesDir, listName)
            val arr = JSONArray()
            for (item in entries) {
                arr.put(
                    JSONObject().apply {
                        put("packageName", item.packageName)
                        put("userSerial", item.userSerial)
                    }
                )
            }
            pinnedListsJson.put(listName, arr)
        }

        val launchModesJson = JSONObject()
        val db = DBHelper(context)
        try {
            for ((pkg, mode) in db.getAllLaunchModes()) {
                launchModesJson.put(pkg, mode)
            }
        } finally {
            db.close()
        }

        val shortcutsJson = PinnedShortcutsRepository.toJson(
            PinnedShortcutsRepository.readEntries(context.filesDir)
        )

        return JSONObject().apply {
            put("version", BACKUP_VERSION)
            put("preferences", prefsJson)
            put("pinned_lists", pinnedListsJson)
            put("launch_modes", launchModesJson)
            put("desktop_shortcuts", shortcutsJson)
        }.toString(2)
    }

    fun deserializeAndRestore(context: Context, rawContent: String): Boolean {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) return false

        isRestoring = true
        return try {
            val ok = if (trimmed.startsWith("{")) {
                restoreJsonV2(context, trimmed)
            } else {
                restoreLegacyLines(context, trimmed)
            }
            if (ok) {
                notifyRestored(context)
            }
            ok
        } catch (_: Exception) {
            false
        } finally {
            isRestoring = false
        }
    }

    private fun restoreJsonV2(context: Context, jsonText: String): Boolean {
        val root = JSONObject(jsonText)
        val hasKnownSection = root.has("preferences") ||
            root.has("pinned_lists") ||
            root.has("launch_modes") ||
            root.has("desktop_shortcuts")
        if (!hasKnownSection) return false

        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val savedSyncUri = prefs.getString(PREF_SYNC_URI, null)
        val savedSyncEnabled = prefs.getBoolean(PREF_SYNC_ENABLED, false)
        val savedLaunchCount = prefs.getInt("launch_count", 0)

        val prefsObj = root.optJSONObject("preferences")
        if (prefsObj != null) {
            prefs.edit(commit = true) {
                clear()
                val keys = prefsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key in INTERNAL_EXCLUDED_KEYS) continue
                    val entry = prefsObj.optJSONObject(key) ?: continue
                    when (entry.optString("type")) {
                        "boolean" -> putBoolean(key, entry.optBoolean("value"))
                        "int", "integer" -> putInt(key, entry.optInt("value"))
                        "long" -> putLong(key, entry.optLong("value"))
                        "float" -> putFloat(key, entry.optDouble("value").toFloat())
                        "string_set" -> {
                            val arr = entry.optJSONArray("value")
                            val set = LinkedHashSet<String>()
                            if (arr != null) {
                                for (i in 0 until arr.length()) {
                                    set.add(arr.optString(i))
                                }
                            }
                            putStringSet(key, set)
                        }
                        else -> putString(key, entry.optString("value"))
                    }
                }
                if (savedSyncUri != null) putString(PREF_SYNC_URI, savedSyncUri)
                putBoolean(PREF_SYNC_ENABLED, savedSyncEnabled)
                putInt("launch_count", savedLaunchCount)
            }
        }

        val pinnedListsObj = root.optJSONObject("pinned_lists")
        if (pinnedListsObj != null) {
            for (listName in PINNED_LIST_KEYS) {
                val arr = pinnedListsObj.optJSONArray(listName) ?: continue
                val restored = ArrayList<PinnedEntry>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val pkg = obj.optString("packageName", "")
                    if (pkg.isEmpty()) continue
                    restored.add(PinnedEntry(pkg, obj.optLong("userSerial", 0L)))
                }
                PinnedAppsRepository.replaceEntries(context.filesDir, listName, restored)
            }
            PinnedAppsRepository.invalidate()
        }

        val launchModesObj = root.optJSONObject("launch_modes")
        if (launchModesObj != null) {
            val map = LinkedHashMap<String, String>()
            val keys = launchModesObj.keys()
            while (keys.hasNext()) {
                val pkg = keys.next()
                val mode = launchModesObj.optString(pkg, "")
                if (mode.isNotEmpty()) map[pkg] = mode
            }
            val db = DBHelper(context)
            try {
                db.replaceAllLaunchModes(map)
            } finally {
                db.close()
            }
        }

        val shortcutsArr = root.optJSONArray("desktop_shortcuts")
        if (shortcutsArr != null) {
            val entries = PinnedShortcutsRepository.parseJson(shortcutsArr.toString())
            PinnedShortcutsRepository.writeEntries(context.filesDir, entries)
        }

        return true
    }

    private fun restoreLegacyLines(context: Context, text: String): Boolean {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        var parsedCount = 0
        prefs.edit(commit = true) {
            text.lineSequence().forEach { line ->
                if (line.isBlank()) return@forEach
                val contents = line.split(" ", limit = 3)
                if (contents.size == 3) {
                    val type = contents[0]
                    val key = contents[1]
                    val value = contents[2]
                    if (key in INTERNAL_EXCLUDED_KEYS) return@forEach
                    when (type) {
                        "boolean" -> {
                            putBoolean(key, value.toBoolean())
                            parsedCount++
                        }
                        "integer" -> value.toIntOrNull()?.let {
                            putInt(key, it)
                            parsedCount++
                        }
                        "string" -> {
                            putString(key, value)
                            parsedCount++
                        }
                    }
                }
            }
        }
        return parsedCount > 0
    }

    private fun notifyRestored(context: Context) {
        val pkg = context.packageName
        context.sendBroadcast(
            Intent(LAUNCHER_ACTION)
                .setPackage(pkg)
                .putExtra("action", ACTION_SHORTCUTS_UPDATED)
        )
        context.sendBroadcast(
            Intent(LAUNCHER_ACTION)
                .setPackage(pkg)
                .putExtra("action", ACTION_RESTART_UI)
        )
        context.sendBroadcast(
            Intent(DOCK_SERVICE_ACTION)
                .setPackage(pkg)
                .putExtra("action", DESKTOP_APP_PINNED)
        )
    }

    fun writeBackupToUri(context: Context, uri: Uri): Boolean {
        val bytes = serializeBackup(context).toByteArray(Charsets.UTF_8)
        return try {
            val wtStream = runCatching {
                context.contentResolver.openOutputStream(uri, "wt")
            }.getOrNull()
            if (wtStream != null) {
                wtStream.use { out ->
                    out.write(bytes)
                    out.flush()
                }
                return true
            }
            val pfd = context.contentResolver.openFileDescriptor(uri, "rw") ?: return false
            pfd.use { descriptor ->
                FileOutputStream(descriptor.fileDescriptor).use { out ->
                    out.channel.truncate(0L)
                    out.write(bytes)
                    out.flush()
                }
            }
            true
        } catch (e: Exception) {
            Log.w("BackupManager", "Failed to write backup to $uri", e)
            false
        }
    }

    fun readAndRestoreFromUri(context: Context, uri: Uri): Boolean {
        return try {
            val content = context.contentResolver.openInputStream(uri)?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            } ?: return false
            deserializeAndRestore(context, content)
        } catch (e: Exception) {
            Log.w("BackupManager", "Failed to read backup from $uri", e)
            false
        }
    }

    fun linkSyncFile(context: Context, uri: Uri, enableAutoSync: Boolean = true) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit(commit = true) {
            putString(PREF_SYNC_URI, uri.toString())
            if (enableAutoSync) {
                putBoolean(PREF_SYNC_ENABLED, true)
            }
        }
    }

    fun getSyncUri(context: Context): Uri? {
        val raw = PreferenceManager.getDefaultSharedPreferences(context)
            .getString(PREF_SYNC_URI, null)
        return raw?.takeIf { it.isNotEmpty() }?.toUri()
    }

    fun isAutoSyncActive(context: Context): Boolean {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        return prefs.getBoolean(PREF_SYNC_ENABLED, false) &&
            !prefs.getString(PREF_SYNC_URI, null).isNullOrEmpty()
    }

    fun getSyncDisplayName(context: Context): String? {
        val uri = getSyncUri(context) ?: return null
        val queried = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment
    }

    fun syncNow(context: Context): Boolean {
        if (isRestoring || !isAutoSyncActive(context)) return false
        val uri = getSyncUri(context) ?: return false
        return writeBackupToUri(context.applicationContext ?: context, uri)
    }

    fun scheduleAutoSync(context: Context, changedKey: String? = null) {
        if (isRestoring) return
        if (changedKey != null && changedKey in INTERNAL_EXCLUDED_KEYS) return
        val appContext = context.applicationContext ?: context
        if (!isAutoSyncActive(appContext)) return

        synchronized(this) {
            pendingSyncRunnable?.let { mainHandler.removeCallbacks(it) }
            val task = Runnable {
                ioExecutor.execute {
                    syncNow(appContext)
                }
            }
            pendingSyncRunnable = task
            mainHandler.postDelayed(task, AUTO_SYNC_DEBOUNCE_MS)
        }
    }
}
