package app.dartsscorer

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabStackTest {
    @Test
    fun `Settings sits on Visit, so the Visit outlives it and Back returns there`() {
        val stack = NavBackStack<NavKey>(Visit)
        stack.showTopLevel(TopLevelDestination.SettingsTab)
        assertEquals(listOf(Visit, Settings), stack.toList())
        assertEquals(TopLevelDestination.SettingsTab, stack.currentTab())
        stack.showTopLevel(TopLevelDestination.VisitTab)
        assertEquals(listOf<NavKey>(Visit), stack.toList())
    }

    @Test
    fun `tapping between tabs never deepens the stack`() {
        val stack = NavBackStack<NavKey>(Visit)
        repeat(6) {
            stack.showTopLevel(TopLevelDestination.SettingsTab)
            stack.showTopLevel(TopLevelDestination.VisitTab)
        }
        stack.showTopLevel(TopLevelDestination.SettingsTab)
        assertEquals(listOf(Visit, Settings), stack.toList())
    }

    @Test
    fun `a tab tap from a detail screen returns to that tab`() {
        val stack = NavBackStack<NavKey>(Visit, Settings, Licences)
        assertEquals(TopLevelDestination.SettingsTab, stack.currentTab())
        stack.showTopLevel(TopLevelDestination.SettingsTab)
        assertEquals(listOf(Visit, Settings), stack.toList())
        assertEquals(TopLevelDestination.VisitTab, NavBackStack<NavKey>(Visit, Support).currentTab())
    }

    @Test
    fun `a stack an older build saved with Settings at its root gets Visit back`() {
        val stack = NavBackStack<NavKey>(Settings)
        stack.showTopLevel(TopLevelDestination.VisitTab)
        assertEquals(listOf<NavKey>(Visit), stack.toList())
    }

    @Test
    fun `a Hub's Settings sits on the hub screen without tabs, and Back returns to it`() {
        val stack = NavBackStack<NavKey>(Visit, HubRole, Settings)
        assertFalse(stack.showsTabs())
        assertFalse(NavBackStack<NavKey>(Visit, HubRole, Settings, Licences).showsTabs())
        stack.removeLastOrNull()
        assertEquals(listOf(Visit, HubRole), stack.toList())
        assertTrue(NavBackStack<NavKey>(Visit, Settings).showsTabs())
        assertFalse(NavBackStack<NavKey>(Visit, Settings, Licences).showsTabs())
    }

    @Test
    fun `a Hub's role rows in Settings return to the hub screen`() {
        val stack = NavBackStack<NavKey>(Visit, HubRole, Settings, Licences)
        stack.returnTo(HubRole)
        assertEquals(listOf(Visit, HubRole), stack.toList())
    }
}
