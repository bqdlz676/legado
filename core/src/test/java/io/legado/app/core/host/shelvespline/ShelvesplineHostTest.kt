package io.legado.app.core.host.shelvespline

import io.legado.app.core.host.shelvespline.ShelvesplineEvent
import io.legado.app.core.host.shelvespline.ShelvesplineHost
import io.legado.app.core.host.shelvespline.ShelvesplineMark
import io.legado.app.core.host.shelvespline.ShelvesplineStage
import io.legado.app.core.host.shelvespline.ShelvesplineStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架花键状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelvesplineHostTest {

    @Test
    fun `fresh host starts empty with zero smoothness and no slip`() {
        val h = ShelvesplineHost()
        assertEquals(ShelvesplineStage.Empty, h.stage)
        assertEquals(0f, h.state.smoothness, 1e-4f)
        assertFalse(h.state.slipping)
    }

    @Test
    fun `set count seeds condition and leaves host non empty`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(8))
        assertTrue(h.stage != ShelvesplineStage.Empty)
        assertEquals(8, h.state.spec.splineCount)
    }

    @Test
    fun `full spline reaches full smoothness without slip`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(16))
        h.dispatch(ShelvesplineEvent.SetWidth(20f))
        // 16/16×0.5 + 20/20×0.5 = 0.5 + 0.5 = 1.0，不判打滑。
        assertEquals(1f, h.state.smoothness, 1e-4f)
        assertFalse(h.state.slipping)
        assertEquals(ShelvesplineStage.Ready, h.stage)
    }

    @Test
    fun `re-issuing count after slip does not double count`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(2))
        h.dispatch(ShelvesplineEvent.SetWidth(2f))
        assertEquals(1, h.stats.slippingCount)
        // 同态再发槽数：打滑仍成立，槽数事件只回读，计数不再增加。
        h.dispatch(ShelvesplineEvent.SetCount(3))
        assertTrue(h.state.slipping)
        assertEquals(1, h.stats.slippingCount)
    }

    @Test
    fun `thin few splines yield low smoothness and slip`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(2))
        h.dispatch(ShelvesplineEvent.SetWidth(2f))
        // 2/16×0.5 + 2/20×0.5 = 0.0625 + 0.05 = 0.1125，键宽 2<5 判打滑。
        assertEquals(0.1125f, h.state.smoothness, 1e-4f)
        assertTrue(h.state.slipping)
        assertEquals(1, h.stats.slippingCount)
        assertEquals(ShelvesplineMark.SLIPPING, h.lastMark)
        assertEquals(ShelvesplineStage.Degraded, h.stage)
    }

    @Test
    fun `medium spline lands at half smoothness`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(8))
        h.dispatch(ShelvesplineEvent.SetWidth(10f))
        // 8/16×0.5 + 10/20×0.5 = 0.25 + 0.25 = 0.5。
        assertEquals(0.5f, h.state.smoothness, 1e-4f)
        assertFalse(h.state.slipping)
    }

    @Test
    fun `width at five millimetres does not slip while four point nine does`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(8))
        h.dispatch(ShelvesplineEvent.SetWidth(5f))
        assertFalse(h.state.slipping)
        h.dispatch(ShelvesplineEvent.SetWidth(4.9f))
        assertTrue(h.state.slipping)
    }

    @Test
    fun `count below two clamps to two and counts clamped`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(-5))
        assertEquals(2, h.state.spec.splineCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelvesplineMark.CLAMPED, h.lastMark)
        assertEquals(ShelvesplineStage.Degraded, h.stage)
    }

    @Test
    fun `count above sixteen clamps to sixteen`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(20))
        assertEquals(16, h.state.spec.splineCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `width below two clamps to two`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(8))
        h.dispatch(ShelvesplineEvent.SetWidth(1f))
        assertEquals(2f, h.state.spec.keyWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelvesplineMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `width above twenty clamps to twenty`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(8))
        h.dispatch(ShelvesplineEvent.SetWidth(25f))
        assertEquals(20f, h.state.spec.keyWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same count and width is idempotent`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(8))
        h.dispatch(ShelvesplineEvent.SetWidth(10f))
        h.dispatch(ShelvesplineEvent.SetCount(8))
        h.dispatch(ShelvesplineEvent.SetWidth(10f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelvesplineMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.smoothness, 1e-4f)
    }

    @Test
    fun `width before count is rejected and stays empty`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetWidth(10f))
        assertEquals(ShelvesplineStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelvesplineMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite width enters failed and later events are rejected`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(8))
        h.dispatch(ShelvesplineEvent.SetWidth(Float.NaN))
        assertEquals(ShelvesplineStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelvesplineEvent.SetCount(10))
        // fail 分支本身 rejected+1，后续 reject 再 +1，共 2。
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(ShelvesplineMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(16))
        h.dispatch(ShelvesplineEvent.SetWidth(20f))
        h.dispatch(ShelvesplineEvent.Reset)
        assertEquals(ShelvesplineStage.Empty, h.stage)
        assertEquals(0f, h.state.smoothness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded stays sticky until reset after a clamp`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(20))
        h.dispatch(ShelvesplineEvent.SetCount(8))
        assertEquals(ShelvesplineStage.Degraded, h.stage)
        h.dispatch(ShelvesplineEvent.Reset)
        assertEquals(ShelvesplineStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(-5))
        h.dispatch(ShelvesplineEvent.SetCount(-5))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelvesplineStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：键槽数等于下限 2 不钳制，回读 2，clampedCount=0。
    @Test
    fun `count at lower bound stays two without clamp`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(2))
        h.dispatch(ShelvesplineEvent.SetWidth(10f))
        assertEquals(2, h.state.spec.splineCount)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：键宽等于上限 20mm 不钳制，回读 20，clampedCount=0。
    @Test
    fun `width at upper bound stays twenty without clamp`() {
        val h = ShelvesplineHost()
        h.dispatch(ShelvesplineEvent.SetCount(8))
        h.dispatch(ShelvesplineEvent.SetWidth(20f))
        assertEquals(20f, h.state.spec.keyWidthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
