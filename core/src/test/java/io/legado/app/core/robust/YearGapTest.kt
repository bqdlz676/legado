package io.legado.app.core.robust

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 年份缺失：四类非法输入各自的独立断言 + 合法年份原样透传。
 * 为什么要逐类断言：这四类在生产里来源完全不同（缺失=数据没录、0=上游默认值、负数=公元前写法、过大=录错），
 * 混成一个 assertTrue 就只能知道「有问题」，不知道是哪类在漏。
 */
class YearGapTest {

    @Test
    fun `缺失年份给年代未详`() {
        assertEquals(YearGap.UNKNOWN_LABEL, YearGap.label(null, maxYear = 2026))
    }

    @Test
    fun `零年份给年代未详`() {
        assertEquals(YearGap.UNKNOWN_LABEL, YearGap.label(0, maxYear = 2026))
    }

    @Test
    fun `负年份给年代未详而不是公元前`() {
        assertEquals(YearGap.UNKNOWN_LABEL, YearGap.label(-221, maxYear = 2026))
    }

    @Test
    fun `超过上限的未来年份给年代未详`() {
        assertEquals(YearGap.UNKNOWN_LABEL, YearGap.label(2099, maxYear = 2026))
    }

    @Test
    fun `合法年份原样透传带与不带后缀`() {
        assertEquals("1935 年", YearGap.label(1935, maxYear = 2026))
        assertEquals("1935", YearGap.label(1935, maxYear = 2026, withSuffix = false))
    }

    @Test
    fun `isKnown 与 label 结论一致`() {
        assertTrue(YearGap.isKnown(1935, maxYear = 2026))
        assertFalse(YearGap.isKnown(0, maxYear = 2026))
        assertFalse(YearGap.isKnown(null, maxYear = 2026))
    }

    @Test
    fun `区间一端缺失保持可读`() {
        assertEquals("1900—？", YearGap.rangeLabel(1900, null, maxYear = 2026))
        assertEquals("？—1935", YearGap.rangeLabel(null, 1935, maxYear = 2026))
        assertEquals(YearGap.UNKNOWN_LABEL, YearGap.rangeLabel(null, 0, maxYear = 2026))
        assertEquals("1900—1935", YearGap.rangeLabel(1900, 1935, maxYear = 2026))
    }
}
