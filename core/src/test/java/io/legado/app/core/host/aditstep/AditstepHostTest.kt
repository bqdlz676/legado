package io.legado.app.core.host.aditstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 开采分阶宿主测试：覆盖五阶正常落阶、边界归属、非法入参、幂等、空态与统计分布。
 */
class AditstepHostTest {

    private val host = AditstepHost()
    private val stats = AditstepStats()

    @Test
    fun openPit_normalDepth() {
        // 5 米属露天阶，非抵界
        val result = host.classify(5.0)
        assertTrue(result.isOk)
        assertEquals(MineStep.OPEN_PIT, result.step)
        assertFalse(result.isBoundary)
    }

    @Test
    fun openPit_boundaryTen_inclusive() {
        // 10 米是露天阶上界，按约定归低一阶（露天），并标记抵界
        val result = host.classify(10.0)
        assertEquals(MineStep.OPEN_PIT, result.step)
        assertTrue(result.isBoundary)
    }

    @Test
    fun shallow_eleven() {
        // 11 米越过露天上界，落浅井阶
        val result = host.classify(11.0)
        assertEquals(MineStep.SHALLOW_SHAFT, result.step)
    }

    @Test
    fun shallow_boundaryForty_inclusive() {
        // 40 米归浅井阶上界，不进斜巷
        val result = host.classify(40.0)
        assertEquals(MineStep.SHALLOW_SHAFT, result.step)
        assertTrue(result.isBoundary)
    }

    @Test
    fun inclined_fortyOne() {
        // 41 米落斜巷阶
        val result = host.classify(41.0)
        assertEquals(MineStep.INCLINED_ADIT, result.step)
    }

    @Test
    fun inclined_boundaryHundred() {
        // 100 米归斜巷阶上界，不进竖井
        val result = host.classify(100.0)
        assertEquals(MineStep.INCLINED_ADIT, result.step)
        assertTrue(result.isBoundary)
    }

    @Test
    fun vertical_hundredOne() {
        // 101 米落竖井阶
        val result = host.classify(101.0)
        assertEquals(MineStep.VERTICAL_SHAFT, result.step)
    }

    @Test
    fun vertical_boundaryThreeHundred() {
        // 300 米归竖井阶上界，不进深井
        val result = host.classify(300.0)
        assertEquals(MineStep.VERTICAL_SHAFT, result.step)
        assertTrue(result.isBoundary)
    }

    @Test
    fun deep_threeHundredOne() {
        // 301 米落深井阶
        val result = host.classify(301.0)
        assertEquals(MineStep.DEEP_SHAFT, result.step)
    }

    @Test
    fun deep_hugeDepth() {
        // 极深深度仍落深井阶，不抛异常
        val result = host.classify(99999.0)
        assertEquals(MineStep.DEEP_SHAFT, result.step)
        assertFalse(result.isBoundary)
    }

    @Test
    fun negativeDepth_error2002() {
        // 负深度记 2002，兜底为露天阶但标记无效
        val result = host.classify(-3.0)
        assertFalse(result.isOk)
        assertEquals(2002, result.errorCode)
        assertEquals(MineStep.OPEN_PIT, result.step)
    }

    @Test
    fun nanDepth_error2001() {
        // NaN 深度记 2001，不允许 NaN 流进分阶比较
        val result = host.classify(Double.NaN)
        assertEquals(2001, result.errorCode)
    }

    @Test
    fun boundaryFlag_atTen_true() {
        // 抵界标志只在上界处为真
        assertTrue(host.classify(10.0).isBoundary)
    }

    @Test
    fun nonBoundary_depthTwenty_false() {
        // 阶内中段深度不抵界
        assertFalse(host.classify(20.0).isBoundary)
    }

    @Test
    fun classifyTwice_isIdempotent() {
        // 幂等：同一深度两次落阶，阶别与抵界标志一致
        val first = host.classify(42.0)
        val second = host.classify(42.0)
        assertEquals(first.step, second.step)
        assertEquals(first.isBoundary, second.isBoundary)
        assertEquals(first.errorCode, second.errorCode)
    }

