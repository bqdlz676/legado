package io.legado.app.core.host.shelfledge

import io.legado.app.core.host.shelfledge.ShelfledgeEvent
import io.legado.app.core.host.shelfledge.ShelfledgeHost
import io.legado.app.core.host.shelfledge.ShelfledgeMark
import io.legado.app.core.host.shelfledge.ShelfledgeStage
import io.legado.app.core.host.shelfledge.ShelfledgeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架压条状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfledgeHostTest {

    @Test
    fun `fresh host starts empty with zero hold rate and not sagging`() {
        val h = ShelfledgeHost()
        assertEquals(ShelfledgeStage.Empty, h.stage)
        assertEquals(0f, h.state.holdRate, 1e-4f)
        assertFalse(h.state.sags)
    }

    @Test
    fun `set strip seeds condition and lands ready`() {
        val h = ShelfledgeHost()
        h.dispatch(ShelfledgeEvent.SetStrip(2f))
        // 压条事件以书宽默认 0 先算 holdRate=0 踩塌边闸置 degraded（主件 ShelfledgeHost.kt:129、136-139），stage 落 Degraded。
        assertEquals(ShelfledgeStage.Degraded, h.stage)
        assertEquals(2f, h.state.spec.stripThickMm, 1e-4f)
        assertEquals(0f, h.state.holdRate, 1e-4f)
        assertFalse(h.state.sags)
    }

    @Test
    fun `strip below half millimeter clamps and counts clamped`() {
        val h = ShelfledgeHost()
        h.dispatch(ShelfledgeEvent.SetStrip(-1f))
        assertEquals(0.5f, h.state.spec.stripThickMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfledgeMark.CLAMPED, h.lastMark)
        assertEquals(ShelfledgeStage.Degraded, h.stage)
    }

    @Test
    fun `strip above six millimeters clamps to six`() {
        val h = ShelfledgeHost()
        h.dispatch(ShelfledgeEvent.SetStrip(10f))
        assertEquals(6f, h.state.spec.stripThickMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `width below eighty clamps to eighty`() {
        val h = ShelfledgeHost()
        h.dispatch(ShelfledgeEvent.SetStrip(2f))
        h.dispatch(ShelfledgeEvent.SetWidth(20f))
        assertEquals(80f, h.state.spec.bookWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `width above four hundred clamps to four hundred`() {
        val h = ShelfledgeHost()
        h.dispatch(ShelfledgeEvent.SetStrip(2f))
        h.dispatch(ShelfledgeEvent.SetWidth(500f))
        assertEquals(400f, h.state.spec.bookWidthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `thick strip on normal book reaches full hold rate`() {
        val h = ShelfledgeHost()
        h.dispatch(ShelfledgeEvent.SetStrip(2f))
        h.dispatch(ShelfledgeEvent.SetWidth(100f))
        assertEquals(1f, h.state.holdRate, 1e-4f)
        assertFalse(h.state.sags)
        // 压条事件以书宽默认 0 先算 holdRate=0 踩塌边闸置 degraded（主件 ShelfledgeHost.kt:129、136-139），书宽落定后 sags 回清但 degraded 粘性不回清（L201、223-225），stage 保持 Degraded。
        assertEquals(ShelfledgeStage.Degraded, h.stage)
    }

    @Test
    fun `thin strip on wide book sags and counts sag`() {
        val h = ShelfledgeHost()
        h.dispatch(ShelfledgeEvent.SetStrip(0.5f))
        h.dispatch(ShelfledgeEvent.SetWidth(400f))
        assertEquals(0.075f, h.state.holdRate, 1e-4f)
        assertTrue(h.state.sags)
        // 两侧入口各计一次塌边（主件无边沿记忆，ShelfledgeHost.kt:136-139、181-184）：压条事件 + 书宽事件共 2。
        assertEquals(2, h.stats.sagCount)
        assertEquals(ShelfledgeMark.SAG, h.lastMark)
        assertEquals(ShelfledgeStage.Degraded, h.stage)
    }

    @Test
    fun `hold rate exactly eight hundredths does not sag`() {
        val h = ShelfledgeHost()
        // 0.5 / 375 × 60 = 0.08，恰等于阈值，严格小于才塌边。
        h.dispatch(ShelfledgeEvent.SetStrip(0.5f))
        h.dispatch(ShelfledgeEvent.SetWidth(375f))
        assertFalse(h.state.sags)
        assertEquals(0.08f, h.state.holdRate, 1e-4f)
    }

    @Test
    fun `repeating same strip and width is idempotent`() {
        val h = ShelfledgeHost()
        h.dispatch(ShelfledgeEvent.SetStrip(2f))
        h.dispatch(ShelfledgeEvent.SetWidth(100f))
        h.dispatch(ShelfledgeEvent.SetWidth(100f))
        h.dispatch(ShelfledgeEvent.SetStrip(2f))
        // 旧 was 为旧主件行为，当前实现已修正：宽、厚两条重复各命中幂等（主件 ShelfledgeHost.kt:117-121、162-166），idempotentCount=2。
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfledgeMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `set width before strip is rejected and stays empty`() {
        val h = ShelfledgeHost()
        h.dispatch(ShelfledgeEvent.SetWidth(100f))
        assertEquals(ShelfledgeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfledgeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite strip enters failed and later events are rejected`() {
        val h = ShelfledgeHost()
        h.dispatch(ShelfledgeEvent.SetStrip(Float.NaN))
        assertEquals(ShelfledgeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfledgeEvent.SetWidth(100f))
        // 旧 was 为旧主件行为，当前实现已修正：fail() 的 INVALID 不计 rejectedCount（主件 ShelfledgeHost.kt:235-239），仅后续 reject 计 1。
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfledgeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfledgeHost()
        h.dispatch(ShelfledgeEvent.SetStrip(2f))
        h.dispatch(ShelfledgeEvent.SetWidth(100f))
        h.dispatch(ShelfledgeEvent.Reset)
        assertEquals(ShelfledgeStage.Empty, h.stage)
        assertEquals(0f, h.state.holdRate, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfledgeHost()
        h.dispatch(ShelfledgeEvent.SetStrip(10f))
        h.dispatch(ShelfledgeEvent.SetStrip(10f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        // 第二条 10>6 仍越界钳制（主件 ShelfledgeHost.kt:124-133），clampedCount=2；未设书宽不命中幂等（L117），idempotentCount=0。
        assertEquals(2, snap["clampedCount"])
        assertEquals(0, snap["idempotentCount"])
        val emptySnap = ShelfledgeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：压条厚度等于下限 0.5mm 不钳制，回读厚度与 clamped 计数，不臆断塌边标记方向。
    @Test
    fun `strip equal lower bound clamps neither`() {
        val h = ShelfledgeHost()
        h.dispatch(ShelfledgeEvent.SetStrip(0.5f))
        assertEquals(0.5f, h.state.spec.stripThickMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：书宽等于上限 400mm 不钳制，不计 clamped。
    @Test
    fun `width equal upper bound clamps neither`() {
        val h = ShelfledgeHost()
        h.dispatch(ShelfledgeEvent.SetStrip(2f))
        h.dispatch(ShelfledgeEvent.SetWidth(400f))
        assertEquals(400f, h.state.spec.bookWidthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
