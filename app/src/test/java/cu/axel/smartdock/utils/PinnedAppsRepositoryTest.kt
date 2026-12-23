package cu.axel.smartdock.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PinnedAppsRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Before
    fun setUp() {
        PinnedAppsRepository.invalidate()
    }

    @Test
    fun pinEntry_deduplicatesAndPreservesOrder() {
        val dir = tempFolder.root
        assertTrue(PinnedAppsRepository.pinEntry(dir, "com.a", 0L, AppUtils.DOCK_PINNED_LIST))
        assertFalse(PinnedAppsRepository.pinEntry(dir, "com.a", 0L, AppUtils.DOCK_PINNED_LIST))
        assertTrue(PinnedAppsRepository.pinEntry(dir, "com.b", 0L, AppUtils.DOCK_PINNED_LIST))
        assertTrue(PinnedAppsRepository.pinEntry(dir, "com.c", 10L, AppUtils.DOCK_PINNED_LIST))

        assertEquals(
            listOf(
                PinnedEntry("com.a", 0L),
                PinnedEntry("com.b", 0L),
                PinnedEntry("com.c", 10L)
            ),
            PinnedAppsRepository.readEntries(dir, AppUtils.DOCK_PINNED_LIST)
        )
        assertTrue(PinnedAppsRepository.isPinnedEntry(dir, "com.b", AppUtils.DOCK_PINNED_LIST))
    }

    @Test
    fun moveAndUnpinEntry_handleBoundsAndMissingFilesSafely() {
        val dir = tempFolder.root
        // Missing file operations must not throw
        PinnedAppsRepository.unpinEntry(dir, "com.missing", AppUtils.PINNED_LIST)
        assertFalse(PinnedAppsRepository.moveEntry(dir, "com.missing", AppUtils.PINNED_LIST, 0))

        PinnedAppsRepository.pinEntry(dir, "com.first", 0L, AppUtils.PINNED_LIST)
        PinnedAppsRepository.pinEntry(dir, "com.second", 0L, AppUtils.PINNED_LIST)

        // Cannot move first item further left
        assertFalse(PinnedAppsRepository.moveEntry(dir, "com.first", AppUtils.PINNED_LIST, 0))
        // Move second item left -> becomes first
        assertTrue(PinnedAppsRepository.moveEntry(dir, "com.second", AppUtils.PINNED_LIST, 0))
        assertEquals(
            listOf("com.second", "com.first"),
            PinnedAppsRepository.readEntries(dir, AppUtils.PINNED_LIST).map { it.packageName }
        )

        PinnedAppsRepository.unpinEntry(dir, "com.second", AppUtils.PINNED_LIST)
        assertEquals(
            listOf("com.first"),
            PinnedAppsRepository.readEntries(dir, AppUtils.PINNED_LIST).map { it.packageName }
        )
    }

    @Test
    fun readEntries_ignoresBlankMalformedAndDuplicateLinesOnDisk() {
        val dir = tempFolder.root
        File(dir, AppUtils.DESKTOP_LIST).writeText(
            "\ncom.a 0\nbadline\ncom.b notanumber\ncom.a 0\ncom.c 5\n"
        )
        assertEquals(
            listOf(PinnedEntry("com.a", 0L), PinnedEntry("com.c", 5L)),
            PinnedAppsRepository.readEntries(dir, AppUtils.DESKTOP_LIST)
        )
    }
}
