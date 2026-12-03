package io.legado.app.core.text.layout.bookear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 叶次标记单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑩汉字叶次读法正确、n ≤0 返空、超上限标 overCap、过宽标 tooWide
 * 只留数字；附同 n 两次调用逐字相同的确定性回归。
 */
class LeafMarkTest {

    @Test
    fun `汉字叶次读法正确`() {
        val cases = mapOf(
            1 to "一叶",
            2 to "二叶",
            10 to "十叶",
            11 to "十一叶",
            19 to "十九叶",
            20 to "二十叶",
            21 to "二十一叶",
            100 to "一百叶",
            101 to "一百零一叶",
            110 to "一百一十叶",
            9999 to "九千九百九十九叶",
        )
        for ((n, want) in cases) {
            val result = LeafMark.leafMark(n, widthPx = 120f, charSizePx = 14f)
            assertEquals(want, result.text)
            assertEquals(LeafMarkStatus.OK, result.status)
        }
    }

    @Test
    fun `n 不大于 0 返空串判 invalid`() {
        val zero = LeafMark.leafMark(0, widthPx = 120f, charSizePx = 14f)
        assertEquals("", zero.text)
        assertEquals(LeafMarkStatus.INVALID, zero.status)

        val negative = LeafMark.leafMark(-1, widthPx = 120f, charSizePx = 14f)
        assertEquals("", negative.text)
        assertEquals(LeafMarkStatus.INVALID, negative.status)
    }

    @Test
    fun `超上限标 overCap 只留数字`() {
        val over = LeafMark.leafMark(10000, widthPx = 120f, charSizePx = 14f)
        assertTrue(over.overCap)
        assertFalse(over.tooWide)
        assertEquals(LeafMarkStatus.OVER_CAP, over.status)
        assertEquals("10000", over.text)
    }

    @Test
    fun `过宽标 tooWide 只留数字`() {
        // 改坏：过宽仍塞汉字串，即栏宽撑破正文列。
        val narrow = LeafMark.leafMark(11, widthPx = 8f, charSizePx = 14f)
        assertTrue(narrow.tooWide)
        assertFalse(narrow.overCap)
        assertEquals(LeafMarkStatus.TOO_WIDE, narrow.status)
        assertEquals("11", narrow.text)
    }

    @Test
    fun `同一 n 两次调用逐字相同`() {
        val first = LeafMark.leafMark(115, widthPx = 120f, charSizePx = 14f)
        val second = LeafMark.leafMark(115, widthPx = 120f, charSizePx = 14f)
        assertEquals(first.text, second.text)
        assertEquals(first.status, second.status)
    }
}
