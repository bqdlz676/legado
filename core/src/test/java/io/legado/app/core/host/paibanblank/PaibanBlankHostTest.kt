package io.legado.app.core.host.paibanblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PaibanBlankHost 单元测试：六种空态兜底、总路由优先级、
 * 0/NaN/极巨/极微边界、幂等、空态统计。JUnit4。
 */
class PaibanBlankHostTest {

    private val host = PaibanBlankHost()
    private val stats = PaibanBlankStats()

    /** 空舞姿：三项回落默认值，标记已修复。 */
    @Test
    fun emptyPoseFallsBackToDefaults() {
        val o = host.fromEmptyPose()
        assertEquals(PaibanBlankKind.EMPTY_POSE, o.kind)
        assertEquals(120.0, o.sleeveLen, 1.0E-12)
        assertEquals(0.0, o.tiltDeg, 1.0E-12)
        assertEquals(30.0, o.step, 1.0E-12)
        assertTrue(o.recovered)
        assertFalse(o.ok)
    }

    /** 零袖长：袖长回落默认，其余入参保留。 */
    @Test
    fun zeroSleeveFallback() {
        val o = host.fromZeroSleeve(15.0, 20.0)
        assertEquals(PaibanBlankKind.ZERO_SLEEVE, o.kind)
        assertEquals(120.0, o.sleeveLen, 1.0E-12)
        assertEquals(15.0, o.tiltDeg, 1.0E-12)
        assertEquals(20.0, o.step, 1.0E-12)
    }

    /** 负步距：步距回落 0，袖长与倾角保留。 */
    @Test
    fun negativeStepFallback() {
        val o = host.fromNegativeStep(90.0, 10.0)
        assertEquals(PaibanBlankKind.NEGATIVE_STEP, o.kind)
        assertEquals(0.0, o.step, 1.0E-12)
        assertEquals(90.0, o.sleeveLen, 1.0E-12)
    }

    /** 全 NaN：三项全部回落默认值。 */
    @Test
    fun allNaNFallback() {
        val o = host.fromAllNaN()
        assertEquals(PaibanBlankKind.ALL_NAN, o.kind)
        assertEquals(120.0, o.sleeveLen, 1.0E-12)
        assertTrue(o.recovered)
    }

    /** 正极巨：夹取到正上限。 */
    @Test
    fun hugePositiveClamped() {
        val o = host.fromHuge(2.0E9, 10.0, 20.0)
        assertEquals(PaibanBlankKind.HUGE, o.kind)
        assertEquals(5000.0, o.sleeveLen, 1.0E-12)
        assertEquals(10.0, o.tiltDeg, 1.0E-12)
    }

    /** 负极巨：夹取到负上限。 */
    @Test
    fun hugeNegativeClamped() {
        val o = host.fromHuge(100.0, -3.0E9, 20.0)
        assertEquals(-5000.0, o.tiltDeg, 1.0E-12)
    }

    /** 极微：小于阈值的非零项按 0 处理。 */
    @Test
    fun tinyValuesZeroed() {
        val o = host.fromTiny(1.0E-10, 5.0E-10, 30.0)
        assertEquals(PaibanBlankKind.TINY, o.kind)
        assertEquals(0.0, o.sleeveLen, 1.0E-12)
        assertEquals(0.0, o.tiltDeg, 1.0E-12)
        assertEquals(30.0, o.step, 1.0E-12)
    }

