package uk.ccez.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.ccez.launcher.AppMenu.Place
import uk.ccez.launcher.AppMenu.Row

/** The rows of an app's menu (owner, 2026-12-11: no row that does nothing). */
class AppMenuTest {
    @Test fun anAppFromTheDrawerPinsOnlyWhenItIsNotOnHome() {
        assertEquals(
            listOf(Row.Pin, Row.Hide, Row.MakePrivate, Row.WordFirst, Row.Shortcuts, Row.Info, Row.Uninstall),
            AppMenu.rows(Place.Drawer, pinned = false, system = false),
        )
        // Already on home: no pin row at all (it was a grey "Pinned" that did nothing).
        assertEquals(
            listOf(Row.Hide, Row.MakePrivate, Row.WordFirst, Row.Shortcuts, Row.Info, Row.Uninstall),
            AppMenu.rows(Place.Drawer, pinned = true, system = false),
        )
    }

    @Test fun aSystemAppHasNoUninstallWhereverItIsHeld() {
        for (place in Place.entries) {
            for (pinned in listOf(false, true)) {
                assertFalse("$place", Row.Uninstall in AppMenu.rows(place, pinned, system = true))
                assertEquals("$place", Row.Uninstall, AppMenu.rows(place, pinned, system = false).last())
                // App info stays: a system app's updates come off from there.
                assertTrue("$place", Row.Info in AppMenu.rows(place, pinned, system = true))
            }
        }
    }

    @Test fun eachPlaceLeadsWithItsOwnRow() {
        assertEquals(Row.Unhide, AppMenu.rows(Place.Hidden, pinned = false, system = false).first())
        assertTrue(Row.MakePrivate in AppMenu.rows(Place.Hidden, pinned = false, system = false))
        assertEquals(Row.ShowInDrawer, AppMenu.rows(Place.Private, pinned = false, system = false).first())
        assertFalse(Row.ShowInDrawer in AppMenu.rows(Place.PrivateProfile, pinned = false, system = false))
        assertEquals(Row.Unpin, AppMenu.rows(Place.Home, pinned = true, system = false).first())
        assertEquals(Row.TakeOut, AppMenu.rows(Place.Folder, pinned = true, system = false).first())
        // Only the drawer offers Pin and Hide.
        for (place in listOf(Place.Hidden, Place.Private, Place.PrivateProfile, Place.Home, Place.Folder)) {
            val rows = AppMenu.rows(place, pinned = false, system = false)
            assertFalse("$place", Row.Pin in rows || Row.Hide in rows)
        }
    }
}
