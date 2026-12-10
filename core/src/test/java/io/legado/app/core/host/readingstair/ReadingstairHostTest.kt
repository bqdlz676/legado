package io.legado.app.core.host.readingstair

import io.legado.app.core.host.readingstair.ReadingstairEvent
import io.legado.app.core.host.readingstair.ReadingstairHost
import io.legado.app.core.host.readingstair.ReadingstairMark
import io.legado.app.core.host.readingstair.ReadingstairStage
import io.legado.app.core.host.readingstair.ReadingstairStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读阶梯状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingstairHostTest {

    @Test
    fun `fresh host starts empty with zero comfort and no steep`() {
        val h = ReadingstairHost()
        assertEquals(ReadingstairStage.Empty, h.stage)
        assertEquals(0f, h.state.comfort, 1e-4f)
        assertFalse(h.state.steep)
    }

    @Test
    fun `set riser seeds condition and leaves host non empty`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(170f))
        assertTrue(h.stage != ReadingstairStage.Empty)
        assertEquals(170f, h.state.spec.riserMm, 1e-4f)
    }

    @Test
    fun `ideal riser and full tread reach max comfort without steep`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(170f))
        h.dispatch(ReadingstairEvent.SetTread(400f))
        // (1−0)×0.5 + 400/400×0.5 = 0.5 + 0.5 = 1.0，不判陡危。
        assertEquals(1f, h.state.comfort, 1e-3f)
        assertFalse(h.state.steep)
        assertEquals(ReadingstairStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `riser below one twenty clamps to one twenty and counts clamped`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(100f))
        assertEquals(120f, h.state.spec.riserMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingstairMark.CLAMPED, h.lastMark)
        assertEquals(ReadingstairStage.Degraded, h.stage)
    }

    @Test
    fun `riser above two twenty clamps to two twenty`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(240f))
        assertEquals(220f, h.state.spec.riserMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tread below two hundred clamps to two hundred`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(170f))
        h.dispatch(ReadingstairEvent.SetTread(150f))
        assertEquals(200f, h.state.spec.treadMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingstairMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `tread above four hundred clamps to four hundred`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(170f))
        h.dispatch(ReadingstairEvent.SetTread(450f))
        assertEquals(400f, h.state.spec.treadMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `high riser steeps and counts steep`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(150f))
        h.dispatch(ReadingstairEvent.SetTread(300f))
        h.dispatch(ReadingstairEvent.SetRiser(201f))
        assertTrue(h.state.steep)
        assertEquals(1, h.stats.steepCount)
        assertEquals(ReadingstairMark.STEEP, h.lastMark)
        assertEquals(ReadingstairStage.Degraded, h.stage)
    }

    @Test
    fun `riser exactly two hundred does not steep`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(200f))
        h.dispatch(ReadingstairEvent.SetTread(300f))
        // 踏步高严格大于 200mm 才陡危，闸门等号不成立。
        assertFalse(h.state.steep)
        assertEquals(0, h.stats.steepCount)
    }

    @Test
    fun `repeating same riser and tread is idempotent`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(170f))
        h.dispatch(ReadingstairEvent.SetTread(300f))
        h.dispatch(ReadingstairEvent.SetRiser(170f))
        h.dispatch(ReadingstairEvent.SetTread(300f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(ReadingstairMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `changed riser is not idempotent`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(170f))
        h.dispatch(ReadingstairEvent.SetTread(300f))
        h.dispatch(ReadingstairEvent.SetRiser(180f))
        assertEquals(0, h.stats.idempotentCount)
        assertEquals(3, h.stats.successCount)
    }

    @Test
    fun `tread before riser is rejected and stays empty`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetTread(300f))
        assertEquals(ReadingstairStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingstairMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite riser enters failed and later events are rejected`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(170f))
        h.dispatch(ReadingstairEvent.SetRiser(Float.NaN))
        assertEquals(ReadingstairStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingstairEvent.SetRiser(180f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingstairMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite tread enters failed`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(170f))
        h.dispatch(ReadingstairEvent.SetTread(Float.POSITIVE_INFINITY))
        assertEquals(ReadingstairStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(170f))
        h.dispatch(ReadingstairEvent.SetTread(400f))
        h.dispatch(ReadingstairEvent.Reset)
        assertEquals(ReadingstairStage.Empty, h.stage)
        assertEquals(0f, h.state.comfort, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(100f))
        h.dispatch(ReadingstairEvent.SetRiser(170f))
        assertEquals(ReadingstairStage.Degraded, h.stage)
    }

    @Test
    fun `riser and tread at boundaries do not clamp`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(120f))
        h.dispatch(ReadingstairEvent.SetTread(200f))
        h.dispatch(ReadingstairEvent.SetRiser(220f))
        h.dispatch(ReadingstairEvent.SetTread(400f))
        assertEquals(0, h.stats.clampedCount)
        assertEquals(220f, h.state.spec.riserMm, 1e-4f)
    }

    @Test
    fun `comfort at opposite extremes stays within band`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(120f))
        h.dispatch(ReadingstairEvent.SetTread(200f))
        // (1−50/220)×0.5 + 200/400×0.5 ≈ 0.6364，不越 [0,1]。
        assertEquals(0.6364f, h.state.comfort, 1e-3f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(100f))
        h.dispatch(ReadingstairEvent.SetTread(300f))
        h.dispatch(ReadingstairEvent.SetTread(300f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingstairStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设踏步高 + 设踏面深两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(170f))
        h.dispatch(ReadingstairEvent.SetTread(300f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设理想踏步高 170、踏面深未设取 200，舒适 = (1−0)×0.5 + 200/400×0.5 = 0.75；踏面未设前不判陡危。
    @Test
    fun `riser only blends minimum tread part`() {
        val h = ReadingstairHost()
        h.dispatch(ReadingstairEvent.SetRiser(170f))
        assertEquals(0.75f, h.state.comfort, 1e-4f)
        assertFalse(h.state.steep)
    }
}