    /** 路由：三项全 NaN 命中全 NaN 分支，优先级最高。 */
    @Test
    fun guardAllNaNRoute() {
        val o = host.guard(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(PaibanBlankKind.ALL_NAN, o.kind)
    }

    /** 路由：极巨优先于负步距拦截。 */
    @Test
    fun guardHugeBeforeNegative() {
        val o = host.guard(2.0E9, 0.0, -5.0)
        assertEquals(PaibanBlankKind.HUGE, o.kind)
    }

    /** 路由：负步距命中负步距分支。 */
    @Test
    fun guardNegativeStepRoute() {
        val o = host.guard(100.0, 0.0, -8.0)
        assertEquals(PaibanBlankKind.NEGATIVE_STEP, o.kind)
        assertEquals(0.0, o.step, 1.0E-12)
    }

    /** 路由：零袖长命中零袖长分支。 */
    @Test
    fun guardZeroSleeveRoute() {
        val o = host.guard(0.0, 10.0, 20.0)
        assertEquals(PaibanBlankKind.ZERO_SLEEVE, o.kind)
    }

    /** 路由：极微命中极微分支。 */
    @Test
    fun guardTinyRoute() {
        val o = host.guard(100.0, 2.0E-10, 20.0)
        assertEquals(PaibanBlankKind.TINY, o.kind)
    }

    /** 路由：正常有限值记有效，不触发兜底。 */
    @Test
    fun guardValidPassesThrough() {
        val o = host.guard(100.0, 20.0, 30.0)
        assertTrue(o.ok)
        assertFalse(o.recovered)
        assertEquals(100.0, o.sleeveLen, 1.0E-12)
    }

    /** 批量路由：顺序保持，逐条独立兜底。 */
    @Test
    fun guardAllKeepsOrder() {
        val inputs = listOf(
            Triple(100.0, 0.0, 20.0),
            Triple(Double.NaN, Double.NaN, Double.NaN),
            Triple(0.0, 0.0, 0.0)
        )
        val outs = host.guardAll(inputs)
        assertEquals(3, outs.size)
        assertTrue(outs[0].ok)
        assertEquals(PaibanBlankKind.ALL_NAN, outs[1].kind)
        assertEquals(PaibanBlankKind.ZERO_SLEEVE, outs[2].kind)
    }

    /** 空批次统计：全零确定对象。 */
    @Test
    fun emptySummaryZeroed() {
        val s = stats.summarize(emptyList())
        assertTrue(s.isEmpty)
        assertEquals(0, s.total)
        assertEquals(0.0, s.recoveredRatio, 1.0E-12)
    }

    /** 统计：类别分桶、修复率与有效率口径一致。 */
    @Test
    fun summaryBucketsAndRatio() {
        val outs = host.guardAll(
            listOf(
                Triple(100.0, 0.0, 20.0),
                Triple(0.0, 0.0, 20.0),
                Triple(100.0, 0.0, -5.0)
            )
        )
        val s = stats.summarize(outs)
        assertEquals(3, s.total)
        assertEquals(1, s.validCount)
        assertEquals(2, s.recoveredCount)
        assertEquals(2.0 / 3.0, s.recoveredRatio, 1.0E-12)
        assertEquals(1, stats.countOf(s, PaibanBlankKind.ZERO_SLEEVE))
    }

    /** 幂等：同一入参连路由两次，类别与归一化值一致。 */
    @Test
    fun guardIdempotent() {
        val a = host.guard(0.0, 10.0, -3.0)
        val b = host.guard(0.0, 10.0, -3.0)
        assertEquals(a.kind, b.kind)
        assertEquals(a.step, b.step, 1.0E-12)
        assertEquals(a.sleeveLen, b.sleeveLen, 1.0E-12)
    }

    /** 错误码释义：六类与有效码均有确定文案，未知码回落通用。 */
    @Test
    fun explainCodes() {
        assertEquals("有效", host.explain(PaibanBlankCode.OK))
        assertEquals("极巨", host.explain(PaibanBlankKind.HUGE.code))
        assertEquals("未知空态", host.explain(404))
    }

    /** 兜底压力档位：修复率高低分别落档。 */
    @Test
    fun pressureLabelBands() {
        assertEquals("无兜底压力", stats.pressureLabel(0.0))
        assertEquals("轻度兜底", stats.pressureLabel(0.2))
        assertEquals("中度兜底", stats.pressureLabel(0.5))
        assertEquals("重度兜底", stats.pressureLabel(0.9))
    }

    /** 码反查类别：已知码命中标签，未知码返回通用文案。 */
    @Test
    fun labelOfCodeKnownAndUnknown() {
        assertEquals("负步距", stats.labelOfCode(PaibanBlankKind.NEGATIVE_STEP.code))
        assertEquals("未知空态", stats.labelOfCode(999))
    }

    /** 报告打包、默认三元组、预检与归一化三者口径一致。 */
    @Test
    fun reportDefaultsPrecheckNormalized() {
        assertEquals(Triple(120.0, 0.0, 30.0), host.defaults())

        assertEquals(PaibanBlankKind.TINY, host.precheck(100.0, 2.0E-10, 30.0))
        assertEquals(null, host.precheck(100.0, 20.0, 30.0))

        val norm = host.normalized(0.0, 10.0, 20.0)
        assertEquals(120.0, norm.first, 1.0E-12)
        assertEquals(10.0, norm.second, 1.0E-12)
        assertEquals(20.0, norm.third, 1.0E-12)

        val outcome = host.guard(100.0, 20.0, 30.0)
        val report = host.reportOf(outcome)
        assertEquals(PaibanBlankKind.EMPTY_POSE, report.kind)
        assertEquals(0, report.code)
        assertEquals(Triple(100.0, 20.0, 30.0), report.normalized)
    }

    /** 统计辅助函数：最高分桶、修复清单、压力分与类别序列口径一致。 */
    @Test
    fun statsHelpersMirrorOutcomes() {
        val outs = host.guardAll(
            listOf(
                Triple(100.0, 0.0, 20.0),
                Triple(0.0, 0.0, 20.0),
                Triple(100.0, 0.0, -5.0)
            )
        )
        val summary = stats.summarize(outs)
        assertEquals(1, summary.validCount)
        assertEquals(2, summary.recoveredCount)
        assertEquals(1.0 / 3.0, summary.validRatio, 1.0E-12)
        assertTrue(stats.worstKind(summary) != null)
        assertEquals(2, stats.recoveredOutcomes(outs).size)
        assertEquals(2.0 / 3.0, stats.pressureScore(summary), 1.0E-12)
        assertEquals(listOf(null, PaibanBlankKind.ZERO_SLEEVE, PaibanBlankKind.NEGATIVE_STEP), stats.kindSequence(outs))
        assertEquals("零袖长", stats.kindLabel(PaibanBlankKind.ZERO_SLEEVE))
    }
}
