package io.legado.app.ui.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PreferenceSearchTest {

    @Test
    fun `matches localized preference titles summaries and categories`() {
        assertEquals(true, configPreferenceMatches("THEME", "Theme settings", null, emptyList()))
        assertEquals(true, configPreferenceMatches("network", "Other", "Network behavior", emptyList()))
        assertEquals(true, configPreferenceMatches("night", "Accent", null, listOf("Night colors")))
        assertFalse(configPreferenceMatches(" ", "Theme", "Interface colors", emptyList()))
        assertFalse(configPreferenceMatches("cache", "Theme", "Interface colors", emptyList()))
    }
}
