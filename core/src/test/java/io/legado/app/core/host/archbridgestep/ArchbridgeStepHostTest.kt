package io.legado.app.core.host.archbridgestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 跨度分阶宿主测试：覆盖五阶落位、四道边界等值归属、非法入参、幂等与量级边界。
 * 等值归属口径：边界值归高阶，比较符号在宿主处写死。
 */
class ArchbridgeStepHostTest {

    private val host = ArchbridgeStepHost

    @Test
    fun `十跨落入小跨阶`() {
        val result = host.classify(10.0)
        assertEquals(ArchbridgeStepResult.OK, result.code)
        assertEquals(0, result.stepIndex)
        assertEquals("小跨", result.label)
    }

    @Test
    fun `三十跨落入中跨阶`() {
        val result = host.classify(30.0)
        assertEquals(1, result.stepIndex)
        assertEquals("中跨", result.label)
    }

    @Test
    fun `八十跨落入大跨阶`() {
        val result = host.classify(80.0)
        assertEquals(2, result.stepIndex)
        assertEquals("大跨", result.label)
    }

    @Test
    fun `两百跨落入巨跨阶`() {
        val result = host.classify(200.0)
        assertEquals(3, result.stepIndex)
        assertEquals("巨跨", result.label)
    }

    @Test
    fun `四百跨落入特跨阶`() {
        val result = host.classify(400.0)
        assertEquals(4, result.stepIndex)
        assertEquals("特跨", result.label)
    }

    @Test
    fun `边界二十米归属中跨`() {
        val result = host.classify(20.0)
        assertEquals(1, result.stepIndex)
    }

    @Test
    fun `边界五十米归属大跨`() {
        val result = host.classify(50.0)
        assertEquals(2, result.stepIndex)
    }

    @Test
    fun `边界一百二十米归属巨跨`() {
        val result = host.classify(120.0)
        assertEquals(3, result.stepIndex)
    }

    @Test
    fun `边界三百米归属特跨`() {
        val result = host.classify(300.0)
        assertEquals(4, result.stepIndex)
    }

    @Test
    fun `十九点九九九米仍属小跨`() {
        val result = host.classify(19.999)
        assertEquals(0, result.stepIndex)
    }

    @Test
    fun `跨径为 NaN 返回非有限错误码`() {
        val result = host.classify(Double.NaN)
        assertEquals(ArchbridgeStepResult.ERR_NONFINITE, result.code)
        assertEquals(-1, result.stepIndex)
    }

    @Test
    fun `跨径为负返回负值错误码`() {
        val result = host.classify(-8.0)
        assertEquals(ArchbridgeStepResult.ERR_NEGATIVE, result.code)
    }

    @Test
    fun `零跨径落入小跨阶`() {
        val result = host.classify(0.0)
        assertEquals(0, result.stepIndex)
    }

    @Test
    fun `同批重复落阶结果一致满足幂等`() {
        val first = host.classify(88.0)
        val second = host.classify(88.0)
        assertEquals(first.stepIndex, second.stepIndex)
        assertEquals(first.label, second.label)
    }

    @Test
    fun `极大有限跨径落入特跨阶`() {
        val result = host.classify(5000.0)
        assertEquals(4, result.stepIndex)
        assertTrue(result.upperBound.isInfinite())
    }

    @Test
    fun `极微小跨径落入小跨阶`() {
        val result = host.classify(1e-6)
        assertEquals(0, result.stepIndex)
    }

    @Test
    fun `Input 重载与标量入口同口径`() {
        val result = host.classify(ArchbridgeStepInput(10.0))
        assertEquals(0, result.stepIndex)
        assertEquals("小跨", result.label)
    }

    @Test
    fun `批量落阶保留非法条目不静默丢弃`() {
        val results = host.classifyAll(listOf(10.0, 30.0, -5.0))
        assertEquals(3, results.size)
        assertEquals(2, ArchbridgeStepStats.okResults(results).size)
        assertEquals(1, ArchbridgeStepStats.errorCount(results))
    }

    @Test
    fun `阶位总数五阶全集标签对齐`() {
        assertEquals(5, host.bandCount())
        val bands = host.allBands()
        assertEquals(5, bands.size)
        assertEquals("小跨", bands[0].label)
        assertEquals("特跨", bands[4].label)
    }

    @Test
    fun `阶位描述区间端点与越界兜底`() {
        val first = host.bandDescriptor(0)
        assertEquals(0.0, first.lowerBound, 1e-9)
        assertEquals(20.0, first.upperBound, 1e-9)
        val unknown = host.bandDescriptor(-1)
        assertEquals("未知", unknown.label)
        val over = host.bandDescriptor(5)
        assertEquals(-1, over.index)
    }

    @Test
    fun `contains 按左闭右开判定越界阶判否`() {
        assertTrue(host.contains(1, 30.0))
        assertTrue(host.contains(1, 20.0))
        assertFalse(host.contains(0, 20.0))
        assertFalse(host.contains(99, 30.0))
        assertFalse(host.contains(1, Double.NaN))
    }

