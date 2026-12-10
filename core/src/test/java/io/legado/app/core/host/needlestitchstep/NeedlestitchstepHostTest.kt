package io.legado.app.core.host.needlestitchstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 运针分阶纯 JVM 单测：五阶四边界逐条落位，边界等值归属写死断言。
 */
class NeedlestitchstepHostTest {

    private fun host() = NeedlestitchstepHost()

    private fun classify(h: NeedlestitchstepHost, spacing: Double, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Classify(spacingMm = spacing, nowMs = nowMs))
    }

    @Test
    fun `initial state failed and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `dense spacing under first boundary lands on hooping`() {
        val h = host()
        classify(h, 0.5)
        assertTrue(h.state.resolved)
        assertEquals(0, h.state.stageIndex)
        assertEquals("上绷", h.state.stageName)
        assertFalse(h.state.boundaryHit)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `boundary one exactly belongs to hooping lower stage`() {
        val h = host()
        classify(h, 1.0)
        assertEquals(0, h.state.stageIndex)
        assertEquals("上绷", h.state.stageName)
        assertTrue(h.state.boundaryHit)
        assertTrue(h.state.boundaryLabel.startsWith("needlestitchstep-boundary-"))
    }

    @Test
    fun `between first and second boundary lands on starting stitch`() {
        val h = host()
        classify(h, 1.5)
        assertEquals(1, h.state.stageIndex)
        assertEquals("起针", h.state.stageName)
        assertFalse(h.state.boundaryHit)
    }

    @Test
    fun `boundary two exactly belongs to starting stitch lower stage`() {
        val h = host()
        classify(h, 2.0)
        assertEquals(1, h.state.stageIndex)
        assertEquals("起针", h.state.stageName)
        assertTrue(h.state.boundaryHit)
    }

    @Test
    fun `between second and third boundary lands on satin stitch`() {
        val h = host()
        classify(h, 2.5)
        assertEquals(2, h.state.stageIndex)
        assertEquals("平针", h.state.stageName)
    }

    @Test
    fun `boundary three exactly belongs to satin stitch lower stage`() {
        val h = host()
        classify(h, 3.5)
        assertEquals(2, h.state.stageIndex)
        assertEquals("平针", h.state.stageName)
        assertTrue(h.state.boundaryHit)
    }

    @Test
    fun `between third and fourth boundary lands on gold couching`() {
        val h = host()
        classify(h, 4.0)
        assertEquals(3, h.state.stageIndex)
        assertEquals("盘金", h.state.stageName)
    }

    @Test
    fun `boundary four exactly belongs to gold couching lower stage`() {
        val h = host()
        classify(h, 5.0)
        assertEquals(3, h.state.stageIndex)
        assertEquals("盘金", h.state.stageName)
        assertTrue(h.state.boundaryHit)
    }

    @Test
    fun `above fourth boundary lands on finishing stitch`() {
        val h = host()
        classify(h, 6.0)
        assertEquals(4, h.state.stageIndex)
        assertEquals("收针", h.state.stageName)
        assertFalse(h.state.boundaryHit)
    }

    @Test
    fun `just above fourth boundary finishes`() {
        val h = host()
        classify(h, 5.001)
        assertEquals(4, h.state.stageIndex)
        assertEquals("收针", h.state.stageName)
    }

    @Test
    fun `zero spacing lands on hooping`() {
        val h = host()
        classify(h, 0.0)
        assertEquals(0, h.state.stageIndex)
        assertEquals("上绷", h.state.stageName)
    }

    @Test
    fun `nan spacing reports nan input`() {
        val h = host()
        classify(h, Double.NaN)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.NAN_INPUT, h.state.reason)
        assertEquals(2, h.reasonCode)
        assertEquals(StepMark.NAN_INPUT, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.stats.nanCount)
    }

    @Test
    fun `negative spacing reports invalid`() {
        val h = host()
        classify(h, -0.5)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.INVALID, h.state.reason)
        assertEquals(1, h.reasonCode)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `same spacing twice yields identical stage`() {
        val h = host()
        classify(h, 3.0)
        val first = h.state.copy()
        classify(h, 3.0)
        assertEquals(first.stageIndex, h.state.stageIndex)
        assertEquals(first.stageName, h.state.stageName)
        assertEquals(2, h.stats.readyCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        classify(h, 3.0)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `per stage counters accumulate separately`() {
        val h = host()
        classify(h, 0.5)
        classify(h, 1.5)
        classify(h, 2.5)
        classify(h, 4.0)
        classify(h, 6.0)
        assertEquals(1, h.stats.stage0Count)
        assertEquals(1, h.stats.stage1Count)
        assertEquals(1, h.stats.stage2Count)
        assertEquals(1, h.stats.stage3Count)
        assertEquals(1, h.stats.stage4Count)
    }

    @Test
    fun `meta of stage carries range and note`() {
        val h = host()
        val meta = h.metaOf(2)
        assertEquals(2, meta.index)
        assertEquals("平针", meta.name)
        assertEquals(2.0, meta.lowerBoundMm, 1e-9)
        assertEquals(3.5, meta.upperBoundMm, 1e-9)
        assertTrue(meta.note.isNotBlank())
    }

    @Test
    fun `summarize batches counts stages and skips invalid`() {
        val h = host()
        val summary = h.summarize(listOf(0.5, 1.5, 2.5, 4.0, 6.0, Double.NaN, -1.0))
        assertEquals(1, summary[0])
        assertEquals(1, summary[1])
        assertEquals(1, summary[2])
        assertEquals(1, summary[3])
        assertEquals(1, summary[4])
        assertFalse(summary.containsKey(-1))
    }

    @Test
    fun `range label finishing stage renders above and counts match`() {
        val h = host()
        // 依主件 STAGE_META：收针阶下界为第四道边界 5.0，文案「5.0 以上」。
        assertEquals("5.0 以上", h.rangeLabel(4))
        assertEquals(5, h.stageCount())
        assertEquals(4, h.boundaryCount())
        assertEquals(2.0, h.boundaryValue(1), 1e-9)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        classify(h, 3.5)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(1, snap["boundaryHitCount"])
        assertEquals(1, snap["stage2Count"])
        assertEquals(0, snap["stage4Count"])
    }

    @Test
    fun `infinite spacing reports nan input`() {
        val h = host()
        classify(h, Double.POSITIVE_INFINITY)
        assertEquals(StepReason.NAN_INPUT, h.state.reason)
        assertEquals(1, h.stats.nanCount)
    }

    @Test
    fun `meta out of range falls back to first stage`() {
        val h = host()
        assertEquals(0, h.metaOf(99).index)
        assertEquals("上绷", h.stageNameOf(99))
    }

    @Test
    fun `boundary spacing guard and empty batch summary`() {
        val h = host()
        assertTrue(h.isBoundarySpacing(1.0))
        assertFalse(h.isBoundarySpacing(1.5))
        assertFalse(h.isBoundarySpacing(-1.0))
        assertTrue(h.summarize(emptyList()).isEmpty())
        assertEquals(4, h.boundaryLabels().size)
    }
}
