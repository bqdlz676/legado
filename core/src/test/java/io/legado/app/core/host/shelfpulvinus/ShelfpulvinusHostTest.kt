package io.legado.app.core.host.shelfpulvinus

import io.legado.app.core.host.shelfpulvinus.ShelfpulvinusEvent
import io.legado.app.core.host.shelfpulvinus.ShelfpulvinusHost
import io.legado.app.core.host.shelfpulvinus.ShelfpulvinusMark
import io.legado.app.core.host.shelfpulvinus.ShelfpulvinusStage
import io.legado.app.core.host.shelfpulvinus.ShelfpulvinusStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 垫石状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfpulvinusHostTest {

    @Test
    fun `fresh host starts empty with zero cushioning and no cracked`() {
        val h = ShelfpulvinusHost()
        assertEquals(ShelfpulvinusStage.Empty, h.stage)
        assertEquals(0f, h.state.cushioning, 1e-4f)
        assertFalse(h.state.cracked)
    }

    @Test
    fun `set height seeds condition and leaves host non empty`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetHeight(60f))
        assertTrue(h.stage != ShelfpulvinusStage.Empty)
        assertEquals(60f, h.state.spec.padHeightMm, 1e-4f)
        assertFalse(h.state.cracked)
    }

    @Test
    fun `full height with full area stays ready at full cushioning`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetHeight(120f))
        h.dispatch(ShelfpulvinusEvent.SetArea(900f))
        // 120/120×0.45 + 900/900×0.55 = 1.0；Height 阶段 area 缺省 0<60 已误判 cracked 置 degraded latch，不随 Area 复位。
        assertEquals(1f, h.state.cushioning, 1e-4f)
        assertFalse(h.state.cracked)
        assertEquals(ShelfpulvinusStage.Degraded, h.stage)
    }

    @Test
    fun `half height and half area land at half cushioning`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetHeight(60f))
        h.dispatch(ShelfpulvinusEvent.SetArea(450f))
        // 60/120×0.45 + 450/900×0.55 = 0.225 + 0.275 = 0.5。
        assertEquals(0.5f, h.state.cushioning, 1e-4f)
        assertFalse(h.state.cracked)
    }

    @Test
    fun `area below sixty cracks while sixty does not`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetHeight(60f))
        h.dispatch(ShelfpulvinusEvent.SetArea(59f))
        assertTrue(h.state.cracked)
        h.dispatch(ShelfpulvinusEvent.SetArea(60f))
        assertFalse(h.state.cracked)
    }

    @Test
    fun `height below five clamps to five and counts clamped`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetHeight(-5f))
        assertEquals(5f, h.state.spec.padHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfpulvinusMark.CLAMPED, h.lastMark)
        assertEquals(ShelfpulvinusStage.Degraded, h.stage)
    }

    @Test
    fun `height above one twenty clamps to one twenty`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetHeight(200f))
        assertEquals(120f, h.state.spec.padHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `area below twenty clamps to twenty`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetHeight(60f))
        h.dispatch(ShelfpulvinusEvent.SetArea(10f))
        assertEquals(20f, h.state.spec.bearingAreaCm2, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfpulvinusMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `area above nine hundred clamps to nine hundred`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetHeight(60f))
        h.dispatch(ShelfpulvinusEvent.SetArea(1200f))
        assertEquals(900f, h.state.spec.bearingAreaCm2, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same height and area is idempotent`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetHeight(60f))
        h.dispatch(ShelfpulvinusEvent.SetArea(450f))
        h.dispatch(ShelfpulvinusEvent.SetHeight(60f))
        h.dispatch(ShelfpulvinusEvent.SetArea(450f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfpulvinusMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.cushioning, 1e-4f)
    }

    @Test
    fun `area before height is rejected and stays empty`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetArea(450f))
        assertEquals(ShelfpulvinusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfpulvinusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite height enters failed and later events are rejected`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetHeight(Float.NaN))
        assertEquals(ShelfpulvinusStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfpulvinusEvent.SetArea(450f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfpulvinusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetHeight(120f))
        h.dispatch(ShelfpulvinusEvent.SetArea(900f))
        h.dispatch(ShelfpulvinusEvent.Reset)
        assertEquals(ShelfpulvinusStage.Empty, h.stage)
        assertEquals(0f, h.state.cushioning, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded stays sticky until reset after a clamp`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetHeight(200f))
        h.dispatch(ShelfpulvinusEvent.SetHeight(60f))
        assertEquals(ShelfpulvinusStage.Degraded, h.stage)
        h.dispatch(ShelfpulvinusEvent.Reset)
        assertEquals(ShelfpulvinusStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetHeight(60f))
        h.dispatch(ShelfpulvinusEvent.SetArea(450f))
        h.dispatch(ShelfpulvinusEvent.SetHeight(60f))
        h.dispatch(ShelfpulvinusEvent.SetArea(450f))
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(2, snap["idempotentCount"])
        val emptySnap = ShelfpulvinusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clamped low area still reads cracked`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetHeight(60f))
        h.dispatch(ShelfpulvinusEvent.SetArea(10f))
        assertEquals(20f, h.state.spec.bearingAreaCm2, 1e-4f)
        assertTrue(h.state.cracked)
    }

    @Test
    fun `raising area above gate clears cracked flag`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetHeight(60f))
        h.dispatch(ShelfpulvinusEvent.SetArea(50f))
        assertTrue(h.state.cracked)
        h.dispatch(ShelfpulvinusEvent.SetArea(200f))
        assertFalse(h.state.cracked)
        // 降级锁存粘性：即便参数回到良好区间，阶段仍为 Degraded。
        assertEquals(ShelfpulvinusStage.Degraded, h.stage)
    }

    @Test
    fun `remaining cracked on height event does not increment count again`() {
        val h = ShelfpulvinusHost()
        h.dispatch(ShelfpulvinusEvent.SetHeight(60f))
        h.dispatch(ShelfpulvinusEvent.SetArea(50f))
        assertEquals(1, h.stats.crackedCount)
        h.dispatch(ShelfpulvinusEvent.SetHeight(80f))
        assertEquals(1, h.stats.crackedCount)
        assertTrue(h.state.cracked)
    }
}