    @Test
    fun `中点有限阶取均值特跨取三倍下界`() {
        assertEquals(10.0, host.midpoint(0), 1e-9)
        assertEquals(35.0, host.midpoint(1), 1e-9)
        assertEquals(900.0, host.midpoint(4), 1e-9)
    }

    @Test
    fun `相邻阶位端点阶对应侧为空`() {
        assertEquals(null to 1, host.adjacent(0))
        assertEquals(3 to null, host.adjacent(4))
        assertEquals(1 to 3, host.adjacent(2))
        assertEquals(null to null, host.adjacent(-1))
    }

    @Test
    fun `阶位有效性与首末阶判定`() {
        assertTrue(host.isBandIndexValid(0))
        assertTrue(host.isBandIndexValid(4))
        assertFalse(host.isBandIndexValid(-1))
        assertFalse(host.isBandIndexValid(5))
        assertTrue(host.isFirstBand(0))
        assertFalse(host.isFirstBand(1))
        assertTrue(host.isLastBand(4))
        assertFalse(host.isLastBand(3))
    }

    @Test
    fun `标签直读非法回退未知说明越界回退通用`() {
        assertEquals("中跨", host.labelOf(30.0))
        assertEquals("未知", host.labelOf(Double.NaN))
        assertEquals("田间与人行小桥，构造简单", host.describeBand(0))
        assertEquals("阶位无法识别", host.describeBand(-1))
    }

    @Test
    fun `describe 拼标签区间失败走错误文案`() {
        assertEquals("中跨｜[20.0, 50.0) 米", host.describe(host.classify(30.0)))
        assertEquals("特跨｜[300.0, ∞) 米", host.describe(host.classify(400.0)))
        assertEquals("未通过分阶校验：跨径非有限", host.describe(host.classify(Double.NaN)))
    }

    @Test
    fun `统计件五阶计数分布最大最小平均`() {
        val results = host.classifyAll(listOf(10.0, 30.0, 80.0, -5.0, 200.0))
        assertEquals(listOf(1, 1, 1, 1, 0), ArchbridgeStepStats.countByStep(results))
        assertEquals(1, ArchbridgeStepStats.distribution(results)["小跨"])
        assertEquals(200.0, ArchbridgeStepStats.largestSpan(results), 1e-9)
        assertEquals(10.0, ArchbridgeStepStats.smallestSpan(results), 1e-9)
        assertEquals(80.0, ArchbridgeStepStats.averageSpan(results), 1e-9)
        assertEquals(10.0 to 200.0, ArchbridgeStepStats.spanRange(results))
        assertEquals(0, ArchbridgeStepStats.dominantStep(results))
        assertEquals(1, ArchbridgeStepStats.maxCountPerStep(results))
        assertEquals(listOf(4), ArchbridgeStepStats.emptySteps(results))
        assertEquals(listOf(10.0, 30.0, 80.0, 200.0), ArchbridgeStepStats.okSpanList(results))
        assertEquals(listOf("跨径不能为负"), ArchbridgeStepStats.distinctErrorMessages(results))
    }

    @Test
    fun `统计件逐阶最大值平均与占比空缺刻度`() {
        val results = host.classifyAll(listOf(10.0, 30.0, 80.0, 200.0))
        assertEquals(listOf(10.0, 30.0, 80.0, 200.0, null), ArchbridgeStepStats.largestPerStep(results))
        assertEquals(listOf(10.0, 30.0, 80.0, 200.0, null), ArchbridgeStepStats.averageSpanPerStep(results))
        assertEquals(0.25, ArchbridgeStepStats.shareByStep(results)["小跨"]!!, 1e-9)
        assertEquals(0.0, ArchbridgeStepStats.shareByStep(results)["特跨"]!!, 1e-9)
    }

    @Test
    fun `统计件空表回退零值主导阶负一`() {
        val empty = emptyList<ArchbridgeStepResult>()
        assertEquals(0.0, ArchbridgeStepStats.largestSpan(empty), 1e-9)
        assertEquals(0.0, ArchbridgeStepStats.averageSpan(empty), 1e-9)
        assertEquals(-1, ArchbridgeStepStats.dominantStep(empty))
        assertEquals(0, ArchbridgeStepStats.maxCountPerStep(empty))
        assertEquals(listOf(0, 1, 2, 3, 4), ArchbridgeStepStats.emptySteps(empty))
        val summary = ArchbridgeStepStats.summarize(empty)
        assertEquals(0, summary.total)
        assertEquals(0, summary.errorCount)
    }

    @Test
    fun `汇总件成败拆分与主导阶`() {
        val results = host.classifyAll(listOf(10.0, 30.0, 80.0, -5.0, 200.0))
        val summary = ArchbridgeStepStats.summarize(results)
        assertEquals(5, summary.total)
        assertEquals(4, summary.okCount)
        assertEquals(1, summary.errorCount)
        assertEquals(0, summary.dominantStep)
    }
}
