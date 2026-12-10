package io.legado.app.core.host.foliobind

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 装订规格单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BindHostTest {

    @Test
    fun `fresh host starts empty with zero snapshot`() {
        val h = BindHost()
        assertEquals(BindStage.Empty, h.stage)
        assertEquals(0, h.state.folds)
        assertEquals(0, h.state.quires)
        assertFalse(h.state.needsSewing)
        assertEquals(0, h.state.quireSheets)
        assertEquals(0, h.state.totalPages)
    }

    @Test
    fun `glue with two folds does not need sewing`() {
        val h = BindHost()
        h.dispatch(BindEvent.SetSpec(2, 3, METHOD_GLUE, 1000L))
        assertFalse(h.state.needsSewing)
        assertEquals(6, h.state.quireSheets)
        assertEquals(12, h.state.totalPages)
        assertEquals("胶装", h.state.methodLabel)
    }

    @Test
    fun `three folds glue requires sewing`() {
        val h = BindHost()
        h.dispatch(BindEvent.SetSpec(3, 2, METHOD_GLUE, 1000L))
        assertTrue(h.state.needsSewing)
        assertEquals(6, h.state.quireSheets)
        assertEquals(12, h.state.totalPages)
    }

    @Test
    fun `sew method with two folds still requires sewing`() {
        val h = BindHost()
        h.dispatch(BindEvent.SetSpec(2, 3, METHOD_SEW, 1000L))
        assertTrue(h.state.needsSewing)
        assertEquals("锁线", h.state.methodLabel)
    }

    @Test
    fun `staple with single fold does not need sewing`() {
        val h = BindHost()
        h.dispatch(BindEvent.SetSpec(1, 2, METHOD_STAPLE, 1000L))
        assertFalse(h.state.needsSewing)
        assertEquals("钉装", h.state.methodLabel)
    }

    @Test
    fun `folds above upper limit clamp and degrade`() {
        val h = BindHost()
        h.dispatch(BindEvent.SetSpec(12, 2, METHOD_GLUE, 1000L))
        assertEquals(8, h.state.folds)
        assertEquals(BindStage.Degraded, h.stage)
        assertEquals(BindMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `zero folds lands empty`() {
        val h = BindHost()
        h.dispatch(BindEvent.SetSpec(0, 3, METHOD_GLUE, 1000L))
        assertEquals(BindStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(BindMark.EMPTY, h.lastMark)
    }

    @Test
    fun `zero quires lands empty`() {
        val h = BindHost()
        h.dispatch(BindEvent.SetSpec(3, 0, METHOD_GLUE, 1000L))
        assertEquals(BindStage.Empty, h.stage)
        assertEquals(0, h.state.totalPages)
    }

    @Test
    fun `negative folds enters failed`() {
        val h = BindHost()
        h.dispatch(BindEvent.SetSpec(-1, 3, METHOD_GLUE, 1000L))
        assertEquals(BindStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `unknown method code enters failed`() {
        val h = BindHost()
        h.dispatch(BindEvent.SetSpec(3, 3, 5, 1000L))
        assertEquals(BindStage.Failed, h.stage)
        assertEquals(BindMark.INVALID, h.lastMark)
    }

    @Test
    fun `total pages follows quires times folds times two`() {
        val h = BindHost()
        h.dispatch(BindEvent.SetSpec(3, 4, METHOD_GLUE, 1000L))
        assertEquals(12, h.state.quireSheets)
        assertEquals(24, h.state.totalPages)
    }

    @Test
    fun `two folds glue stays unsewn at boundary`() {
        val h = BindHost()
        h.dispatch(BindEvent.SetSpec(2, 5, METHOD_GLUE, 1000L))
        assertFalse(h.state.needsSewing)
        assertEquals(10, h.state.quireSheets)
        assertEquals(20, h.state.totalPages)
    }

    @Test
    fun `repeated same spec is idempotent`() {
        val h = BindHost()
        h.dispatch(BindEvent.SetSpec(3, 4, METHOD_SEW, 1000L))
        h.dispatch(BindEvent.SetSpec(3, 4, METHOD_SEW, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(BindMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `events after failed are rejected`() {
        val h = BindHost()
        h.dispatch(BindEvent.SetSpec(-1, 3, METHOD_GLUE, 1000L))
        h.dispatch(BindEvent.SetSpec(3, 4, METHOD_GLUE, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BindMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = BindHost()
        h.dispatch(BindEvent.SetSpec(3, 4, METHOD_SEW, 1000L))
        h.dispatch(BindEvent.Reset)
        assertEquals(BindStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(BindMark.RESET, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = BindHost()
        h.dispatch(BindEvent.SetSpec(12, 2, METHOD_GLUE, 1000L))
        h.dispatch(BindEvent.SetSpec(12, 2, METHOD_GLUE, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = BindStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `负帖数负方式码失败钉装合法折数八不夹紧夹紧后回算`() {
        val negQuire = BindHost()
        negQuire.dispatch(BindEvent.SetSpec(3, -1, METHOD_GLUE, 1L))
        assertEquals(BindStage.Failed, negQuire.stage)

        val negMethod = BindHost()
        negMethod.dispatch(BindEvent.SetSpec(3, 2, -1, 1L))
        assertEquals(BindStage.Failed, negMethod.stage)

        val staple = BindHost()
        staple.dispatch(BindEvent.SetSpec(2, 3, METHOD_STAPLE, 1L))
        assertEquals(BindStage.Ready, staple.stage)
        assertEquals("钉装", staple.state.methodLabel)

        val atLimit = BindHost()
        atLimit.dispatch(BindEvent.SetSpec(8, 2, METHOD_GLUE, 1L))
        assertEquals(BindStage.Ready, atLimit.stage)
        assertEquals(0, atLimit.stats.clampedCount)

        val clamped = BindHost()
        clamped.dispatch(BindEvent.SetSpec(12, 2, METHOD_GLUE, 1L))
        assertEquals(16, clamped.state.quireSheets)
        assertEquals(32, clamped.state.totalPages)
    }

    @Test
    fun `综合批次分桶计数复位保留统计与时刻回带`() {
        val h = BindHost()
        h.dispatch(BindEvent.SetSpec(2, 3, METHOD_GLUE, 1000L))
        h.dispatch(BindEvent.SetSpec(3, 2, METHOD_GLUE, 1001L))
        h.dispatch(BindEvent.SetSpec(2, 3, METHOD_GLUE, 1002L))
        h.dispatch(BindEvent.SetSpec(12, 2, METHOD_GLUE, 1003L))
        h.dispatch(BindEvent.SetSpec(0, 3, METHOD_GLUE, 1004L))
        h.dispatch(BindEvent.SetSpec(-1, 3, METHOD_GLUE, 1005L))
        h.dispatch(BindEvent.SetSpec(3, 4, METHOD_GLUE, 1006L))
        val s = h.stats
        assertEquals(7, s.eventTotal)
        assertEquals(1, s.rejectedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.emptyCount)
        // 依生产件 KDoc ⑤：连续相同规格才幂等；第 3 条 (2,3) 紧跟第 2 条 (3,2)，非连续同规格，不计幂等。
        assertEquals(0, s.idempotentCount)
        assertEquals(3, s.successCount)
        assertEquals(1, s.failedCount)
        assertEquals(1006L, s.lastSeenMs)

        h.dispatch(BindEvent.Reset)
        assertEquals(7, h.stats.eventTotal)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(BindStage.Empty, h.stage)
    }
}
