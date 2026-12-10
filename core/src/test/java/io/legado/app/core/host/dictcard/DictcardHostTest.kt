package io.legado.app.core.host.dictcard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡片高度估算单测：逐条对照派单判据，断言均为具体值——改坏行高 / 展开 / 折叠规则即变红。
 */
class DictcardHostTest {

    private fun host() = DictcardHost()

    @Test
    fun `two senses fit one row`() {
        val h = host()
        val r = h.measure("春风", 2, 1000L)
        assertEquals(1, r.totalRows)
        assertEquals(120, r.height)
        assertFalse(r.needsExpand)
        assertEquals(2, r.visibleSenses)
        assertEquals(CardMark.OK, r.mark)
        assertEquals(CardStage.Ready, h.stage())
    }

    @Test
    fun `three senses occupy two rows`() {
        val h = host()
        val r = h.measure("春风", 3, 1000L)
        assertEquals(2, r.totalRows)
        assertEquals(168, r.height)
        assertEquals(3, r.visibleSenses)
    }

    @Test
    fun `single sense one row`() {
        val h = host()
        val r = h.measure("风", 1, 1000L)
        assertEquals(1, r.totalRows)
        assertEquals(120, r.height)
        assertEquals(1, r.visibleSenses)
    }

    @Test
    fun `four senses stay collapsed`() {
        val h = host()
        val r = h.measure("春风", 4, 1000L)
        assertEquals(2, r.totalRows)
        assertFalse(r.needsExpand)
        assertEquals(4, r.visibleSenses)
    }

    @Test
    fun `five senses need expand and fold to four`() {
        val h = host()
        val r = h.measure("春风", 5, 1000L)
        assertEquals(3, r.totalRows)
        assertTrue(r.needsExpand)
        assertEquals(4, r.visibleSenses)
    }

    @Test
    fun `six senses three rows folded to four`() {
        val h = host()
        val r = h.measure("春风", 6, 1000L)
        assertEquals(3, r.totalRows)
        assertEquals(4, r.visibleSenses)
        assertTrue(r.needsExpand)
    }

    @Test
    fun `zero senses yields empty`() {
        val h = host()
        val r = h.measure("春风", 0, 1000L)
        assertEquals(CardMark.EMPTY, r.mark)
        assertEquals(CardStage.Empty, h.stage())
        assertEquals(72, r.height)
    }

    @Test
    fun `negative sense count rejected as invalid`() {
        val h = host()
        val r = h.measure("春风", -1, 1000L)
        assertEquals(CardMark.INVALID, r.mark)
        assertEquals(CardStage.Failed, h.stage())
    }

    @Test
    fun `blank term rejected as invalid`() {
        val h = host()
        val r = h.measure("   ", 3, 1000L)
        assertEquals(CardMark.INVALID, r.mark)
        assertEquals(CardStage.Failed, h.stage())
    }

    @Test
    fun `overlong term degrades`() {
        val h = host()
        val r = h.measure("一二三四五六七八九十一二X", 3, 1000L)
        assertEquals(CardMark.LONG_TERM, r.mark)
        assertEquals(CardStage.Degraded, h.stage())
    }

    @Test
    fun `height grows by row`() {
        val h = host()
        val two = h.measure("春风", 2, 1000L)
        val four = h.measure("春风", 4, 1000L)
        assertEquals(120, two.height)
        assertEquals(168, four.height)
        assertEquals(48, four.height - two.height)
    }

    @Test
    fun `visible equals count when within capacity`() {
        val h = host()
        val r = h.measure("春风", 3, 1000L)
        assertEquals(r.senseCount, r.visibleSenses)
    }

    @Test
    fun `twelve senses six rows`() {
        val h = host()
        val r = h.measure("春风", 12, 1000L)
        assertEquals(6, r.totalRows)
        assertEquals(360, r.height)
    }

    @Test
    fun `seven senses round up to four rows`() {
        val h = host()
        val r = h.measure("春风", 7, 1000L)
        assertEquals(4, r.totalRows)
        assertEquals(4, r.visibleSenses)
    }

    @Test
    fun `term exactly twelve stays ready`() {
        val h = host()
        val r = h.measure("一二三四五六七八九十一二", 2, 1000L)
        assertEquals(CardMark.OK, r.mark)
        assertEquals(CardStage.Ready, h.stage())
    }

    @Test
    fun `nowMs carried through measure`() {
        val h = host()
        h.measure("春风", 2, 1700000000000L)
        assertEquals(1700000000000L, h.lastNowMs())
    }

    @Test
    fun `stats count measure empty invalid expanded`() {
        val h = host()
        h.measure("春风", 0, 1000L)
        h.measure("春风", -1, 1000L)
        h.measure("春风", 5, 1000L)
        val snap = h.stats().snapshot()
        // snapshot 返回 Map<String, Long>（DictcardStats:31）
        assertEquals(3L, snap["measures"])
        assertEquals(1L, snap["empty"])
        assertEquals(1L, snap["invalid"])
        assertEquals(1L, snap["expanded"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.measure("春风", 2, 1000L)
        h.accept(CardEvent.Reset)
        assertEquals(CardStage.Empty, h.stage())
        assertEquals(0L, h.lastNowMs())
    }

    // 对账 · 超长词条登记降级次数，估算次数同时计入 measures。
    @Test
    fun `overlong degraded recorded in stats`() {
        val h = host()
        h.measure("一二三四五六七八九十一二X", 3, 1000L)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["degraded"])
        assertEquals(1L, snap["measures"])
    }

    // 对账 · 复位只清轨迹，累计估算次数保留。
    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        h.measure("春风", 2, 1000L)
        h.accept(CardEvent.Reset)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["measures"])
    }
}
