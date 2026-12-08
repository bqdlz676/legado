package io.legado.app.core.host.folioblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态分流单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BlankHostTest {

    @Test
    fun `fresh host starts empty with blank key`() {
        val h = BlankHost()
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(KIND_NONE, h.state.kind)
        assertEquals("", h.state.messageKey)
    }

    @Test
    fun `valid probe lands ready with ready key`() {
        val h = BlankHost()
        h.dispatch(BlankEvent.Probe(300, 6, 80, 260, 1000L))
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(KIND_NONE, h.state.kind)
        assertEquals("folio.ready", h.state.messageKey)
        assertEquals("规格有效，可进入折页排版", h.state.suggestion)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `zero width routes to full zero kind`() {
        val h = BlankHost()
        h.dispatch(BlankEvent.Probe(0, 6, 80, 260, 1000L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(KIND_FULL_ZERO, h.state.kind)
        assertEquals("folio.blank.full_zero", h.state.messageKey)
        assertEquals("全张宽度为 0，请先录入纸张宽度", h.state.suggestion)
    }

    @Test
    fun `zero folds routes to folds zero kind`() {
        val h = BlankHost()
        h.dispatch(BlankEvent.Probe(300, 0, 80, 260, 1000L))
        assertEquals(KIND_FOLDS_ZERO, h.state.kind)
        assertEquals("folio.blank.folds_zero", h.state.messageKey)
        assertEquals("分折数为 0，请补充分折数量", h.state.suggestion)
    }

    @Test
    fun `reversed body routes to body illegal kind`() {
        val h = BlankHost()
        h.dispatch(BlankEvent.Probe(300, 6, 260, 80, 1000L))
        assertEquals(KIND_BODY_ILLEGAL, h.state.kind)
        assertEquals("folio.blank.body_illegal", h.state.messageKey)
        assertEquals("版心左右界矛盾，请校正版心范围", h.state.suggestion)
    }

    @Test
    fun `zero width wins priority over zero folds`() {
        val h = BlankHost()
        h.dispatch(BlankEvent.Probe(0, 0, 80, 260, 1000L))
        assertEquals(KIND_FULL_ZERO, h.state.kind)
    }

    @Test
    fun `negative coordinate enters failed`() {
        val h = BlankHost()
        h.dispatch(BlankEvent.Probe(-1, 6, 80, 260, 1000L))
        assertEquals(BlankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.failedCount)
        assertEquals(BlankMark.INVALID, h.lastMark)
    }

    @Test
    fun `equal body bounds still count as valid`() {
        val h = BlankHost()
        h.dispatch(BlankEvent.Probe(300, 6, 100, 100, 1000L))
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(KIND_NONE, h.state.kind)
    }

    @Test
    fun `full zero branch increments its own counter`() {
        val h = BlankHost()
        h.dispatch(BlankEvent.Probe(0, 6, 80, 260, 1000L))
        assertEquals(1, h.stats.fullZeroCount)
        assertEquals(0, h.stats.foldsZeroCount)
        assertEquals(0, h.stats.bodyIllegalCount)
    }

    @Test
    fun `folds zero branch increments its own counter`() {
        val h = BlankHost()
        h.dispatch(BlankEvent.Probe(300, 0, 80, 260, 1000L))
        assertEquals(1, h.stats.foldsZeroCount)
    }

    @Test
    fun `body illegal branch increments its own counter`() {
        val h = BlankHost()
        h.dispatch(BlankEvent.Probe(300, 6, 260, 80, 1000L))
        assertEquals(1, h.stats.bodyIllegalCount)
    }

    @Test
    fun `repeated same probe is idempotent`() {
        val h = BlankHost()
        h.dispatch(BlankEvent.Probe(300, 6, 80, 260, 1000L))
        h.dispatch(BlankEvent.Probe(300, 6, 80, 260, 1001L))
        assertEquals(1, h.stats.successCount)
        assertEquals(BlankMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `events after failed are rejected`() {
        val h = BlankHost()
        h.dispatch(BlankEvent.Probe(-1, 6, 80, 260, 1000L))
        h.dispatch(BlankEvent.Probe(300, 6, 80, 260, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BlankMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = BlankHost()
        h.dispatch(BlankEvent.Probe(0, 6, 80, 260, 1000L))
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(BlankMark.RESET, h.lastMark)
    }

    @Test
    fun `probe echoes raw inputs into snapshot`() {
        val h = BlankHost()
        h.dispatch(BlankEvent.Probe(300, 6, 80, 260, 1000L))
        assertEquals(300, h.state.fullW)
        assertEquals(6, h.state.folds)
        assertEquals(80, h.state.bodyL)
        assertEquals(260, h.state.bodyR)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = BlankHost()
        h.dispatch(BlankEvent.Probe(0, 6, 80, 260, 1000L))
        h.dispatch(BlankEvent.Probe(300, 0, 80, 260, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["fullZeroCount"])
        assertEquals(1, snap["foldsZeroCount"])
        val emptySnap = BlankStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `折数零优先版心非法各负坐标进失败`() {
        val foldFirst = BlankHost()
        foldFirst.dispatch(BlankEvent.Probe(300, 0, 260, 80, 1L))
        assertEquals(KIND_FOLDS_ZERO, foldFirst.state.kind)

        val negFolds = BlankHost()
        negFolds.dispatch(BlankEvent.Probe(300, -1, 80, 260, 1L))
        assertEquals(BlankStage.Failed, negFolds.stage)
        val negL = BlankHost()
        negL.dispatch(BlankEvent.Probe(300, 6, -1, 260, 1L))
        assertEquals(BlankStage.Failed, negL.stage)
        val negR = BlankHost()
        negR.dispatch(BlankEvent.Probe(300, 6, 80, -1, 1L))
        assertEquals(BlankStage.Failed, negR.stage)
    }

    @Test
    fun `综合批次分桶计数复位保留统计与时刻回带`() {
        val h = BlankHost()
        h.dispatch(BlankEvent.Probe(300, 6, 80, 260, 1000L))
        h.dispatch(BlankEvent.Probe(0, 6, 80, 260, 1001L))
        h.dispatch(BlankEvent.Probe(300, 0, 80, 260, 1002L))
        h.dispatch(BlankEvent.Probe(300, 6, 260, 80, 1003L))
        h.dispatch(BlankEvent.Probe(300, 6, 80, 260, 1004L))
        h.dispatch(BlankEvent.Probe(-1, 6, 80, 260, 1005L))
        h.dispatch(BlankEvent.Probe(300, 6, 80, 260, 1006L))
        val s = h.stats
        assertEquals(7, s.eventTotal)
        assertEquals(1, s.rejectedCount)
        assertEquals(1, s.failedCount)
        assertEquals(1, s.successCount)
        assertEquals(1, s.fullZeroCount)
        assertEquals(1, s.foldsZeroCount)
        assertEquals(1, s.bodyIllegalCount)
        assertEquals(1006L, s.lastSeenMs)

        h.dispatch(BlankEvent.Reset)
        assertEquals(7, h.stats.eventTotal)
        assertEquals(1, s.fullZeroCount)
        assertEquals(BlankStage.Empty, h.stage)
    }
}
