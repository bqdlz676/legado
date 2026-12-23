package io.legado.app.ui2.typo.metric

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LineBreakerTest {

    private fun breaker(capacity: Int) = LineBreaker(capacity)

    @Test
    fun `empty text returns empty list`() {
        assertTrue(breaker(10).breakLines("").isEmpty())
    }

    @Test
    fun `non positive capacity returns empty list`() {
        assertTrue(breaker(0).breakLines("你好世界").isEmpty())
        assertTrue(breaker(-3).breakLines("你好世界").isEmpty())
    }

    @Test
    fun `single char stays on one line`() {
        assertEquals(listOf("好"), breaker(10).breakLines("好"))
    }

    @Test
    fun `text exactly filling one capacity keeps single line`() {
        assertEquals(listOf("一二三四"), breaker(4).breakLines("一二三四"))
    }

    @Test
    fun `chinese wraps by character`() {
        assertEquals(listOf("一二三四", "五六"), breaker(4).breakLines("一二三四五六"))
    }

    @Test
    fun `english breaks by word not mid word`() {
        assertEquals(listOf("hello", "world"), breaker(6).breakLines("hello world"))
    }

    @Test
    fun `whole word moves to next line when overflowing`() {
        assertEquals(listOf("foo", "barbaz"), breaker(6).breakLines("foo barbaz"))
    }

    @Test
    fun `overlong word is force split by char`() {
        assertEquals(listOf("super", "cali"), breaker(5).breakLines("supercali"))
    }

    @Test
    fun `close punctuation does not start a line`() {
        val lines = breaker(3).breakLines("你好，世界")
        assertEquals(listOf("你好，", "世界"), lines)
        assertFalse(lines.any { it.startsWith("，") })
    }

    @Test
    fun `open punctuation does not end a line`() {
        val lines = breaker(3).breakLines("甲乙「丙丁")
        assertEquals(listOf("甲乙", "「丙丁"), lines)
        assertFalse(lines.any { it.endsWith("「") })
    }

    @Test
    fun `leading whitespace is dropped`() {
        assertEquals(listOf("abc"), breaker(5).breakLines("  abc"))
    }

    @Test
    fun `trailing whitespace is trimmed`() {
        assertEquals(listOf("abc"), breaker(5).breakLines("abc "))
    }

    @Test
    fun `mixed chinese and latin wraps correctly`() {
        assertEquals(listOf("上abc", "下"), breaker(4).breakLines("上abc下"))
    }

    @Test
    fun `every reported line stays within capacity`() {
        val lines = breaker(5).breakLines("春花秋月何时了往事知多少小楼昨夜又东风")
        assertTrue(lines.isNotEmpty())
        lines.forEach { assertTrue(it.length <= 5) }
    }

    @Test
    fun `leading close punctuation at text start is kept without crash`() {
        val lines = breaker(3).breakLines("，abc")
        assertEquals(listOf("，", "abc"), lines)
    }
}
