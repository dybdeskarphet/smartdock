package cu.axel.smartdock.utils

import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppMetadataCacheTest {

    @Before
    fun setUp() {
        AppMetadataCache.invalidateAll()
    }

    @Test
    fun activityAndApplicationLookups_cacheResultsAndInvalidatePerPackage() {
        val pm = mockk<PackageManager>()
        val compA = ComponentName("com.example.a", "com.example.a.Main")
        val compB = ComponentName("com.example.b", "com.example.b.Main")
        val actInfoA = mockk<ActivityInfo>()
        val actInfoB = mockk<ActivityInfo>()
        val appInfoA = mockk<ApplicationInfo>()
        val iconA = ColorDrawable(Color.RED)
        val iconB = ColorDrawable(Color.BLUE)

        every { pm.getActivityInfo(compA, 0) } returns actInfoA
        every { pm.getActivityInfo(compB, 0) } returns actInfoB
        every { actInfoA.loadLabel(pm) } returns "App A"
        every { actInfoB.loadLabel(pm) } returns "App B"
        every { pm.getActivityIcon(compA) } returns iconA
        every { pm.getActivityIcon(compB) } returns iconB
        every { pm.getApplicationInfo("com.example.a", 0) } returns appInfoA
        every { pm.getApplicationLabel(appInfoA) } returns "App A"
        every { pm.getApplicationIcon("com.example.a") } returns iconA

        // Repeated calls hit cache and return isolated mutated drawable instances
        assertEquals("App A", AppMetadataCache.getActivityLabel(pm, compA))
        assertEquals("App A", AppMetadataCache.getActivityLabel(pm, compA))
        val actIcon1 = AppMetadataCache.getActivityIcon(pm, compA) as ColorDrawable
        val actIcon2 = AppMetadataCache.getActivityIcon(pm, compA) as ColorDrawable
        assertEquals(Color.RED, actIcon1.color)
        assertEquals(Color.RED, actIcon2.color)
        assertNotSame(actIcon1, actIcon2)
        actIcon1.alpha = 64
        assertEquals(255, actIcon2.alpha)

        assertEquals("App B", AppMetadataCache.getActivityLabel(pm, compB))
        assertEquals("App A", AppMetadataCache.getApplicationLabel(pm, "com.example.a"))
        assertEquals("App A", AppMetadataCache.getApplicationLabel(pm, "com.example.a"))
        val appIcon1 = AppMetadataCache.getApplicationIcon(pm, "com.example.a") as ColorDrawable
        val appIcon2 = AppMetadataCache.getApplicationIcon(pm, "com.example.a") as ColorDrawable
        assertEquals(Color.RED, appIcon1.color)
        assertEquals(Color.RED, appIcon2.color)
        assertNotSame(appIcon1, appIcon2)

        verify(exactly = 1) { pm.getActivityInfo(compA, 0) }
        verify(exactly = 1) { pm.getActivityIcon(compA) }
        verify(exactly = 1) { pm.getApplicationInfo("com.example.a", 0) }
        verify(exactly = 1) { pm.getApplicationIcon("com.example.a") }

        // Invalidate only package A -> B remains cached, A reloads once
        AppMetadataCache.invalidatePackage("com.example.a")
        AppMetadataCache.getActivityLabel(pm, compA)
        AppMetadataCache.getActivityLabel(pm, compB)
        AppMetadataCache.getApplicationLabel(pm, "com.example.a")

        verify(exactly = 2) { pm.getActivityInfo(compA, 0) }
        verify(exactly = 1) { pm.getActivityInfo(compB, 0) }
        verify(exactly = 2) { pm.getApplicationInfo("com.example.a", 0) }
    }
}
