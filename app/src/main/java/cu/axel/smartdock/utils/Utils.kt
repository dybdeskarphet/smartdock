package cu.axel.smartdock.utils

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.net.Uri
import android.view.Display
import android.view.WindowManager
import android.widget.Toast
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.preference.PreferenceManager
import cu.axel.smartdock.R
import java.io.BufferedReader
import java.io.File
import java.io.FileWriter
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date

object Utils {
    var shouldPlayChargeComplete = false
    var startupTime: Long = 0

    fun toggleBuiltinNavigation(editor: SharedPreferences.Editor, value: Boolean) {
        editor.putBoolean("enable_nav_back", value)
        editor.putBoolean("enable_nav_home", value)
        editor.putBoolean("enable_nav_recents", value)
        editor.commit()
    }

    fun dpToPx(context: Context, dp: Int): Int {
        return (dp * context.resources.displayMetrics.density + 0.5f).toInt()
    }

    fun getCircularBitmap(bitmap: Bitmap?): Bitmap? {
        if (bitmap == null) return null

        //Copy the bitmap to avoid software rendering issues
        val bitmapCopy = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return null
        val width = bitmapCopy.width
        val height = bitmapCopy.height
        if (bitmap != bitmapCopy) {
            bitmap.recycle()
        }
        val result = createBitmap(width, height)
        val canvas = Canvas(result)
        val color = -0xbdbdbe
        val paint = Paint()
        val rect = Rect(0, 0, width, height)
        paint.isAntiAlias = true
        canvas.drawARGB(0, 0, 0, 0)
        paint.color = color
        canvas.drawCircle(
            width / 2f,
            height / 2f,
            minOf(width, height) / 2f,
            paint
        )
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(bitmapCopy, rect, rect, paint)
        bitmapCopy.recycle()
        return result
    }

    fun getBitmapFromUri(context: Context, uri: Uri): Bitmap? {
        var bitmap: Bitmap? = null
        val contentResolver = context.contentResolver
        try {
            val source = ImageDecoder.createSource(contentResolver, uri)
            bitmap = ImageDecoder.decodeBitmap(source)
        } catch (_: Exception) {
        }
        return bitmap
    }

    fun getBatteryDrawable(level: Int, plugged: Boolean): Int {
        if (plugged) {
            when (level) {
                0 -> return R.drawable.battery_charging_empty
                in 1..29 -> return R.drawable.battery_charging_20
                in 30..49 -> return R.drawable.battery_charging_30
                in 50..59 -> return R.drawable.battery_charging_50
                in 60..79 -> return R.drawable.battery_charging_60
                in 80..89 -> return R.drawable.battery_charging_80
                in 90..99 -> return R.drawable.battery_charging_90
                100 -> return R.drawable.battery_charging_full
            }
        } else {
            when (level) {
                0 -> return R.drawable.battery_empty
                in 1..29 -> return R.drawable.battery_20
                in 30..49 -> return R.drawable.battery_30
                in 50..59 -> return R.drawable.battery_50
                in 60..79 -> return R.drawable.battery_60
                in 80..89 -> return R.drawable.battery_80
                in 90..99 -> return R.drawable.battery_90
                100 -> return R.drawable.battery_full
            }
        }
        return R.drawable.battery_empty
    }

    fun saveLog(context: Context, name: String, log: String) {
        try {
            val fw = FileWriter(
                File(context.getExternalFilesDir(null), name + "_" + currentDateString + ".log")
            )
            fw.write(log)
            fw.close()
        } catch (_: IOException) {
        }
    }

    fun makeWindowParams(
        width: Int, height: Int, context: Context,
        secondary: Boolean = false,
        accessibilityWindow: Boolean = false
    ): WindowManager.LayoutParams {
        val displayId =
            if (secondary) DeviceUtils.getSecondaryDisplay(context).displayId else Display.DEFAULT_DISPLAY
        val displayWidth = DeviceUtils.getDisplayBounds(context, displayId).width()
        val displayHeight = DeviceUtils.getDisplayBounds(context, displayId).height()
        val layoutParams = WindowManager.LayoutParams()
        layoutParams.format = PixelFormat.TRANSLUCENT
        layoutParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        layoutParams.type =
            if (accessibilityWindow) WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY else WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        layoutParams.width = displayWidth.coerceAtMost(width)
        layoutParams.height = displayHeight.coerceAtMost(height)
        return layoutParams
    }

    private val BINARY_EXPR_REGEX =
        Regex("^\\s*([0-9]+(?:\\.[0-9]+)?)\\s*([-+/*])\\s*([0-9]+(?:\\.[0-9]+)?)\\s*$")

    fun solve(expression: String): Double {
        val match = BINARY_EXPR_REGEX.matchEntire(expression) ?: return 0.0
        val left = match.groupValues[1].toDoubleOrNull() ?: return 0.0
        val op = match.groupValues[2]
        val right = match.groupValues[3].toDoubleOrNull() ?: return 0.0
        return when (op) {
            "+" -> left + right
            "-" -> left - right
            "*" -> left * right
            "/" -> if (right == 0.0) 0.0 else left / right
            else -> 0.0
        }
    }

    fun backupPreferences(context: Context, backupUri: Uri) {
        val allPrefs = PreferenceManager.getDefaultSharedPreferences(context).all
        val stringBuilder = StringBuilder()
        for ((key, value) in allPrefs) {
            if (value == null || value is Set<*> || value.toString().contains("://")) continue
            val type = when (value) {
                is Boolean -> "boolean"
                is Int -> "integer"
                else -> "string"
            }
            stringBuilder.append(type).append(" ").append(key).append(" ")
                .append(value.toString().replace("\n", " ")).append("\n")
        }
        val content = stringBuilder.toString().trim { it <= ' ' }
        try {
            context.contentResolver.openOutputStream(backupUri)?.use { outputStream ->
                outputStream.write(content.toByteArray())
                outputStream.flush()
                Toast.makeText(context, R.string.preferences_saved, Toast.LENGTH_SHORT).show()
            }
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }

    fun restorePreferences(context: Context, restoreUri: Uri) {
        try {
            context.contentResolver.openInputStream(restoreUri)?.use { inputStream ->
                BufferedReader(InputStreamReader(inputStream)).use { bufferedReader ->
                    val sharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)
                    sharedPreferences.edit {
                        bufferedReader.forEachLine { line ->
                            if (line.isBlank()) return@forEachLine
                            val contents = line.split(" ", limit = 3)
                            if (contents.size == 3) {
                                val type = contents[0]
                                val key = contents[1]
                                val value = contents[2]
                                when (type) {
                                    "boolean" -> putBoolean(key, value.toBoolean())
                                    "integer" -> value.toIntOrNull()?.let { putInt(key, it) }
                                    else -> putString(key, value)
                                }
                            }
                        }
                    }
                }
            }
            Toast.makeText(context, R.string.preferences_restored, Toast.LENGTH_SHORT).show()
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }

    val currentDateString: String
        get() = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(Date())

    fun openUrl(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, url.toUri())
        val chooserIntent = Intent.createChooser(intent, "Open with...")
        if (chooserIntent.resolveActivity(context.packageManager) != null)
            context.startActivity(chooserIntent)
    }
}
