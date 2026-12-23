package org.mozilla.fenix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mozilla.fenix.components.menu.configuration.BrowserMenuConfiguration
import org.mozilla.fenix.components.menu.configuration.FenixMenuItem.*
import org.mozilla.fenix.components.menu.configuration.HomeMenuConfiguration
import org.mozilla.fenix.home.ui.recentTerms

class BlankInterfaceTest {
    @Test fun recentSearchesIgnoreEmptyAndRepeatedEntries() {
        val records = listOf(2L to " older ", 3L to "  ", 8L to null, 9L to "New", 4L to "Older")
        assertEquals(listOf("New", "Older"), recentTerms(records))
        assertTrue(recentTerms(emptyList()).isEmpty())
    }

    @Test fun recentSearchesShowFourNewest() {
        assertEquals(listOf("8", "7", "6", "5"), recentTerms((1L..8L).map { it to " $it " }))
    }

    @Test fun popupHasFixedNavigationAndTabActions() {
        val sections = BrowserMenuConfiguration.allSections()
        assertTrue(sections.first().isSticky)
        assertEquals(listOf(Back, Forward, Bookmark, Downloads, Refresh), sections.first().items)
        assertEquals(listOf(NewTab, NewPrivateTab, TabGroup), sections[1].items)
        assertEquals(listOf(NewTab, NewPrivateTab, TabGroup), HomeMenuConfiguration.sections().first().items)
        assertEquals(listOf(IPProtection), sections[2].items)
        assertEquals(listOf(IPProtection), HomeMenuConfiguration.sections()[1].items)
    }
}
