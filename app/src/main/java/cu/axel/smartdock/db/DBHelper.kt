package cu.axel.smartdock.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.provider.BaseColumns
import cu.axel.smartdock.db.DatabaseContract.LaunchModesTable
import cu.axel.smartdock.utils.BackupManager

class DBHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {
    private val appContext = context.applicationContext ?: context

    override fun onCreate(p1: SQLiteDatabase) {
        p1.execSQL(SQL_CREATE_MODES_ENTRIES)
    }

    override fun onUpgrade(p1: SQLiteDatabase, p2: Int, p3: Int) {}
    fun saveLaunchMode(app: String, mode: String) {
        try {
            val db = writableDatabase
            val values = ContentValues()
            values.put(LaunchModesTable.COLUMN_PACKAGE_NAME, app)
            values.put(LaunchModesTable.COLUMN_LAUNCH_MODE, mode)
            val selection = LaunchModesTable.COLUMN_PACKAGE_NAME + " = ?"
            val selectionArgs = arrayOf(app)
            db.query(
                LaunchModesTable.TABLE_NAME,
                null,
                selection,
                selectionArgs,
                null,
                null,
                null
            ).use { cursor ->
                if (cursor.count > 0) {
                    db.update(LaunchModesTable.TABLE_NAME, values, selection, selectionArgs)
                } else {
                    db.insert(LaunchModesTable.TABLE_NAME, null, values)
                }
            }
            BackupManager.scheduleAutoSync(appContext)
        } catch (_: Exception) {
        }
    }

    fun getAllLaunchModes(): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        try {
            val db = readableDatabase
            db.query(
                LaunchModesTable.TABLE_NAME,
                arrayOf(LaunchModesTable.COLUMN_PACKAGE_NAME, LaunchModesTable.COLUMN_LAUNCH_MODE),
                null,
                null,
                null,
                null,
                null
            ).use { cursor ->
                val pkgIdx = cursor.getColumnIndex(LaunchModesTable.COLUMN_PACKAGE_NAME)
                val modeIdx = cursor.getColumnIndex(LaunchModesTable.COLUMN_LAUNCH_MODE)
                while (cursor.moveToNext()) {
                    if (pkgIdx >= 0 && modeIdx >= 0) {
                        result[cursor.getString(pkgIdx)] = cursor.getString(modeIdx)
                    }
                }
            }
        } catch (_: Exception) {
        }
        return result
    }

    fun replaceAllLaunchModes(modes: Map<String, String>) {
        try {
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.delete(LaunchModesTable.TABLE_NAME, null, null)
                for ((pkg, mode) in modes) {
                    val values = ContentValues().apply {
                        put(LaunchModesTable.COLUMN_PACKAGE_NAME, pkg)
                        put(LaunchModesTable.COLUMN_LAUNCH_MODE, mode)
                    }
                    db.insert(LaunchModesTable.TABLE_NAME, null, values)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } catch (_: Exception) {
        }
    }

    fun getLaunchMode(app: String): String? {
        return try {
            val db = readableDatabase
            val selection = LaunchModesTable.COLUMN_PACKAGE_NAME + " = ?"
            val selectionArgs = arrayOf(app)
            db.query(
                LaunchModesTable.TABLE_NAME,
                null,
                selection,
                selectionArgs,
                null,
                null,
                null
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(LaunchModesTable.COLUMN_LAUNCH_MODE)
                    if (index >= 0) cursor.getString(index) else null
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val DATABASE_VERSION = 1
        private const val DATABASE_NAME = "smartdock.db"
        private const val SQL_CREATE_MODES_ENTRIES = ("CREATE TABLE " + LaunchModesTable.TABLE_NAME + " ("
                + BaseColumns._ID + " INTEGER PRIMARY KEY NOT NULL," + LaunchModesTable.COLUMN_PACKAGE_NAME
                + " TEXT NOT NULL," + LaunchModesTable.COLUMN_LAUNCH_MODE + " TEXT NOT NULL )")
    }
}
