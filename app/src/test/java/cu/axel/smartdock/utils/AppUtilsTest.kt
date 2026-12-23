package cu.axel.smartdock.utils

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import androidx.test.core.app.ApplicationProvider
import cu.axel.smartdock.wrappers.ActivityManagerWrapper
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppUtilsTest {

    @Before
    fun setUp() {
        AppMetadataCache.invalidateAll()
    }

    @Test
    fun computeLaunchBounds_coversAllWindowModesWithoutOverlapOrEmptyRects() {
        val w = 2304
        val h = 1440
        val statusBar = 48
        val navBar = 64
        val dock = 112

        // Fullscreen uses entire display
        assertEquals(
            Rect(0, 0, w, h),
            AppUtils.computeLaunchBounds("fullscreen", w, h, statusBar, navBar, dock, true, 1.0f)
        )

        // Maximized sits cleanly between statusBar and dock
        assertEquals(
            Rect(0, 48, w, 1440 - 112),
            AppUtils.computeLaunchBounds("maximized", w, h, statusBar, navBar, dock, true, 1.0f)
        )

        // Left & right halves tile cleanly without overlapping each other or dock/status bar
        val left = AppUtils.computeLaunchBounds("tiled-left", w, h, statusBar, navBar, dock, true, 1.0f)
        val right = AppUtils.computeLaunchBounds("tiled-right", w, h, statusBar, navBar, dock, true, 1.0f)
        assertEquals(Rect(0, 48, w / 2, 1328), left)
        assertEquals(Rect(w / 2, 48, w, 1328), right)
        assertEquals(left.right, right.left)

        // Top & bottom halves tile cleanly between statusBar and dock
        val top = AppUtils.computeLaunchBounds("tiled-top", w, h, statusBar, navBar, dock, true, 1.0f)
        val bottom = AppUtils.computeLaunchBounds("tiled-bottom", w, h, statusBar, navBar, dock, true, 1.0f)
        assertEquals(48, top.top)
        assertEquals(top.bottom, bottom.top)
        assertEquals(1328, bottom.bottom)

        // Standard and portrait stay strictly within usable bounds even with invalid scaleFactor
        val standard = AppUtils.computeLaunchBounds("standard", w, h, statusBar, navBar, dock, true, 0f)
        assertTrue(standard.left in 1 until standard.right)
        assertTrue(standard.top >= 48 && standard.bottom <= 1328 && standard.top < standard.bottom)

        val portrait = AppUtils.computeLaunchBounds("portrait", w, h, statusBar, navBar, dock, true, 1.0f)
        assertTrue(portrait.left in 1 until portrait.right)
        assertTrue(portrait.top >= 48 && portrait.bottom <= 1328 && portrait.top < portrait.bottom)
    }

    @Test
    fun getRunningTasks_skipsNullActivitiesAndQueriesLauncherOnce() {
        val am = mockk<ActivityManager>(relaxed = true)
        val wrapper = mockk<ActivityManagerWrapper>()
        val pm = mockk<PackageManager>()

        val badTask = ActivityManager.RunningTaskInfo().apply {
            id = 1
            baseActivity = null
            topActivity = null
            isRunning = true
        }
        val goodComponent = ComponentName("com.example.editor", "com.example.editor.MainActivity")
        val goodTask = ActivityManager.RunningTaskInfo().apply {
            id = 42
            baseActivity = goodComponent
            topActivity = goodComponent
            isRunning = true
        }
        val stoppedTask = ActivityManager.RunningTaskInfo().apply {
            id = 99
            baseActivity = goodComponent
            topActivity = goodComponent
            isRunning = false
        }

        val activityInfo = mockk<ActivityInfo>()
        every { activityInfo.loadLabel(pm) } returns "Editor"
        every { pm.resolveActivity(any(), any<Int>()) } returns null
        every { pm.getActivityInfo(goodComponent, 0) } returns activityInfo
        every { pm.getActivityIcon(goodComponent) } returns ColorDrawable(0)
        every { wrapper.getRunningTasks(10) } returns listOf(badTask, goodTask, stoppedTask)

        val result = AppUtils.getRunningTasks(am, wrapper, pm, 10)

        assertEquals(1, result.size)
        assertEquals(42, result[0].id)
        assertEquals("com.example.editor", result[0].packageName)
        verify(exactly = 1) { pm.resolveActivity(any(), any<Int>()) }
    }

    @Test
    fun resizeTask_prefersLiveShizukuWrapperOverRoot() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val wrapper = mockk<ActivityManagerWrapper>(relaxed = true)
        every { wrapper.isAlive() } returns true

        AppUtils.resizeTask(context, "tiled-left", taskId = 7, dockHeight = 56, activityManagerWrapper = wrapper)

        verify(exactly = 1) { wrapper.resizeTask(7, any()) }
    }
}
