package io.legado.app.core.host.syrupcook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 糖煮分阶纯 JVM 单测：逐条对照派单判据，边界归属写死归低阶，断言均为具体值。
 */
class SyrupCookHostTest {

    private fun host() = SyrupCookHost()

    private fun classify(h: SyrupCookHost, brix: Double) {
        h.dispatch(CookEvent.Classify(brix = brix, nowMs = 0L))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.classified)
        assertEquals(CookStageHost.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `low brix selects fruit stage`() {
        val h = host()
        classify(h, 10.0)
        assertTrue(h.state.classified)
        assertEquals(CookStage.SELECT, h.state.stage)
        assertEquals(1, h.state.stageOrder)
        assertEquals("选果", h.state.stageLabel)
        assertEquals(2, h.state.nextOrder)
        assertEquals("削皮", h.state.nextLabel)
        assertTrue(h.state.stageAdvice.isNotEmpty())
        assertEquals(1, h.stats.selectCount)
    }

    @Test
    fun `boundary fifteen belongs to low order select`() {
        val h = host()
        classify(h, 15.0)
        assertEquals(CookStage.SELECT, h.state.stage)
        assertTrue(h.state.onBoundary)
        assertEquals(0.0, h.state.lowerBound, 1e-9)
        assertEquals(15.0, h.state.upperBound, 1e-9)
        assertTrue(h.state.boundaryNote.contains("归低阶"))
    }

    @Test
    fun `just above fifteen moves to peel`() {
        val h = host()
        classify(h, 15.1)
        assertEquals(CookStage.PEEL, h.state.stage)
        assertFalse(h.state.onBoundary)
    }

    @Test
    fun `boundary thirty belongs to peel`() {
        val h = host()
        classify(h, 30.0)
        assertEquals(CookStage.PEEL, h.state.stage)
        assertTrue(h.state.onBoundary)
        assertEquals(2, h.state.stageOrder)
    }

    @Test
    fun `just above thirty moves to macerate`() {
        val h = host()
        classify(h, 30.1)
        assertEquals(CookStage.MACERATE, h.state.stage)
    }

    @Test
    fun `boundary forty five belongs to macerate`() {
        val h = host()
        classify(h, 45.0)
        assertEquals(CookStage.MACERATE, h.state.stage)
        assertTrue(h.state.onBoundary)
        assertEquals(3, h.state.stageOrder)
    }

    @Test
    fun `just above forty five moves to boil`() {
        val h = host()
        classify(h, 45.1)
        assertEquals(CookStage.BOIL, h.state.stage)
    }

    @Test
    fun `boundary sixty belongs to boil`() {
        val h = host()
        classify(h, 60.0)
        assertEquals(CookStage.BOIL, h.state.stage)
        assertTrue(h.state.onBoundary)
        assertEquals(4, h.state.stageOrder)
    }

    @Test
    fun `just above sixty moves to dry`() {
        val h = host()
        classify(h, 60.1)
        assertEquals(CookStage.DRY, h.state.stage)
        assertEquals(5, h.state.stageOrder)
    }

    @Test
    fun `brix one hundred lands dry`() {
        val h = host()
        classify(h, 100.0)
        assertEquals(CookStage.DRY, h.state.stage)
        assertEquals(0, h.state.nextOrder)
        assertEquals("出缸", h.state.nextLabel)
        assertEquals(1, h.stats.dryCount)
    }

    @Test
    fun `negative brix out of range`() {
        val h = host()
        classify(h, -1.0)
        assertFalse(h.state.classified)
        assertEquals(CookReason.B_OUT_OF_RANGE, h.state.reason)
        assertEquals(CookMark.OUT_OF_RANGE, h.lastMark)
        assertEquals(CookStageHost.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `brix above one hundred out of range`() {
        val h = host()
        classify(h, 101.0)
        assertEquals(CookReason.B_OUT_OF_RANGE, h.state.reason)
        assertEquals(CookStageHost.Failed, h.stage)
    }

    // 紧邻量程上界外第一值：100.01 > BRIX_MAX=100.0，越出闭区间，归越界 Failed。
    @Test
    fun `just above one hundred out of range`() {
        val h = host()
        classify(h, 100.01)
        assertFalse(h.state.classified)
        assertEquals(CookReason.B_OUT_OF_RANGE, h.state.reason)
        assertEquals(CookStageHost.Failed, h.stage)
    }

    // 紧邻量程下界外第一值：-0.01 < BRIX_MIN=0.0，越出闭区间，归越界 Failed。
    @Test
    fun `just below zero out of range`() {
        val h = host()
        classify(h, -0.01)
        assertFalse(h.state.classified)
        assertEquals(CookReason.B_OUT_OF_RANGE, h.state.reason)
        assertEquals(CookStageHost.Failed, h.stage)
    }

    @Test
    fun `nan brix attributed separately`() {
        val h = host()
        classify(h, Double.NaN)
        assertFalse(h.state.classified)
        assertEquals(CookReason.B_NAN, h.state.reason)
        assertEquals(CookMark.NAN, h.lastMark)
        assertEquals(CookStageHost.Failed, h.stage)
        assertEquals(2, h.reasonCode)
        assertEquals(1, h.stats.nanCount)
    }

    @Test
    fun `infinite brix attributed as nan`() {
        val h = host()
        classify(h, Double.POSITIVE_INFINITY)
        assertEquals(CookReason.B_NAN, h.state.reason)
        assertEquals(1, h.stats.nanCount)
    }

    @Test
    fun `classify twice with same brix is idempotent`() {
        val h = host()
        classify(h, 40.0)
        val first = h.state
        classify(h, 40.0)
        val second = h.state
        assertEquals(first, second)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.classifiedCount)
    }

    @Test
    fun `stage counters accumulate across batches`() {
        val h = host()
        classify(h, 10.0)
        classify(h, 20.0)
        classify(h, 50.0)
        assertEquals(1, h.stats.selectCount)
        assertEquals(1, h.stats.peelCount)
        assertEquals(1, h.stats.boilCount)
        assertEquals(0, h.stats.macerateCount)
        assertEquals(0, h.stats.dryCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        classify(h, 20.0)
        h.dispatch(CookEvent.Reset)
        assertFalse(h.state.classified)
        assertEquals("", h.state.messageKey)
        assertEquals(CookStageHost.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.classifiedCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        classify(h, 15.0)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["classifiedCount"])
        assertEquals(1, snap["boundaryCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["nanCount"])
    }

    @Test
    fun `zero brix selects fruit boundary`() {
        val h = host()
        classify(h, 0.0)
        assertEquals(CookStage.SELECT, h.state.stage)
        assertFalse(h.state.onBoundary)
    }
}
