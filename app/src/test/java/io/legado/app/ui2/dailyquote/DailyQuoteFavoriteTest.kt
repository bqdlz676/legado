package io.legado.app.ui2.dailyquote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 收藏日集合编解码与切换纯函数单测。
 */
class DailyQuoteFavoriteTest {

    @Test
    fun `encode decode round trip keeps days`() {
        val days = setOf("01-01", "01-02")
        assertEquals(days, decodeFavoriteDays(encodeFavoriteDays(days)))
    }

    @Test
    fun `decode blank or null returns empty set`() {
        assertTrue(decodeFavoriteDays(null).isEmpty())
        assertTrue(decodeFavoriteDays("").isEmpty())
        assertTrue(decodeFavoriteDays("   ").isEmpty())
    }

    @Test
    fun `decode trims blanks and drops empty tokens`() {
        assertEquals(setOf("01-01"), decodeFavoriteDays(" 01-01 , ,"))
    }

    @Test
    fun `encode skips blank tokens`() {
        assertEquals("01-01", encodeFavoriteDays(setOf("01-01", "  ", "")))
    }

    @Test
    fun `toggle adds then removes same day`() {
        var set = toggleFavoriteDay(emptySet(), "01-01")
        assertTrue(set.contains("01-01"))
        set = toggleFavoriteDay(set, "01-01")
        assertFalse(set.contains("01-01"))
    }

    @Test
    fun `toggle keeps other favorites`() {
        val set = toggleFavoriteDay(setOf("01-01"), "01-02")
        assertEquals(setOf("01-01", "01-02"), set)
    }
}
