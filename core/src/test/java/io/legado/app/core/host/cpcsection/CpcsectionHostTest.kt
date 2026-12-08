package io.legado.app.core.host.cpcsection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 长征 17 段分段单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 口径：段起点 = 序号 · 总长 / 17；段长 > 可视长判跨屏；分段点按可视长逐段切分。
 */
class CpcsectionHostTest {

    private fun locate(index: Int, nodes: Int, total: Int, view: Int, nowMs: Long = 0L): CpcsectionHost {
        val h = CpcsectionHost()
        h.dispatch(CpcsectionEvent.Locate(SectionQuery(index, nodes, total, view, nowMs)))
        return h
    }

    @Test
    fun `initial host sits in empty placeholder`() {
        val h = CpcsectionHost()
        assertEquals(0, h.result.segIndex)
        assertEquals(0, h.result.sectionLength)
        assertEquals(SectionStage.Empty, h.stage)
    }

    @Test
    fun `first segment starts at zero offset`() {
        val h = locate(0, 3, 1700, 200)
        assertEquals(0, h.result.startOffset)
        assertEquals(100, h.result.endOffset)
        assertEquals(100, h.result.sectionLength)
        assertFalse(h.result.crossScreen)
        assertEquals(SectionStage.Ready::class, h.stage::class)
    }

    @Test
    fun `middle segment offsets follow equal division`() {
        val h = locate(8, 4, 1700, 200)
        assertEquals(800, h.result.startOffset)
        assertEquals(900, h.result.endOffset)
        assertEquals(4, h.result.nodeCount)
    }

    @Test
    fun `last segment ends at total length`() {
        val h = locate(16, 3, 1700, 200)
        assertEquals(1600, h.result.startOffset)
        assertEquals(1700, h.result.endOffset)
    }

    @Test
    fun `segment longer than view crosses screen with one split`() {
        val h = locate(0, 3, 1700, 50)
        assertTrue(h.result.crossScreen)
        assertEquals(1, h.result.splitPoints.size)
        assertEquals(50, h.result.splitPoints[0])
        assertEquals(SectionStage.Degraded::class, h.stage::class)
        assertEquals(SectionMark.CROSS, h.lastMark)
    }

    @Test
    fun `long segment accumulates multiple split points`() {
        val h = locate(0, 3, 5100, 80)
        assertEquals(300, h.result.sectionLength)
        assertTrue(h.result.crossScreen)
        assertEquals(3, h.result.splitPoints.size)
        assertEquals(80, h.result.splitPoints[0])
        assertEquals(160, h.result.splitPoints[1])
        assertEquals(240, h.result.splitPoints[2])
    }

    @Test
    fun `segment equal to view length does not cross`() {
        val h = locate(0, 3, 1700, 100)
        assertFalse(h.result.crossScreen)
        assertEquals(0, h.result.splitPoints.size)
        assertEquals(SectionStage.Ready::class, h.stage::class)
    }

    @Test
    fun `negative index fails`() {
        val h = locate(-1, 3, 1700, 200)
        assertEquals(SectionStage.Failed::class, h.stage::class)
        assertEquals(CpcsectionHost.REASON_INDEX, h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `index seventeen fails as out of range`() {
        val h = locate(17, 3, 1700, 200)
        assertEquals(CpcsectionHost.REASON_INDEX, h.reason)
        assertEquals(SectionMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative total length fails`() {
        val h = locate(0, 3, -10, 200)
        assertEquals(CpcsectionHost.REASON_LENGTH, h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `non positive view length fails`() {
        val h = locate(0, 3, 1700, 0)
        assertEquals(CpcsectionHost.REASON_VIEW, h.reason)
    }

    @Test
    fun `negative node count fails`() {
        val h = locate(0, -2, 1700, 200)
        assertEquals(CpcsectionHost.REASON_NODES, h.reason)
    }

    @Test
    fun `zero node count settles empty`() {
        val h = locate(0, 0, 1700, 200)
        assertEquals(SectionStage.Empty, h.stage)
        assertEquals(SectionMark.EMPTY, h.lastMark)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero total length settles empty`() {
        val h = locate(3, 4, 0, 200)
        assertEquals(SectionStage.Empty, h.stage)
        assertEquals(0, h.result.sectionLength)
    }

    @Test
    fun `node total accumulates across locates`() {
        val h = CpcsectionHost()
        h.dispatch(CpcsectionEvent.Locate(SectionQuery(0, 3, 1700, 200, 0L)))
        h.dispatch(CpcsectionEvent.Locate(SectionQuery(1, 4, 1700, 200, 0L)))
        assertEquals(2, h.stats.eventTotal)
        assertEquals(7, h.stats.nodeTotal)
    }

    @Test
    fun `crossed counter records cross screen runs`() {
        val h = locate(0, 3, 5100, 80)
        assertEquals(1, h.stats.crossedCount)
        assertEquals(3, h.stats.splitTotal)
    }

    @Test
    fun `uneven total length keeps integer per segment`() {
        val h = locate(0, 3, 171, 200)
        assertEquals(10, h.result.sectionLength)
        assertEquals(10, h.result.endOffset)
    }

    @Test
    fun `reset returns to empty placeholder`() {
        val h = locate(0, 3, 1700, 200)
        h.dispatch(CpcsectionEvent.Reset)
        assertEquals(SectionStage.Empty, h.stage)
        assertEquals(0, h.result.sectionLength)
    }

    @Test
    fun `now ms passes through on failed stage`() {
        val h = locate(-1, 3, 1700, 200, 1733500000000L)
        val failed = h.stage as SectionStage.Failed
        assertEquals(1733500000000L, failed.nowMs)
    }
}
