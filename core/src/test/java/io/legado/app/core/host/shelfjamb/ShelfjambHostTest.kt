package io.legado.app.core.host.shelfjamb

import io.legado.app.core.host.shelfjamb.ShelfjambEvent
import io.legado.app.core.host.shelfjamb.ShelfjambHost
import io.legado.app.core.host.shelfjamb.ShelfjambMark
import io.legado.app.core.host.shelfjamb.ShelfjambStage
import io.legado.app.core.host.shelfjamb.ShelfjambStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架侧柱状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfjambHostTest {

    @Test
    fun `fresh host is empty with zero redundancy`() {
        val h = ShelfjambHost()
        assertEquals(ShelfjambStage.Empty, h.stage)
        assertEquals(0f, h.state.redundancy, 1e-6f)
        assertFalse(h.state.brittle)
    }

    @Test
    fun `set width lands ready with stored width`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(80f))
        assertEquals(ShelfjambStage.Ready, h.stage)
        assertEquals(80f, h.state.spec.jambWidthMm, 1e-6f)
    }

    @Test
    fun `depth before width is rejected`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetDepth(60f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfjambMark.REJECTED, h.lastMark)
        assertEquals(ShelfjambStage.Empty, h.stage)
    }

    @Test
    fun `width below lower bound clamps to forty`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(10f))
        assertEquals(40f, h.state.spec.jambWidthMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfjambMark.CLAMPED, h.lastMark)
        assertEquals(ShelfjambStage.Degraded, h.stage)
    }

    @Test
    fun `width above upper bound clamps to one sixty`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(200f))
        assertEquals(160f, h.state.spec.jambWidthMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth below lower bound clamps to twenty`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(80f))
        h.dispatch(ShelfjambEvent.SetDepth(5f))
        assertEquals(20f, h.state.spec.embedDepthMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfjambMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `depth above upper bound clamps to one twenty`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(80f))
        h.dispatch(ShelfjambEvent.SetDepth(150f))
        assertEquals(120f, h.state.spec.embedDepthMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `width below sixty flags brittle`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(50f))
        assertTrue(h.state.brittle)
        assertEquals(1, h.stats.brittleCount)
        assertEquals(ShelfjambMark.BRITTLE, h.lastMark)
        assertEquals(ShelfjambStage.Degraded, h.stage)
    }

    @Test
    fun `width at sixty does not brittle`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(60f))
        assertFalse(h.state.brittle)
        assertEquals(0, h.stats.brittleCount)
        assertEquals(ShelfjambStage.Ready, h.stage)
    }

    @Test
    fun `redundancy formula matches manual value`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(80f))
        h.dispatch(ShelfjambEvent.SetDepth(60f))
        assertEquals(0.5f, h.state.redundancy, 1e-6f)
    }

    @Test
    fun `same width and depth repeated is idempotent`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(80f))
        h.dispatch(ShelfjambEvent.SetDepth(60f))
        h.dispatch(ShelfjambEvent.SetWidth(80f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfjambMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `non finite width fails to failed`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(Float.NaN))
        assertEquals(ShelfjambStage.Failed, h.stage)
        assertEquals(ShelfjambMark.INVALID, h.lastMark)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `non finite depth fails to failed`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(80f))
        h.dispatch(ShelfjambEvent.SetDepth(Float.POSITIVE_INFINITY))
        assertEquals(ShelfjambStage.Failed, h.stage)
        assertEquals(ShelfjambMark.INVALID, h.lastMark)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `after failed later events are rejected`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(Float.NaN))
        h.dispatch(ShelfjambEvent.SetWidth(80f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfjambMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset clears state but keeps accumulated stats`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(80f))
        h.dispatch(ShelfjambEvent.SetDepth(60f))
        h.dispatch(ShelfjambEvent.Reset)
        assertEquals(ShelfjambStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.jambWidthMm, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(80f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = ShelfjambStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `depth event does not double count brittle`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(50f))
        h.dispatch(ShelfjambEvent.SetDepth(60f))
        assertTrue(h.state.brittle)
        assertEquals(1, h.stats.brittleCount)
    }

    // 主路径：柱宽等于下限 40mm 不钳制，回读柱宽与 clamped 计数，不臆断偏薄标记方向。
    @Test
    fun `width equal lower bound clamps neither`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(40f))
        assertEquals(40f, h.state.spec.jambWidthMm, 1e-6f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：嵌入深等于上限 120mm 不钳制，不计 clamped。
    @Test
    fun `depth equal upper bound clamps neither`() {
        val h = ShelfjambHost()
        h.dispatch(ShelfjambEvent.SetWidth(80f))
        h.dispatch(ShelfjambEvent.SetDepth(120f))
        assertEquals(120f, h.state.spec.embedDepthMm, 1e-6f)
        assertEquals(0, h.stats.clampedCount)
    }
}
