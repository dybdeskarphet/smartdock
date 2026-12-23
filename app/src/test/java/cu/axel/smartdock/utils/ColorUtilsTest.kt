package cu.axel.smartdock.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ColorUtilsTest {

    @Before
    fun setUp() {
        ColorUtils.clearDominantColorCache()
    }

    @Test
    fun getDrawableDominantColor_extractsColorFromBitmapDrawableWithTransparentEdgeFallback() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bitmap = Bitmap.createBitmap(18, 18, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.TRANSPARENT)
        // Center pixel fallback when top/left sample points are transparent
        bitmap.setPixel(9, 9, Color.BLUE)

        val drawable = BitmapDrawable(context.resources, bitmap)
        assertEquals(Color.BLUE, ColorUtils.getDrawableDominantColor(drawable, "pkg:center"))
    }

    @Test
    fun getDrawableDominantColor_cachesByKeyAndClearsOnEviction() {
        var drawCalls = 0
        val countingDrawable = object : Drawable() {
            override fun draw(canvas: Canvas) {
                drawCalls++
                canvas.drawColor(Color.BLUE)
            }

            override fun setAlpha(alpha: Int) {}
            override fun setColorFilter(colorFilter: ColorFilter?) {}
            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = PixelFormat.OPAQUE
            override fun getIntrinsicWidth(): Int = 16
            override fun getIntrinsicHeight(): Int = 16
        }

        val first = ColorUtils.getDrawableDominantColor(countingDrawable, "pkg:test")
        val second = ColorUtils.getDrawableDominantColor(countingDrawable, "pkg:test")

        assertEquals(first, second)
        assertEquals(1, drawCalls)

        ColorUtils.clearDominantColorCache()
        ColorUtils.getDrawableDominantColor(countingDrawable, "pkg:test")
        assertEquals(2, drawCalls)
    }

    @Test
    fun getDrawableDominantColor_returnsTransparentForNullDrawable() {
        assertEquals(Color.TRANSPARENT, ColorUtils.getDrawableDominantColor(null))
    }
}