    @Test
    fun stats_distributionCounts() {
        // 六段覆盖五阶与四处抵界：露天 2、浅井 1、斜巷 1、竖井 1、深井 1
        val results = host.classifyAll(listOf(5.0, 10.0, 40.0, 100.0, 300.0, 301.0))
        val summary = stats.summarize(results)
        assertEquals(6, summary.total)
        assertEquals(2, summary.openPitCount)
        assertEquals(1, summary.shallowCount)
        assertEquals(1, summary.inclinedCount)
        assertEquals(1, summary.verticalCount)
        assertEquals(1, summary.deepCount)
        assertEquals(4, summary.boundaryCount)
    }

    @Test
    fun stats_emptySafe() {
        // 空清单：全零统计，极值与均值为 0.0，不抛异常
        val summary = stats.empty()
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.averageDepth, 1e-9)
    }

    @Test
    fun labelOf_roundTrip() {
        // 阶码反查：已知码取回阶名，未知码返回空串而不抛异常
        assertEquals("斜巷", host.labelOf("inclined_adit"))
        assertEquals("", host.labelOf("no_such_step"))
    }

    // 阶序反查与边界点、阶名清单取固定值。
    @Test
    fun orderAndBoundaryPoints() {
        assertEquals(0, host.orderOf("open_pit"))
        assertEquals(3, host.orderOf("vertical_shaft"))
        assertEquals(-1, host.orderOf("no_such_step"))
        assertEquals(listOf(10.0, 40.0, 100.0, 300.0), host.boundaryPoints())
        assertEquals(listOf("露天", "浅井", "斜巷", "竖井", "深井"), host.allStepLabels())
    }

    // 区间写法与中值深度：深井无上界取下界代表。
    @Test
    fun rangeTextAndMidpoint() {
        assertEquals("0–10 米", host.rangeText(MineStep.OPEN_PIT))
        assertEquals("300 米以上", host.rangeText(MineStep.DEEP_SHAFT))
        assertEquals(5.0, host.midpoint(MineStep.OPEN_PIT), 1e-9)
        assertEquals(25.0, host.midpoint(MineStep.SHALLOW_SHAFT), 1e-9)
        assertEquals(300.0, host.midpoint(MineStep.DEEP_SHAFT), 1e-9)
    }

    // 深浅对照：有效条目比出左右；含无效条目回落 tie。
    @Test
    fun compareByDepthOrders() {
        val left = host.classify(40.0)
        val right = host.classify(20.0)
        val cmp = host.compareByDepth(left, right)
        assertEquals(20.0, cmp.depthGap, 1e-9)
        assertEquals("left", cmp.deeperId)
        val bad = host.classify(Double.NaN)
        assertEquals("tie", host.compareByDepth(bad, right).deeperId)
    }

    // 深度有效性：有限非负为真，负值与非有限为假。
    @Test
    fun isValidDepthGuards() {
        assertTrue(host.isValidDepth(5.0))
        assertFalse(host.isValidDepth(-1.0))
        assertFalse(host.isValidDepth(Double.NaN))
        assertFalse(host.isValidDepth(Double.POSITIVE_INFINITY))
    }

    // 区间相交阶别：0–100 覆盖前三阶；端点闭交，竖井下界 100 与查询上界 100 相接，故竖井一并入列；
    // 200–250 仅竖井；逆序区间空表。
    @Test
    fun stepsInRangeIntersects() {
        assertEquals(
            listOf(MineStep.OPEN_PIT, MineStep.SHALLOW_SHAFT, MineStep.INCLINED_ADIT, MineStep.VERTICAL_SHAFT),
            host.stepsInRange(0.0, 100.0)
        )
        assertEquals(listOf(MineStep.VERTICAL_SHAFT), host.stepsInRange(200.0, 250.0))
        assertTrue(host.stepsInRange(5.0, 3.0).isEmpty())
    }

    // 缩写码与描述文案。
    @Test
    fun shortCodeAndDescribe() {
        assertEquals("inclined", host.shortCode(MineStep.INCLINED_ADIT))
        assertEquals("浅井阶，深 20.0 米", host.describe(host.classify(20.0)))
        assertTrue(host.describe(host.classify(Double.NaN)).startsWith("落阶未通过"))
    }

    // 模型阶序比较与抵界判定。
    @Test
    fun modelStepOrderAndBoundary() {
        assertTrue(MineStep.OPEN_PIT.isAtUpperBound(10.0))
        assertFalse(MineStep.OPEN_PIT.isAtUpperBound(5.0))
        assertTrue(MineStep.OPEN_PIT.shallowerThan(MineStep.DEEP_SHAFT))
        assertFalse(MineStep.DEEP_SHAFT.shallowerThan(MineStep.OPEN_PIT))
    }

    // 统计批次：极值、均值、主导阶、浅阶占比、深度档位与摘要文案。
    @Test
    fun statsBatchDerivedValues() {
        val results = host.classifyAll(listOf(5.0, 10.0, 40.0, 100.0, 300.0, 301.0))
        val summary = stats.summarize(results)
        assertEquals(6, stats.validCount(summary))
        assertEquals(5.0, summary.minDepth, 1e-9)
        assertEquals(301.0, summary.maxDepth, 1e-9)
        assertEquals(126.0, summary.averageDepth, 1e-9)
        assertEquals(4.0 / 6.0, summary.boundaryRatio, 1e-9)
        assertEquals(0.0, summary.invalidRatio, 1e-9)
        assertEquals("露天", stats.dominantStep(summary))
        assertTrue(stats.distributionText(summary).contains("露天 2"))
        assertFalse(stats.isShallowDominated(summary))
        assertEquals("深部", stats.depthBand(summary))
        assertTrue(stats.validDepthText(summary).contains("126.00"))
        assertEquals(2, host.countByStep(results)[MineStep.OPEN_PIT])
        val one = stats.summarizeOne(host.classify(5.0))
        assertEquals(1, one.total)
        assertEquals(1, one.openPitCount)
    }

    @Test
    fun compareByDepthRightAndTie() {
        val left = host.classify(20.0)
        val right = host.classify(40.0)
        val cmp = host.compareByDepth(left, right)
        assertEquals(-20.0, cmp.depthGap, 1e-9)
        assertEquals("right", cmp.deeperId)
        assertEquals("tie", host.compareByDepth(left, host.classify(20.0)).deeperId)
    }

    @Test
    fun invalidMixedSummaryRatios() {
        val results = host.classifyAll(listOf(5.0, -3.0, Double.NaN))
        val summary = stats.summarize(results)
        assertEquals(3, summary.total)
        assertEquals(2, summary.invalidCount)
        assertEquals(1, stats.validCount(summary))
        assertEquals(2.0 / 3.0, summary.invalidRatio, 1e-9)
        assertEquals(5.0, summary.minDepth, 1e-9)
        assertEquals(5.0, summary.averageDepth, 1e-9)
        val allInvalid = stats.summarize(listOf(host.classify(Double.NaN), host.classify(-1.0)))
        assertEquals("", stats.dominantStep(allInvalid))
    }

    @Test
    fun shallowDominatedAndDepthBands() {
        val shallow = stats.summarize(host.classifyAll(listOf(5.0, 10.0)))
        assertTrue(stats.isShallowDominated(shallow))
        assertEquals("浅部", stats.depthBand(shallow))
        val middle = stats.summarize(host.classifyAll(listOf(20.0, 60.0)))
        assertEquals("中部", stats.depthBand(middle))
        assertEquals("无有效深度", stats.validDepthText(stats.empty()))
    }

    @Test
    fun infiniteDepthError2001() {
        assertEquals(2001, host.classify(Double.POSITIVE_INFINITY).errorCode)
    }
}
