package io.legado.app.core.host.herbplotform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 圃畦形制测算测试：覆盖正常推算、边界值、非法入参、幂等与空态统计。 */
class HerbplotformHostTest {

    private val host = HerbplotformHost()
    private val stats = HerbplotformStats()

    @Test
    fun `正常畦面测算成功且植株数为正`() {
        val state = host.evaluate(PlotFormInput(3.0, 2.0, 1.0))
        assertTrue(state.ok)
        assertEquals(PlotErr.OK, state.errorCode)
        assertTrue(state.plantCount > 0L)
    }

    @Test
    fun `畦面面积等于长乘宽`() {
        val state = host.evaluate(PlotFormInput(4.0, 2.5, 1.0))
        assertEquals(10.0, state.bedArea, 1e-9)
    }

    @Test
    fun `单株占地等于株距平方`() {
        val state = host.evaluate(PlotFormInput(5.0, 5.0, 0.8))
        assertEquals(0.64, state.areaPerPlant, 1e-9)
    }

    @Test
    fun `行列数按首尾定植位公式推算`() {
        // 长 3 米株距 1 米：列位 0/1/2/3 共 4 列；宽 2 米：行位 0/1/2 共 3 行。
        val state = host.evaluate(PlotFormInput(3.0, 2.0, 1.0))
        assertEquals(3L, state.rows)
        assertEquals(4L, state.cols)
        assertEquals(12L, state.plantCount)
    }

    @Test
    fun `利用率截断在零到一之间`() {
        val state = host.evaluate(PlotFormInput(2.0, 2.0, 3.0))
        assertTrue(state.utilizationRate in 0.0..1.0)
    }

    @Test
    fun `零株距回落零值错误码`() {
        val state = host.evaluate(PlotFormInput(3.0, 2.0, 0.0))
        assertTrue(!state.ok)
        assertEquals(PlotErr.ERR_ZERO, state.errorCode)
        assertEquals(0L, state.plantCount)
    }

    @Test
    fun `零畦长回落零值错误码`() {
        val state = host.evaluate(PlotFormInput(0.0, 2.0, 1.0))
        assertEquals(PlotErr.ERR_ZERO, state.errorCode)
    }

    @Test
    fun `零畦宽回落零值错误码`() {
        val state = host.evaluate(PlotFormInput(3.0, 0.0, 1.0))
        assertEquals(PlotErr.ERR_ZERO, state.errorCode)
    }

    @Test
    fun `负畦宽回落负值错误码`() {
        val state = host.evaluate(PlotFormInput(3.0, -1.0, 1.0))
        assertEquals(PlotErr.ERR_NEGATIVE, state.errorCode)
    }

    @Test
    fun `负株距回落负值错误码`() {
        val state = host.evaluate(PlotFormInput(3.0, 2.0, -0.5))
        assertEquals(PlotErr.ERR_NEGATIVE, state.errorCode)
    }

    @Test
    fun `畦长为 NaN 回落非有限错误码`() {
        val state = host.evaluate(PlotFormInput(Double.NaN, 2.0, 1.0))
        assertEquals(PlotErr.ERR_NAN, state.errorCode)
    }

    @Test
    fun `株距为无穷大回落非有限错误码`() {
        val state = host.evaluate(PlotFormInput(3.0, 2.0, Double.POSITIVE_INFINITY))
        assertEquals(PlotErr.ERR_NAN, state.errorCode)
    }

    @Test
    fun `超上限尺寸回落超上限错误码`() {
        val state = host.evaluate(PlotFormInput(PLOT_MAX_DIM + 1.0, 2.0, 1.0))
        assertEquals(PlotErr.ERR_OVER_LIMIT, state.errorCode)
    }

    @Test
    fun `低于下限尺寸回落下限错误码`() {
        val state = host.evaluate(PlotFormInput(3.0, 2.0, PLOT_MIN_DIM / 2.0))
        assertEquals(PlotErr.ERR_UNDER_LIMIT, state.errorCode)
    }

    @Test
    fun `恰在上限边界视为合法`() {
        val state = host.evaluate(PlotFormInput(PLOT_MAX_DIM, 2.0, 1.0))
        assertTrue(state.ok)
    }

    @Test
    fun `恰在下限边界视为合法`() {
        val state = host.evaluate(PlotFormInput(3.0, 2.0, PLOT_MIN_DIM))
        assertTrue(state.ok)
    }

    @Test
    fun `同一入参两次测算结果幂等一致`() {
        val first = host.evaluate(PlotFormInput(3.0, 2.0, 1.0))
        val second = host.evaluate(PlotFormInput(3.0, 2.0, 1.0))
        assertEquals(first, second)
    }

    @Test
    fun `空批次统计等于 Empty 兜底`() {
        val snapshot = stats.summarize(emptyList())
        assertEquals(PlotFormStats.Empty, snapshot)
    }

    @Test
    fun `统计汇总成功与失败条数并按错误码计数`() {
        val results = host.evaluateAll(
            listOf(
                PlotFormInput(3.0, 2.0, 1.0),
                PlotFormInput(0.0, 2.0, 1.0),
                PlotFormInput(3.0, -1.0, 1.0),
            )
        )
        val snapshot = stats.summarize(results)
        assertEquals(3, snapshot.sampleCount)
        assertEquals(1, snapshot.okCount)
        assertEquals(2, snapshot.failCount)
        assertEquals(1, snapshot.failByCode[PlotErr.ERR_ZERO])
        assertEquals(1, snapshot.failByCode[PlotErr.ERR_NEGATIVE])
    }

    @Test
    fun `批量测算保持入参顺序且混合结果互不污染`() {
        val results = host.evaluateAll(
            listOf(
                PlotFormInput(3.0, 2.0, 1.0),
                PlotFormInput(3.0, 2.0, 0.0),
            )
        )
        assertEquals(2, results.size)
        assertTrue(results[0].ok)
        assertTrue(!results[1].ok)
    }

    // 对账 · 排布分解：栽植跨度按（株数-1）乘株距，边缘余量回零到非负。
    @Test
    fun `breakdown planted span and edge margin`() {
        val state = host.evaluate(PlotFormInput(3.0, 2.0, 1.0))
        val breakdown = host.breakdown(state)
        assertEquals(3.0, breakdown.plantedRowLength, 1e-9)
        assertEquals(2.0, breakdown.plantedColWidth, 1e-9)
        assertEquals(0.0, breakdown.edgeMarginX, 1e-9)
        assertEquals(0.0, breakdown.edgeMarginY, 1e-9)
    }

    // 对账 · 平均单株占地回查；利用率最高的成功批次回查。
    @Test
    fun `average area per plant and best utilization`() {
        val results = host.evaluateAll(
            listOf(
                PlotFormInput(5.0, 5.0, 0.8),
                PlotFormInput(3.0, 2.0, 1.0),
            )
        )
        // areaPerPlant=spacing²：0.8²=0.64、1.0²=1.0，okList 均值=(0.64+1.0)/2=0.82（Stats.kt:80-83、Host.kt:28）
        assertEquals(0.82, stats.averageAreaPerPlant(results), 1e-9)
        val best = stats.bestUtilization(results)
        assertTrue(best!!.ok)
    }
}
