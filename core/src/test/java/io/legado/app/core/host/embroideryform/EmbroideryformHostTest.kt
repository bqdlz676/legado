package io.legado.app.core.host.embroideryform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绣地形制纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class EmbroideryformHostTest {

    private fun host() = EmbroideryformHost()

    private fun inspect(
        h: EmbroideryformHost,
        width: Double,
        height: Double,
        spacing: Double,
        thread: Double,
        nowMs: Long = 0L,
    ) {
        h.dispatch(FormEvent.Inspect(widthMm = width, heightMm = height, spacingMm = spacing, threadMm = thread, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        // 全新宿主未驱动任何 Inspect，空结论工厂默认 reason=INVALID（EmbroideryformHost:18,196）
        assertEquals(FormReason.INVALID, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `normal dimensions resolve ready`() {
        val h = host()
        inspect(h, 100.0, 80.0, 5.0, 0.2)
        assertTrue(h.state.resolved)
        assertEquals(8000.0, h.state.areaMm2, 1e-9)
        assertEquals(21L, h.state.cols)
        assertEquals(17L, h.state.rows)
        assertEquals(357L, h.state.stitchCount)
        assertEquals(1856.4, h.state.threadLengthMm, 1e-9)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("embroideryform-ready", h.state.messageKey)
        assertEquals("embroideryform-advice-none", h.state.adviceKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(FormStage.Ready, h.stage)
    }

    @Test
    fun `exact spacing lands on whole grid plus anchor`() {
        val h = host()
        inspect(h, 10.0, 6.0, 2.0, 0.1)
        assertEquals(60.0, h.state.areaMm2, 1e-9)
        assertEquals(6L, h.state.cols)
        assertEquals(4L, h.state.rows)
        assertEquals(24L, h.state.stitchCount)
        assertEquals(50.4, h.state.threadLengthMm, 1e-9)
    }

    @Test
    fun `ground smaller than one spacing keeps two anchor stitches`() {
        val h = host()
        inspect(h, 0.5, 0.5, 2.0, 0.1)
        assertEquals(1L, h.state.cols)
        assertEquals(1L, h.state.rows)
        assertEquals(1L, h.state.stitchCount)
    }

    @Test
    fun `zero width reports ground zero`() {
        val h = host()
        inspect(h, 0.0, 80.0, 5.0, 0.2)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.GROUND_ZERO, h.state.reason)
        assertEquals("embroideryform-ground-zero", h.state.messageKey)
        assertEquals("embroideryform-advice-set-ground", h.state.adviceKey)
        assertEquals(0L, h.state.stitchCount)
        assertEquals(0.0, h.state.threadLengthMm, 1e-9)
        assertEquals(FormMark.GROUND_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `zero height reports ground zero`() {
        val h = host()
        inspect(h, 100.0, 0.0, 5.0, 0.2)
        assertEquals(FormReason.GROUND_ZERO, h.state.reason)
        assertEquals(FormMark.GROUND_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(1, h.stats.groundZeroCount)
    }

    @Test
    fun `zero spacing reports empty without divide by zero`() {
        val h = host()
        inspect(h, 100.0, 80.0, 0.0, 0.2)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.SPACING_ZERO, h.state.reason)
        assertEquals("embroideryform-spacing-zero", h.state.messageKey)
        assertEquals("embroideryform-advice-set-spacing", h.state.adviceKey)
        assertEquals(2, h.reasonCode)
        assertEquals(FormMark.SPACING_ZERO, h.lastMark)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(1, h.stats.spacingZeroCount)
    }

    @Test
    fun `negative spacing lands on spacing zero branch`() {
        val h = host()
        inspect(h, 100.0, 80.0, -1.0, 0.2)
        assertEquals(FormReason.SPACING_ZERO, h.state.reason)
        assertEquals(FormStage.Empty, h.stage)
    }

    @Test
    fun `zero thread reports thread invalid`() {
        val h = host()
        inspect(h, 100.0, 80.0, 5.0, 0.0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.THREAD_INVALID, h.state.reason)
        assertEquals("embroideryform-thread-invalid", h.state.messageKey)
        assertEquals("embroideryform-advice-set-thread", h.state.adviceKey)
        assertEquals(1, h.reasonCode)
        assertEquals(FormMark.THREAD_INVALID, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.stats.threadInvalidCount)
    }

    @Test
    fun `negative thread reports thread invalid`() {
        val h = host()
        inspect(h, 100.0, 80.0, 5.0, -0.3)
        assertEquals(FormReason.THREAD_INVALID, h.state.reason)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `nan width reports nan input`() {
        val h = host()
        inspect(h, Double.NaN, 80.0, 5.0, 0.2)
        assertEquals(FormReason.NAN_INPUT, h.state.reason)
        assertEquals(3, h.reasonCode)
        assertEquals(FormMark.NAN_INPUT, h.lastMark)
        assertEquals(FormStage.Failed, h.stage)
        assertEquals(1, h.stats.nanCount)
    }

    @Test
    fun `infinite height reports nan input`() {
        val h = host()
        inspect(h, 100.0, Double.POSITIVE_INFINITY, 5.0, 0.2)
        assertEquals(FormReason.NAN_INPUT, h.state.reason)
        assertEquals(FormStage.Failed, h.stage)
    }

    @Test
    fun `large dimensions do not overflow`() {
        val h = host()
        inspect(h, 100000.0, 100000.0, 10.0, 1.0)
        assertTrue(h.state.resolved)
        assertEquals(10001L, h.state.cols)
        assertEquals(10001L, h.state.rows)
        assertEquals(100020001L, h.state.stitchCount)
        assertEquals(1100220011.0, h.state.threadLengthMm, 1e-3)
    }

    @Test
    fun `same input twice yields identical conclusion`() {
        val h = host()
        inspect(h, 60.0, 40.0, 4.0, 0.15)
        val first = h.state.copy()
        inspect(h, 60.0, 40.0, 4.0, 0.15)
        assertEquals(first.areaMm2, h.state.areaMm2, 1e-9)
        assertEquals(first.stitchCount, h.state.stitchCount)
        assertEquals(first.threadLengthMm, h.state.threadLengthMm, 1e-9)
        assertEquals(2, h.stats.readyCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 100.0, 80.0, 5.0, 0.2)
        h.dispatch(FormEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(FormStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `invalid count accumulates across events`() {
        val h = host()
        inspect(h, -1.0, 80.0, 5.0, 0.2)
        inspect(h, 100.0, -5.0, 5.0, 0.2)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 100.0, 80.0, 5.0, 0.2)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(8000.0, snap["totalAreaMm2"] as Double, 1e-9)
        assertEquals(357L, snap["totalStitchCount"] as Long)
    }

    @Test
    fun `逐分支计数器累计到对应桶`() {
        val h = host()
        inspect(h, 100.0, 80.0, 5.0, 0.2)
        inspect(h, 0.0, 80.0, 5.0, 0.2)
        inspect(h, 100.0, 80.0, 0.0, 0.2)
        inspect(h, 100.0, 80.0, 5.0, 0.0)
        inspect(h, Double.NaN, 80.0, 5.0, 0.2)
        assertEquals(5, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(1, h.stats.groundZeroCount)
        assertEquals(1, h.stats.spacingZeroCount)
        assertEquals(1, h.stats.threadInvalidCount)
        assertEquals(1, h.stats.nanCount)
    }

    @Test
    fun `快照键集合完整且线长合计只累加 ready`() {
        val h = host()
        inspect(h, 100.0, 80.0, 5.0, 0.2)
        inspect(h, 0.0, 80.0, 5.0, 0.2)
        val snap = h.stats.snapshot()
        assertEquals(11, snap.size)
        assertEquals(1856.4, snap["totalThreadLengthMm"] as Double, 1e-9)
        assertEquals(357L, snap["totalStitchCount"] as Long)
    }
}
