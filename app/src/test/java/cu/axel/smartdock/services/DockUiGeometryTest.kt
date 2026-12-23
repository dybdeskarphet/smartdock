package cu.axel.smartdock.services

import org.junit.Assert.assertEquals
import org.junit.Test

class DockUiGeometryTest {

    @Test
    fun computeDockTasksWidth_clampsToGapBetweenNavAndSystemTray() {
        // 4 apps * 52px = 208px fits cleanly inside 2304 - 240 - 300 - 16 = 1748px
        assertEquals(
            208,
            computeDockTasksWidth(
                appCount = 4,
                itemWidth = 52,
                dockWidth = 2304,
                navWidth = 240,
                trayWidth = 300,
                padding = 16
            )
        )

        // 20 apps * 52px = 1040px exceeds 1000 - 240 - 300 - 16 = 444px -> clamped
        assertEquals(
            444,
            computeDockTasksWidth(
                appCount = 20,
                itemWidth = 52,
                dockWidth = 1000,
                navWidth = 240,
                trayWidth = 300,
                padding = 16
            )
        )

        // Before dock is measured (dockWidth == 0), falls back to desired width
        assertEquals(
            156,
            computeDockTasksWidth(
                appCount = 3,
                itemWidth = 52,
                dockWidth = 0,
                navWidth = 0,
                trayWidth = 0,
                padding = 16
            )
        )
    }

    @Test
    fun clampPopupPosition_keepsPopupInsideScreenAboveDock() {
        assertEquals(
            2104 to 1116,
            clampPopupPosition(
                x = 2250,
                y = 1380,
                popupWidth = 200,
                popupHeight = 240,
                displayWidth = 2304,
                displayHeight = 1440,
                bottomReserve = 84
            )
        )
        assertEquals(
            0 to 0,
            clampPopupPosition(
                x = -50,
                y = -20,
                popupWidth = 200,
                popupHeight = 240,
                displayWidth = 2304,
                displayHeight = 1440,
                bottomReserve = 84
            )
        )
    }
}
