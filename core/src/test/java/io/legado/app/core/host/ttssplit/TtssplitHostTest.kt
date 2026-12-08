package io.legado.app.core.host.ttssplit

import io.legado.app.core.host.ttssplit.ChunkMark
import io.legado.app.core.host.ttssplit.SplitEvent
import io.legado.app.core.host.ttssplit.SplitStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朗读分句纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TtssplitHostTest {

    private fun host() = TtssplitHost()

    private fun load(h: TtssplitHost, limit: Int = 20) {
        h.dispatch(SplitEvent.LoadContext(limit))
    }

    @Test
    fun `initial stage empty with zero chunks`() {
        val h = host()
        assertEquals(0, h.state.chunks.size)
        assertFalse(h.state.loaded)
        assertEquals(SplitStage.Empty, h.stage)
    }

    @Test
    fun `load context lands ready with limit`() {
        val h = host()
        load(h, limit = 12)
        assertEquals(12, h.state.maxChars)
        assertTrue(h.state.loaded)
        assertEquals(SplitStage.Ready, h.stage)
    }

    @Test
    fun `short single sentence emits one plain chunk`() {
        val h = host()
        load(h)
        h.dispatch(SplitEvent.Split("春天来了。", 1000L))
        assertEquals(1, h.state.chunks.size)
        val chunk = h.state.chunks[0]
        assertEquals("春天来了。", chunk.text)
        assertEquals(0, chunk.start)
        assertEquals(5, chunk.end)
        assertEquals(ChunkMark.PLAIN, chunk.mark)
        assertEquals(SplitStage.Ready, h.stage)
    }

    @Test
    fun `two sentences split into two plain chunks`() {
        val h = host()
        load(h)
        h.dispatch(SplitEvent.Split("春天来了。花开了。", 1001L))
        assertEquals(2, h.state.chunks.size)
        assertEquals("春天来了。", h.state.chunks[0].text)
        assertEquals("花开了。", h.state.chunks[1].text)
        assertEquals(5, h.state.chunks[0].end)
        // 句2「花开了。」从索引 5 起（花=5，句1 句号占索引 4），start=5。
        assertEquals(5, h.state.chunks[1].start)
    }

    @Test
    fun `long sentence splits by comma into long split chunks`() {
        val h = host()
        load(h, limit = 10)
        h.dispatch(SplitEvent.Split("春风拂面阳光明媚鸟语花香春意盎然,正是出游好时节。", 1002L))
        assertTrue(h.state.chunks.size >= 2)
        assertTrue(h.state.chunks.all { it.text.length <= 10 })
        assertTrue(h.state.chunks.all { it.mark == ChunkMark.LONG_SPLIT })
        assertEquals(1, h.stats.splitLongCount)
        assertEquals(SplitStage.Degraded, h.stage)
    }

    @Test
    fun `clause still over limit is hard cut to chunks under limit`() {
        val h = host()
        load(h, limit = 7)
        h.dispatch(SplitEvent.Split("aaaaaaaaaaaaaaaaaaaa", 1003L))
        assertEquals(3, h.state.chunks.size)
        assertEquals(7, h.state.chunks[0].text.length)
        assertEquals(7, h.state.chunks[1].text.length)
        assertEquals(6, h.state.chunks[2].text.length)
        assertTrue(h.state.chunks.all { it.mark == ChunkMark.HARD_CUT })
        assertEquals(2, h.stats.hardCutCount)
        assertEquals(SplitStage.Degraded, h.stage)
    }

    @Test
    fun `text length exactly at limit stays plain`() {
        val h = host()
        load(h, limit = 5)
        h.dispatch(SplitEvent.Split("一二三四五", 1004L))
        assertEquals(1, h.state.chunks.size)
        assertEquals(ChunkMark.PLAIN, h.state.chunks[0].mark)
        assertEquals(5, h.state.chunks[0].text.length)
    }

    @Test
    fun `limit one hard cuts every character`() {
        val h = host()
        load(h, limit = 1)
        h.dispatch(SplitEvent.Split("ab", 1005L))
        assertEquals(2, h.state.chunks.size)
        assertEquals("a", h.state.chunks[0].text)
        assertEquals("b", h.state.chunks[1].text)
        assertTrue(h.state.chunks.all { it.mark == ChunkMark.HARD_CUT })
    }

    @Test
    fun `chunk offsets match original text after mixed split`() {
        val h = host()
        load(h, limit = 20)
        h.dispatch(SplitEvent.Split("你好，世界。再见。", 1006L))
        assertEquals(2, h.state.chunks.size)
        assertEquals("你好，世界。", h.state.chunks[0].text)
        assertEquals("再见。", h.state.chunks[1].text)
        assertEquals(0, h.state.chunks[0].start)
        assertEquals(6, h.state.chunks[0].end)
        assertEquals(6, h.state.chunks[1].start)
        assertEquals(9, h.state.chunks[1].end)
    }

    @Test
    fun `empty text lands empty and counts placeholder`() {
        val h = host()
        load(h)
        h.dispatch(SplitEvent.Split("", 1007L))
        assertEquals(0, h.state.chunks.size)
        assertEquals(1, h.stats.placeholderCount)
        assertEquals(ChunkMark.EMPTY, h.lastMark)
        assertEquals(SplitStage.Empty, h.stage)
    }

    @Test
    fun `split before context loaded stays empty`() {
        val h = host()
        h.dispatch(SplitEvent.Split("随便一句。", 1008L))
        assertEquals(0, h.state.chunks.size)
        assertEquals(ChunkMark.EMPTY, h.lastMark)
        assertEquals(SplitStage.Empty, h.stage)
    }

    @Test
    fun `zero max chars fails and counts invalid`() {
        val h = host()
        h.dispatch(SplitEvent.LoadContext(0))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(SplitStage.Failed, h.stage)
    }

    @Test
    fun `negative max chars fails and counts invalid`() {
        val h = host()
        h.dispatch(SplitEvent.LoadContext(-3))
        assertEquals(1, h.stats.invalidCount)
        assertEquals("max chars must be positive", h.reason)
        assertEquals(SplitStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event`() {
        val h = host()
        load(h)
        h.dispatch(SplitEvent.Split("句子。", 1009L))
        h.dispatch(SplitEvent.Split("又一句。", 1010L))
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.finishedCount)
    }

    @Test
    fun `reset clears loaded context and chunks`() {
        val h = host()
        load(h)
        h.dispatch(SplitEvent.Split("句子。", 1011L))
        h.dispatch(SplitEvent.Reset)
        assertFalse(h.state.loaded)
        assertEquals(0, h.state.chunks.size)
        assertEquals(SplitStage.Empty, h.stage)
    }

    // 主路径：字符上限恰为下限 1 等号，合法载入，不判非法。
    @Test
    fun `one max char accepted lower bound`() {
        val h = host()
        h.dispatch(SplitEvent.LoadContext(1))
        assertTrue(h.state.loaded)
        assertEquals(SplitStage.Ready, h.stage)
    }

    // 边界：事件时刻 0L 等号为非负下限，合法落账，快照时刻落零。
    @Test
    fun `zero event ms accepted lower bound`() {
        val h = host()
        load(h)
        h.dispatch(SplitEvent.Split("句子。", 0L))
        assertEquals(0L, h.state.lastEventMs)
    }
}
