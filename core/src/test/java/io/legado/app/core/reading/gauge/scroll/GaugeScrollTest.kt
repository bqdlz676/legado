package io.legado.app.core.reading.gauge.scroll

import io.legado.app.core.reading.gauge.tick.TickRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DragTrace] / [DragMap] / [DragCommit] / [GaugeStats] 单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：点击位移阈值、条内判定、小位移忽略、增量比例、
 * 越界钳 0..1、空量程不除零、提交取终点 / 取消回起点、空样本均值 0。
 */
class GaugeScrollTest {

    private val range = TickRange.of(100.0, 10.0, 10.0)

    @Test
    fun `位移不超 slop 判为点击`() {
        val trace = DragTrace.of(50.0, 52.0, range, clickSlopPx = 3.0)
        assertTrue(trace.isClick)
        assertTrue(trace.inside)
    }

    @Test
    fun `位移超出 slop 判为拖动`() {
        val trace = DragTrace.of(50.0, 60.0, range, clickSlopPx = 3.0)
        assertFalse(trace.isClick)
    }

    @Test
    fun `起点落条内与条外分别标记`() {
        assertTrue(DragTrace.of(50.0, 51.0, range, 3.0).inside)
        assertFalse(DragTrace.of(5.0, 6.0, range, 3.0).inside)
    }

    @Test
    fun `微小位移落入忽略阈值增量为 0`() {
        assertEquals(0.0, DragMap.deltaOf(2.0, range, ignorePx = 3.0), 1e-9)
    }

    @Test
    fun `位移按内段长度折算进度增量`() {
        assertEquals(0.5, DragMap.deltaOf(40.0, range, ignorePx = 0.0), 1e-9)
    }

    @Test
    fun `叠加后越界钳回 0 与 1`() {
        assertEquals(0.0, DragMap.apply(0.1, -100.0, range, 0.0), 1e-9)
        assertEquals(1.0, DragMap.apply(0.9, 100.0, range, 0.0), 1e-9)
    }

    @Test
    fun `空量程位移增量为 0 不除零`() {
        assertEquals(0.0, DragMap.deltaOf(40.0, TickRange.Empty, 0.0), 1e-9)
        assertEquals(0.5, DragMap.apply(0.5, 40.0, TickRange.Empty, 0.0), 1e-9)
    }

    @Test
    fun `提交档位带最终进度`() {
        val commit = DragCommit.commit(from = 0.2, to = 0.7)
        assertEquals(CommitKind.COMMIT, commit.kind)
        assertEquals(0.7, commit.resolvedRatio, 1e-9)
    }

    @Test
    fun `取消档位回到原位`() {
        val cancel = DragCommit.cancel(from = 0.4)
        assertEquals(CommitKind.CANCEL, cancel.kind)
        assertEquals(0.4, cancel.resolvedRatio, 1e-9)
    }

    @Test
    fun `非有限起止比值钳到 0`() {
        assertEquals(0.0, DragCommit.commit(Double.NaN, Double.NaN).resolvedRatio, 1e-9)
        assertEquals(0.0, DragCommit.cancel(Double.POSITIVE_INFINITY).resolvedRatio, 1e-9)
    }

    @Test
    fun `空样本统计不除零`() {
        val stats = GaugeStats.snapshot(emptyList(), collapsed = 0, labels = 0)
        assertEquals(0, stats.tickCount)
        assertEquals(0.0, stats.avgTickGapPx, 1e-9)
        assertEquals(GaugeStats.Empty, stats)
    }

    @Test
    fun `两点刻度平均间隙按间距计`() {
        val stats = GaugeStats.snapshot(listOf(10.0, 30.0), collapsed = 1, labels = 2)
        assertEquals(2, stats.tickCount)
        assertEquals(20.0, stats.avgTickGapPx, 1e-9)
        assertEquals(1, stats.collapsedCount)
        assertEquals(2, stats.labelCount)
    }

    @Test
    fun `非有限刻度不进均值`() {
        val stats = GaugeStats.snapshot(listOf(10.0, Double.NaN, 50.0), 0, 0)
        assertEquals(3, stats.tickCount)
        assertEquals(0.0, stats.avgTickGapPx, 1e-9)
    }
}
