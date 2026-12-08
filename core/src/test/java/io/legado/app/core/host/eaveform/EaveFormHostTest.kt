package io.legado.app.core.host.eaveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 檐·举折单测：正常（断面 / 出檐 / 举高 / 曲线端点与单调）、边界（0 / 1 / 极大 / NaN）、
 * 非法（NaN、非正尺寸、材等越界）、幂等与空态六类齐，断言均为具体值。
 */
class EaveFormHostTest {

    private val host = EaveFormHost()
    private val funnel = EaveFormStatsFunnel()

    @Test
    fun `normal bay column grade computes section overhang and rise`() {
        val state = host.compute(4.0, 3.0, 3, 1700000001000L)
        assertTrue(state is EaveState.Ready)
        val model = (state as EaveState.Ready).model
        assertEquals(5.0, model.beamDepth, 1e-9)
        assertEquals(10.0, model.beamWidth, 1e-9)
        assertEquals(1.35, model.overhang, 1e-9)
        assertEquals(1.05, model.rise, 1e-9)
        assertEquals(7, model.curve.size)
    }

    @Test
    fun `first grade member is thicker than eighth grade`() {
        val first = (host.compute(4.0, 3.0, 1, 1700000001001L) as EaveState.Ready).model
        val eighth = (host.compute(4.0, 3.0, 8, 1700000001002L) as EaveState.Ready).model
        assertTrue(first.beamDepth > eighth.beamDepth)
        assertEquals(6.0, first.beamDepth, 1e-9)
        assertEquals(3.0, eighth.beamDepth, 1e-9)
    }

    @Test
    fun `wider bay takes steeper rise ratio`() {
        val wide = (host.compute(5.0, 3.0, 3, 1700000001003L) as EaveState.Ready).model
        val narrow = (host.compute(2.0, 3.0, 3, 1700000001004L) as EaveState.Ready).model
        assertTrue(wide.rise > narrow.rise)
        assertEquals(1.2, wide.rise, 1e-9)
        assertEquals(0.9, narrow.rise, 1e-9)
    }

    @Test
    fun `curve starts at eave zero and ends at ridge rise`() {
        val model = (host.compute(4.0, 3.0, 3, 1700000001005L) as EaveState.Ready).model
        assertEquals(0.0, model.curve.first().y, 1e-9)
        assertEquals(model.rise, model.curve.last().y, 1e-9)
        assertEquals(0.0, model.curve.first().x, 1e-9)
        assertEquals(1.0, model.curve.last().x, 1e-9)
    }

    @Test
    fun `curve heights are monotonically increasing`() {
        val model = (host.compute(4.0, 3.0, 3, 1700000001006L) as EaveState.Ready).model
        val ys = model.curve.map { it.y }
        for (i in 1 until ys.size) {
            assertTrue(ys[i] >= ys[i - 1])
        }
    }

    @Test
    fun `NaN bay fails with input index zero`() {
        val state = host.compute(Double.NaN, 3.0, 3, 1700000001007L)
        assertTrue(state is EaveState.Failed)
        val failed = state as EaveState.Failed
        assertEquals("bay_width_nan", failed.reason)
        assertEquals(0, failed.index)
    }

    @Test
    fun `zero bay fails as invalid`() {
        val state = host.compute(0.0, 3.0, 3, 1700000001008L)
        assertEquals("bay_width_invalid", (state as EaveState.Failed).reason)
    }

    @Test
    fun `negative bay fails as invalid`() {
        val state = host.compute(-2.0, 3.0, 3, 1700000001009L)
        assertEquals("bay_width_invalid", (state as EaveState.Failed).reason)
    }

    @Test
    fun `NaN column fails with input index one`() {
        val state = host.compute(4.0, Double.NaN, 3, 1700000001010L)
        val failed = state as EaveState.Failed
        assertEquals("column_height_nan", failed.reason)
        assertEquals(1, failed.index)
    }

    @Test
    fun `zero column fails as invalid`() {
        val state = host.compute(4.0, 0.0, 3, 1700000001011L)
        assertEquals("column_height_invalid", (state as EaveState.Failed).reason)
    }

    @Test
    fun `grade below one fails out of range`() {
        val state = host.compute(4.0, 3.0, 0, 1700000001012L)
        assertEquals("grade_out_of_range", (state as EaveState.Failed).reason)
    }

    @Test
    fun `grade above eight fails out of range`() {
        val state = host.compute(4.0, 3.0, 9, 1700000001013L)
        assertEquals("grade_out_of_range", (state as EaveState.Failed).reason)
    }

    @Test
    fun `narrow bay degrades with narrow reason`() {
        val state = host.compute(1.0, 3.0, 3, 1700000001014L)
        assertTrue(state is EaveState.Degraded)
        assertEquals("bay_too_narrow", (state as EaveState.Degraded).reason)
    }

    @Test
    fun `wide bay degrades with wide reason`() {
        val state = host.compute(10.0, 3.0, 3, 1700000001015L)
        assertTrue(state is EaveState.Degraded)
        assertEquals("bay_too_wide", (state as EaveState.Degraded).reason)
    }

    @Test
    fun `short column degrades with short reason`() {
        val state = host.compute(4.0, 1.5, 3, 1700000001016L)
        assertTrue(state is EaveState.Degraded)
        assertEquals("column_too_short", (state as EaveState.Degraded).reason)
    }

    @Test
    fun `huge but valid bay still returns a model`() {
        val state = host.compute(8.0, 4.0, 5, 1700000001017L)
        assertTrue(state is EaveState.Ready)
    }

    @Test
    fun `computation is idempotent for the same input`() {
        val first = host.compute(4.0, 3.0, 3, 1700000001018L)
        val second = host.compute(4.0, 3.0, 3, 1700000001018L)
        assertEquals(first, second)
    }

    @Test
    fun `funnel tallies four states and degradation reasons`() {
        val items = listOf(
            host.compute(4.0, 3.0, 3, 1700000001019L),
            host.compute(1.0, 3.0, 3, 1700000001020L),
            host.compute(4.0, 1.5, 3, 1700000001021L),
            host.compute(-1.0, 3.0, 3, 1700000001022L),
        )
        val stats = funnel.tally(items)
        assertEquals(4, stats.total)
        assertEquals(1, stats.ready)
        assertEquals(2, stats.degraded)
        assertEquals(0, stats.empty)
        assertEquals(1, stats.failed)
        assertEquals(1, stats.narrowCount)
        assertEquals(1, stats.shortCount)
    }

    @Test
    fun `empty funnel reports zero snapshot keys`() {
        val snapshot = EaveFormStats.Empty.snapshot()
        assertEquals(0, snapshot["total"])
        assertEquals(0, snapshot["narrowCount"])
        assertEquals(0, snapshot["wideCount"])
        assertEquals(0, snapshot["shortCount"])
    }

    // 对账 · 调用方时间戳原样透传，就绪与失败分支都不丢。
    @Test
    fun `now ms passes through ready and failed states`() {
        val ready = host.compute(4.0, 3.0, 3, 777L)
        assertEquals(777L, (ready as EaveState.Ready).model.nowMs)
        val failed = host.compute(Double.NaN, 3.0, 3, 888L)
        assertEquals(888L, (failed as EaveState.Failed).nowMs)
    }

    // 对账 · 过宽开间单独归集到 wide 计数。
    @Test
    fun `funnel tallies wide bay separately`() {
        val items = listOf(host.compute(10.0, 3.0, 3, 1700000001023L))
        val stats = funnel.tally(items)
        assertEquals(1, stats.wideCount)
        assertEquals(1, stats.degraded)
    }
}
