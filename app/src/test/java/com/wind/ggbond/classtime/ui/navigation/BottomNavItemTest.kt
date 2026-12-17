package com.wind.ggbond.classtime.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class BottomNavItemTest {
    @Test
    fun companionListsResolveNestedRoutesAfterClassInitialization() {
        val expectedRoutes = listOf("tab_schedule", "tab_tools", "tab_profile")

        assertEquals(expectedRoutes, BottomNavItem.items.map { it.route })
        assertEquals(expectedRoutes.toSet(), BottomNavItem.routes)
    }
}
