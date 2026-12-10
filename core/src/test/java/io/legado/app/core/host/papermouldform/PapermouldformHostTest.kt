package io.legado.app.core.host.papermouldform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纸模形制纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PapermouldformHostTest {

    private fun host() = PapermouldformHost()

    private fun inspect(h: PapermouldformHost, width: Int, strip: Int, mesh: Int, nowMs: Long = 0L) {
        h.dispatch(MoldEvent.Inspect(widthCm = width, stripCount = strip, meshCount = mesh, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(FormReason.WIDTH_ZERO, h.state.reason)
        assertEquals(MoldStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `normal mold resolves ready`() {
        val h = host()
        inspect(h, 120, 24, 24)
        assertTrue(h.state.resolved)
        assertEquals(2880, h.state.areaCm2)
        assertEquals(500, h.state.drainPerMille)
        assertEquals(500, h.state.retentionPerMille)
        assertEquals(5, h.state.stripGapMm)
        assertEquals(0, h.state.remainderPerMille)
        assertFalse(h.state.lowRetention)
        assertEquals(24, h.state.advisedMesh)
        assertEquals(FormReason.READY, h.state.reason)
        assertEquals("papermouldform-ready", h.state.messageKey)
        assertEquals(FormMark.READY, h.lastMark)
        assertEquals(MoldStage.Ready, h.stage)
    }

    @Test
    fun `drain and retention split by strip mesh share`() {
        val h = host()
        inspect(h, 100, 20, 30)
        assertEquals(2000, h.state.areaCm2)
        assertEquals(400, h.state.drainPerMille)
        assertEquals(600, h.state.retentionPerMille)
        assertEquals(5, h.state.stripGapMm)
        assertEquals(0, h.state.remainderPerMille)
    }

    @Test
    fun `unit inputs are valid`() {
        val h = host()
        inspect(h, 1, 1, 1)
        assertTrue(h.state.resolved)
        assertEquals(1, h.state.areaCm2)
        assertEquals(500, h.state.drainPerMille)
        assertEquals(500, h.state.retentionPerMille)
        assertEquals(1, h.state.stripGapMm)
    }

    @Test
    fun `width zero reports empty`() {
        val h = host()
        inspect(h, 0, 24, 24)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.WIDTH_ZERO, h.state.reason)
        assertEquals("papermouldform-width-zero", h.state.messageKey)
        assertEquals(0, h.state.areaCm2)
        assertEquals(0, h.state.drainPerMille)
        assertEquals(FormMark.WIDTH_ZERO, h.lastMark)
        assertEquals(MoldStage.Empty, h.stage)
        assertEquals(1, h.stats.widthZeroCount)
    }

    @Test
    fun `strip zero reports empty and avoids divide by zero`() {
        val h = host()
        inspect(h, 120, 0, 24)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.STRIP_ZERO, h.state.reason)
        assertEquals("papermouldform-strip-zero", h.state.messageKey)
        assertEquals(0, h.state.stripGapMm)
        assertEquals(FormMark.STRIP_ZERO, h.lastMark)
        assertEquals(MoldStage.Empty, h.stage)
        assertEquals(1, h.stats.stripZeroCount)
    }

    @Test
    fun `mesh zero reports empty`() {
        val h = host()
        inspect(h, 120, 24, 0)
        assertFalse(h.state.resolved)
        assertEquals(FormReason.MESH_ZERO, h.state.reason)
        assertEquals("papermouldform-mesh-zero", h.state.messageKey)
        assertEquals(FormMark.MESH_ZERO, h.lastMark)
        assertEquals(MoldStage.Empty, h.stage)
        assertEquals(1, h.stats.meshZeroCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        inspect(h, -1, 24, 24)
        assertFalse(h.state.resolved)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(MoldStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("papermouldform-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative strip fails`() {
        val h = host()
        inspect(h, 120, -3, 24)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(MoldStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative mesh fails`() {
        val h = host()
        inspect(h, 120, 24, -2)
        assertEquals(FormMark.INVALID, h.lastMark)
        assertEquals(MoldStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `over size returns error code without throwing`() {
        val h = host()
        inspect(h, 20_001, 24, 24)
        assertEquals(FormMark.OVER_SIZE, h.lastMark)
        assertEquals(MoldStage.Failed, h.stage)
        assertEquals(2, h.reasonCode)
        assertEquals(1, h.stats.overSizeCount)
    }

    @Test
    fun `low retention degrades and advises densify`() {
        val h = host()
        inspect(h, 120, 40, 5)
        assertFalse(h.state.resolved)
        assertTrue(h.state.lowRetention)
        assertEquals(111, h.state.retentionPerMille)
        assertEquals(888, h.state.drainPerMille)
        assertEquals(1, h.state.remainderPerMille)
        assertEquals("papermouldform-low-retention", h.state.messageKey)
        assertEquals("papermouldform-advice-densify-mesh", h.state.adviceKey)
        assertEquals(24, h.state.advisedMesh)
        assertEquals(MoldStage.Degraded, h.stage)
        assertEquals(1, h.stats.lowRetentionCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 120, 24, 24)
        h.dispatch(MoldEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(MoldStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 120, 24, 24)
        inspect(h, 100, 20, 30)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `invalid count accumulates`() {
        val h = host()
        inspect(h, -1, 10, 10)
        inspect(h, 10, -1, 10)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `same input yields same result idempotently`() {
        val first = host()
        inspect(first, 120, 24, 24)
        val second = host()
        inspect(second, 120, 24, 24)
        assertEquals(first.state.areaCm2, second.state.areaCm2)
        assertEquals(first.state.drainPerMille, second.state.drainPerMille)
        assertEquals(first.state.retentionPerMille, second.state.retentionPerMille)
        assertEquals(first.state.stripGapMm, second.state.stripGapMm)
    }

    @Test
    fun `remainder is never negative`() {
        val h = host()
        inspect(h, 120, 37, 11)
        assertTrue(h.state.remainderPerMille >= 0)
        assertTrue(h.state.drainPerMille + h.state.retentionPerMille <= 1000)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 120, 24, 24)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["overSizeCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
    }

    @Test
    fun `ready clears hint and reason code`() {
        val h = host()
        inspect(h, 120, 24, 24)
        assertEquals("", h.lastHint)
        assertEquals(0, h.reasonCode)
        assertEquals("papermouldform-advice-none", h.state.adviceKey)
    }

    @Test
    fun `over size strip and mesh and reset clears`() {
        val stripOver = host()
        inspect(stripOver, 120, 20_001, 24)
        assertEquals(FormMark.OVER_SIZE, stripOver.lastMark)
        assertEquals(2, stripOver.reasonCode)

        val meshOver = host()
        inspect(meshOver, 120, 24, 20_001)
        assertEquals(FormMark.OVER_SIZE, meshOver.lastMark)
        assertEquals(2, meshOver.reasonCode)

        meshOver.dispatch(MoldEvent.Reset)
        assertEquals(FormMark.READY, meshOver.lastMark)
        assertEquals("", meshOver.lastHint)
        assertEquals(0, meshOver.reasonCode)
    }
}
