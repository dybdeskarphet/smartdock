package cu.axel.smartdock.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DockActionsTest {

    @Test
    fun dockActionToResizeMode_distinguishesSnapLeftRightFromPinnedMoveActions() {
        assertEquals("tiled-left", dockActionToResizeMode(ACTION_SNAP_LEFT))
        assertEquals("tiled-right", dockActionToResizeMode(ACTION_SNAP_RIGHT))
        assertEquals("tiled-top", dockActionToResizeMode(ACTION_SNAP_TOP))
        assertEquals("tiled-bottom", dockActionToResizeMode(ACTION_SNAP_BOTTOM))
        assertEquals("fullscreen", dockActionToResizeMode(ACTION_RESIZE_FULLSCREEN))
        assertEquals("maximized", dockActionToResizeMode(ACTION_RESIZE_MAXIMIZED))
        assertEquals("standard", dockActionToResizeMode(ACTION_RESIZE_STANDARD))
        assertEquals("portrait", dockActionToResizeMode(ACTION_RESIZE_PORTRAIT))

        // Pinned-icon move actions must never map to window resize modes
        assertNull(dockActionToResizeMode(ACTION_MOVE_LEFT))
        assertNull(dockActionToResizeMode(ACTION_MOVE_RIGHT))
        assertNull(dockActionToResizeMode(ACTION_PIN))
        assertNull(dockActionToResizeMode(ACTION_UNPIN))
        assertNull(dockActionToResizeMode(ACTION_CLOSE))
    }
}
