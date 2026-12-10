package io.legado.app.core.host.tanninstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 鞣制分阶模块测试：覆盖五阶落阶、四条边界的高阶归属、边界两侧邻值、
// NaN / 负值非法入参、进度夹取、幂等与空态汇总。

class StepHostTest {

    private val host = StepHost()
    private val stats = StepStats()

    @Test
    fun `低浓度落入浸水阶`() {
        val model = host.evaluate(StepInput(1.0, 3.0))
        assertEquals(StepStage.SOAKING, model.stage)
        assertTrue(model.usable)
    }

    @Test
    fun `边界 2 点 0 归高阶脱毛阶`() {
        val model = host.evaluate(StepInput(StepConstants.BOUNDARY_1, 3.0))
        assertEquals(StepStage.DEHAIRING, model.stage)
        assertTrue(host.isOnBoundary(model))
    }

    @Test
    fun `边界 8 点 0 归高阶浸灰阶`() {
        val model = host.evaluate(StepInput(StepConstants.BOUNDARY_2, 3.0))
        assertEquals(StepStage.LIMING, model.stage)
    }

    @Test
    fun `边界 20 点 0 归高阶鞣制阶`() {
        val model = host.evaluate(StepInput(StepConstants.BOUNDARY_3, 3.0))
        assertEquals(StepStage.TANNING, model.stage)
    }

    @Test
    fun `边界 60 点 0 归高阶整饰阶`() {
        val model = host.evaluate(StepInput(StepConstants.BOUNDARY_4, 3.0))
        assertEquals(StepStage.FINISHING, model.stage)
    }

    @Test
    fun `边界左侧邻值仍归本阶`() {
        assertEquals(StepStage.DEHAIRING, host.evaluate(StepInput(7.9, 1.0)).stage)
        assertEquals(StepStage.LIMING, host.evaluate(StepInput(19.9, 1.0)).stage)
        assertEquals(StepStage.TANNING, host.evaluate(StepInput(59.9, 1.0)).stage)
    }

    @Test
    fun `边界右侧邻值归入高阶`() {
        assertEquals(StepStage.LIMING, host.evaluate(StepInput(8.1, 1.0)).stage)
        assertEquals(StepStage.TANNING, host.evaluate(StepInput(20.1, 1.0)).stage)
        assertEquals(StepStage.FINISHING, host.evaluate(StepInput(60.1, 1.0)).stage)
    }

    @Test
    fun `浓度 NaN 归缺值错误码`() {
        val model = host.evaluate(StepInput(Double.NaN, 3.0))
        assertEquals(StepCode.CONCENTRATION_NAN, model.code)
        assertTrue(!model.usable)
    }

    @Test
    fun `工时 NaN 归缺值错误码`() {
        val model = host.evaluate(StepInput(10.0, Double.NaN))
        assertEquals(StepCode.HOURS_NAN, model.code)
    }

    @Test
    fun `负浓度归非法错误码`() {
        val model = host.evaluate(StepInput(-1.0, 3.0))
        assertEquals(StepCode.CONCENTRATION_NEGATIVE, model.code)
    }

    @Test
    fun `负工时归非法错误码`() {
        val model = host.evaluate(StepInput(10.0, -2.0))
        assertEquals(StepCode.HOURS_NEGATIVE, model.code)
    }

    @Test
    fun `进度按阶目时长折算`() {
        val model = host.evaluate(StepInput(1.0, 6.0))
        assertEquals(0.5, model.progress, 1e-9)
        assertEquals(6.0, model.remainingHours, 1e-9)
    }

    @Test
    fun `超时进度夹到 1 余量归零`() {
        val model = host.evaluate(StepInput(1.0, 99.0))
        assertEquals(1.0, model.progress, 1e-9)
        assertEquals(0.0, model.remainingHours, 1e-9)
        assertTrue(host.isOvertime(model))
    }

    @Test
    fun `同一入参重复落阶结果一致幂等`() {
        val first = host.evaluate(StepInput(20.0, 10.0))
        val second = host.evaluate(StepInput(20.0, 10.0))
        assertTrue(host.sameStage(first, second))
        assertEquals(first.stage, second.stage)
    }

    @Test
    fun `目录含五阶且区间连续`() {
        val catalog = host.catalog()
        assertEquals(5, catalog.size)
        assertEquals(0.0, catalog.first().second, 0.0)
        assertEquals(StepConstants.CONC_MAX, catalog.last().third, 0.0)
    }

    @Test
    fun `空批汇总返回零值对象`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.avgProgress, 0.0)
        assertEquals(0, summary.boundaryCount)
    }

    @Test
    fun `批量落阶阶目分布可统计`() {
        val inputs = listOf(
            StepInput(1.0, 3.0),
            StepInput(8.0, 3.0),
            StepInput(20.0, 3.0),
            StepInput(-1.0, 3.0)
        )
        val models = host.batchEvaluate(inputs)
        val summary = stats.summarize(models)
        assertEquals(4, summary.total)
        assertEquals(3, summary.validCount)
        assertEquals(1, summary.invalidCount)
        // 依同件多数用例口径：8.0（B2）与 20.0（B3）均压边界，临界计数 2。
        assertEquals(2, summary.boundaryCount)
    }

    // 主路径：浓度 0.0、工时 0.0 均为非负下限等号，合法落浸水阶，进度为零。
    @Test
    fun `zero concentration and hours accepted lower bound`() {
        val model = host.evaluate(StepInput(0.0, 0.0))
        assertTrue(model.usable)
        assertEquals(StepStage.SOAKING, model.stage)
        assertEquals(0.0, model.progress, 1e-9)
    }

    // 边界：已耗工时恰等于阶目时长等号，进度夹到 1、余量归零，不判超时。
    @Test
    fun `elapsed equal duration not overtime`() {
        val model = host.evaluate(StepInput(1.0, StepStage.SOAKING.durationHours))
        assertEquals(1.0, model.progress, 1e-9)
        assertEquals(0.0, model.remainingHours, 1e-9)
        assertTrue(!host.isOvertime(model))
    }
}
