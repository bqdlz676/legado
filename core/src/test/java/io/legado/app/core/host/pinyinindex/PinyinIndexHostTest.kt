package io.legado.app.core.host.pinyinindex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PinyinIndexHost 单测：覆盖正例、边界与非法输入，断言具体索引值与状态字段。
 */
class PinyinIndexHostTest {

    private val host = PinyinIndexHost()
    private val stamp = 1733500800000L

    @Test
    fun `收录两字产出大写首字母串`() {
        val state = host.build("北方", stamp)
        assertTrue(state is PinyinIndexState.Ready)
        val ready = state as PinyinIndexState.Ready
        assertEquals("BF", ready.index)
        assertEquals(2, ready.charCount)
    }

    @Test
    fun `收录三字首字母顺序保留`() {
        val state = host.build("大风车", stamp)
        val ready = state as PinyinIndexState.Ready
        assertEquals("DFC", ready.index)
        assertEquals(3, ready.charCount)
    }

    @Test
    fun `汉字与ASCII混合时ASCII原样保留`() {
        val state = host.build("java三水", stamp)
        val ready = state as PinyinIndexState.Ready
        assertEquals("javaSS", ready.index)
        // why：charCount = source.length（PinyinIndexHost.kt L41），「java三水」4 ASCII + 2 汉字 = 6 字符。
        assertEquals(6, ready.charCount)
    }

    @Test
    fun `数字原样保留并拼在汉字首字母后`() {
        val state = host.build("1942书", stamp)
        val ready = state as PinyinIndexState.Ready
        assertEquals("1942S", ready.index)
    }

    @Test
    fun `空白字符原样保留在索引串中`() {
        val state = host.build("三 国", stamp)
        val ready = state as PinyinIndexState.Ready
        assertEquals("S G", ready.index)
    }

    @Test
    fun `空串返回Empty态`() {
        val state = host.build("", stamp)
        assertTrue(state is PinyinIndexState.Empty)
        assertEquals(stamp, state.nowMs)
    }

    @Test
    fun `纯空白串返回Empty态`() {
        val state = host.build("   ", stamp)
        assertTrue(state is PinyinIndexState.Empty)
        assertEquals("源串为空白", (state as PinyinIndexState.Empty).reason)
    }

    @Test
    fun `未收录汉字触发Degraded并保留原字符`() {
        val state = host.build("阿龘", stamp)
        assertTrue(state is PinyinIndexState.Degraded)
        val degraded = state as PinyinIndexState.Degraded
        assertEquals("A龘", degraded.index)
        assertEquals(1, degraded.unresolvedCount)
        assertEquals("龘", degraded.unresolvedSample)
    }

    @Test
    fun `全收录时不产生降级计数`() {
        val state = host.build("三水山", stamp)
        val ready = state as PinyinIndexState.Ready
        assertEquals("SSS", ready.index)
    }

    @Test
    fun `ASCII大小写与字母顺序原样保留`() {
        val state = host.build("Abc123", stamp)
        val ready = state as PinyinIndexState.Ready
        assertEquals("Abc123", ready.index)
    }

    @Test
    fun `间隔号等标点原样保留`() {
        val state = host.build("西·水", stamp)
        val ready = state as PinyinIndexState.Ready
        assertEquals("X·S", ready.index)
    }

    @Test
    fun `Ready态时间戳由入参透传`() {
        val state = host.build("书", stamp)
        assertEquals(stamp, state.nowMs)
    }

    @Test
    fun `Empty态时间戳由入参透传`() {
        val state = host.build("", 1733500801000L)
        assertEquals(1733500801000L, state.nowMs)
    }

    @Test
    fun `统计记录Ready与Degraded分支计数`() {
        val stats = PinyinIndexStats.EMPTY
            .record(host.build("书", stamp))
            .record(host.build("阿龘", stamp))
            .record(host.build("", stamp))
        assertEquals(3, stats.total)
        assertEquals(1, stats.ready)
        assertEquals(1, stats.degraded)
        assertEquals(1, stats.empty)
        assertEquals(2, stats.resolved)
    }

    @Test
    fun `英文书名与汉字混排出索引串`() {
        val state = host.build("Book书", stamp)
        val ready = state as PinyinIndexState.Ready
        assertEquals("BookS", ready.index)
        assertEquals(5, ready.charCount)
    }

    @Test
    fun `零值统计各分支计数均为零`() {
        assertEquals(0, PinyinIndexStats.EMPTY.total)
        assertEquals(0, PinyinIndexStats.EMPTY.ready)
        assertEquals(0, PinyinIndexStats.EMPTY.degraded)
        assertEquals(0, PinyinIndexStats.EMPTY.empty)
        assertEquals(0, PinyinIndexStats.EMPTY.failed)
    }
}
