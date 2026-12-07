package io.legado.app.core.host.pinyinmatch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PinyinMatchHost 单测：覆盖命中、未命中、分词、边界与非法输入，断言位置与长度具体值。
 */
class PinyinMatchHostTest {

    private val host = PinyinMatchHost()
    private val stamp = 1733500800000L

    @Test
    fun `完整命中返回起点0与完整长度`() {
        val state = host.match("HLM", "hlm", stamp)
        val ready = state as PinyinMatchState.Ready
        assertTrue(ready.hit)
        assertEquals(0, ready.position)
        assertEquals(3, ready.matchLength)
        assertEquals(1, ready.tokenCount)
    }

    @Test
    fun `空格分词后拼接命中`() {
        val state = host.match("HLM", "h lm", stamp)
        val ready = state as PinyinMatchState.Ready
        assertTrue(ready.hit)
        assertEquals(0, ready.position)
        assertEquals(3, ready.matchLength)
        assertEquals(2, ready.tokenCount)
    }

    @Test
    fun `未命中位置为负一长度为零`() {
        val state = host.match("HLM", "xyz", stamp)
        val ready = state as PinyinMatchState.Ready
        assertFalse(ready.hit)
        assertEquals(-1, ready.position)
        assertEquals(0, ready.matchLength)
    }

    @Test
    fun `索引串为空返回Empty态`() {
        val state = host.match("", "hlm", stamp)
        assertTrue(state is PinyinMatchState.Empty)
        assertEquals("索引串为空白", (state as PinyinMatchState.Empty).reason)
    }

    @Test
    fun `查询串为空返回Empty态`() {
        val state = host.match("HLM", "", stamp)
        assertTrue(state is PinyinMatchState.Empty)
    }

    @Test
    fun `纯空格查询返回Empty态`() {
        val state = host.match("HLM", "   ", stamp)
        assertTrue(state is PinyinMatchState.Empty)
    }

    @Test
    fun `ASCII字母大小写不敏感匹配`() {
        val state = host.match("Abc", "aBc", stamp)
        val ready = state as PinyinMatchState.Ready
        assertTrue(ready.hit)
        assertEquals(0, ready.position)
        assertEquals(3, ready.matchLength)
    }

    @Test
    fun `中段连续命中返回正确起点`() {
        val state = host.match("XHYJ", "HY", stamp)
        val ready = state as PinyinMatchState.Ready
        assertTrue(ready.hit)
        assertEquals(1, ready.position)
        assertEquals(2, ready.matchLength)
    }

    @Test
    fun `首尾空白折叠返回Degraded态`() {
        val state = host.match("HLM", " hlm ", stamp)
        assertTrue(state is PinyinMatchState.Degraded)
        val degraded = state as PinyinMatchState.Degraded
        assertEquals(1, degraded.tokenCount)
    }

    @Test
    fun `多词元分词计数为三`() {
        val state = host.match("ABC", "a b c", stamp)
        val ready = state as PinyinMatchState.Ready
        assertEquals(3, ready.tokenCount)
        assertTrue(ready.hit)
    }

    @Test
    fun `查询长于索引时未命中`() {
        val state = host.match("AB", "ABCD", stamp)
        val ready = state as PinyinMatchState.Ready
        assertFalse(ready.hit)
        assertEquals(-1, ready.position)
    }

    @Test
    fun `Ready态时间戳由入参透传`() {
        val state = host.match("HLM", "hlm", stamp)
        assertEquals(stamp, state.nowMs)
    }

    @Test
    fun `数字子串命中返回数字起点`() {
        val state = host.match("1942S", "42", stamp)
        val ready = state as PinyinMatchState.Ready
        assertTrue(ready.hit)
        assertEquals(2, ready.position)
        assertEquals(2, ready.matchLength)
    }

    @Test
    fun `统计区分命中与未命中计数`() {
        val stats = PinyinMatchStats.EMPTY
            .record(host.match("HLM", "hlm", stamp))
            .record(host.match("HLM", "xyz", stamp))
            .record(host.match("", "q", stamp))
        assertEquals(3, stats.total)
        assertEquals(1, stats.hit)
        assertEquals(1, stats.miss)
        assertEquals(1, stats.empty)
        assertEquals(2, stats.judged)
    }

    @Test
    fun `重复词元拼接后超出索引长度未命中`() {
        val state = host.match("HLM", "hlm hlm", stamp)
        val ready = state as PinyinMatchState.Ready
        assertFalse(ready.hit)
        assertEquals(2, ready.tokenCount)
        assertEquals(-1, ready.position)
    }

    @Test
    fun `Empty态时间戳由入参透传`() {
        val state = host.match("", "q", 1733500802000L)
        assertEquals(1733500802000L, state.nowMs)
    }
}
