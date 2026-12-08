package io.legado.app.core.host.spinecurve

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * spinecurve 弧形书架排布纯 JVM 单测。
 *
 * 判据回源 W759：逐本角度与缩放千分比逐字比对，超 ±90 度钳位，
 * 偏移由整数三角近似表换算，半径非法落失败态，本数为零落空态，复位清空、统计留存。
 */
class SpinecurveHostTest {

    private fun layout(
        count: Int = 5,
        radius: Int = 300,
        startDeg: Int = 0,
        spreadDeg: Int = 90,
    ): SpinecurveHost {
        val host = SpinecurveHost()
        host.accept(SpinecurveEvent.Layout(count, radius, startDeg, spreadDeg, 1_700_000_000_000L))
        return host
    }

    // 正例 · 首本角度 0、缩放满档 1000，偏移 dx=半径、dy=0。
    @Test
    fun `first slot centered full scale`() {
        val host = layout()
        val first = host.state().slots[0]
        assertEquals(0, first.angleDeg)
        assertEquals(1000, first.scalePermille)
        assertEquals(300, first.dx)
        assertEquals(0, first.dy)
    }

    // 正例 · 中间本角度 36 度，缩放按衰减 180 落到 820。
    @Test
    fun `middle slot angle and decayed scale`() {
        val host = layout()
        val middle = host.state().slots[2]
        assertEquals(36, middle.angleDeg)
        assertEquals(820, middle.scalePermille)
    }

    // 正例 · 落点序列与书序等长。
    @Test
    fun `slots match book count`() {
        val host = layout(count = 5)
        assertEquals(5, host.state().slots.size)
    }

    // 正例 · 首象限内偏移不越出半径范围。
    @Test
    fun `offsets stay within radius`() {
        val host = layout(count = 7, radius = 240, startDeg = -45, spreadDeg = 90)
        for (slot in host.state().slots) {
            assertTrue(kotlin.math.abs(slot.dx) <= 240)
            assertTrue(kotlin.math.abs(slot.dy) <= 240)
        }
    }

    // 边界 · 起始角超 90 钳到 90，计 clamped，状态降为 Degraded。
    @Test
    fun `start angle above max clamped`() {
        val host = layout(startDeg = 140)
        assertEquals(90, host.state().startDeg)
        assertEquals(1, host.stats().clamped)
        assertEquals(SpinecurveStage.Degraded, host.stage())
    }

    // 边界 · 负展角钳到 0，逐本角度回到起始角。
    @Test
    fun `negative spread clamped to zero`() {
        val host = layout(spreadDeg = -30)
        assertTrue(host.state().slots.all { it.angleDeg == 0 })
        assertEquals(SpinecurveStage.Degraded, host.stage())
    }

    // 边界 · 单本落点即起始角，缩放满档。
    @Test
    fun `single book keeps start angle full scale`() {
        val host = layout(count = 1, radius = 200, startDeg = 30, spreadDeg = 60)
        val slot = host.state().slots[0]
        assertEquals(30, slot.angleDeg)
        assertEquals(850, slot.scalePermille)
    }

    // 边界 · 步长累计超 90 度逐本钳位，远端不越界。
    @Test
    fun `steep spread clamps distal angles`() {
        val host = layout(count = 4, radius = 300, startDeg = 0, spreadDeg = 360)
        val angles = host.state().slots.map { it.angleDeg }
        assertEquals(listOf(0, 90, 90, 90), angles)
        assertTrue(host.state().slots.all { it.angleDeg in -90..90 })
    }

    // 非法 · 本数为零：落空态，驳回，不产生落点。
    @Test
    fun `zero books lands empty rejected`() {
        val host = SpinecurveHost()
        val result = host.accept(SpinecurveEvent.Layout(0, 300, 0, 90, 1_700_000_000_000L))
        assertEquals(SpinecurveMark.REJECTED, result.mark)
        assertEquals(SpinecurveStage.Empty, host.stage())
        assertTrue(host.state().slots.isEmpty())
    }

    // 非法 · 半径为零：落失败态，记 invalid。
    @Test
    fun `zero radius lands failed invalid`() {
        val host = SpinecurveHost()
        val result = host.accept(SpinecurveEvent.Layout(5, 0, 0, 90, 1_700_000_000_000L))
        assertEquals(SpinecurveMark.INVALID, result.mark)
        assertEquals(SpinecurveStage.Failed, host.stage())
        assertEquals(1, host.stats().invalid)
    }

    // 非法 · 半径为负：落失败态。
    @Test
    fun `negative radius lands failed invalid`() {
        val host = SpinecurveHost()
        val result = host.accept(SpinecurveEvent.Layout(5, -20, 0, 90, 1_700_000_000_000L))
        assertEquals(SpinecurveMark.INVALID, result.mark)
        assertEquals(SpinecurveStage.Failed, host.stage())
    }

    // 正例 · Reset 清空排布为空态；累计事件统计不清零。
    @Test
    fun `reset clears layout while stats retained`() {
        val host = layout()
        host.accept(SpinecurveEvent.Reset)
        assertEquals(SpinecurveStage.Empty, host.stage())
        assertTrue(host.stats().events >= 2)
    }

    // 对账 · 统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = layout()
        val stats = host.stats()
        assertTrue(stats.snapshot().containsKey("slotsPlaced"))
        assertFalse(SpinecurveStats.Empty === stats)
        assertEquals(0, SpinecurveStats.Empty.snapshot()["laid"])
    }
}
