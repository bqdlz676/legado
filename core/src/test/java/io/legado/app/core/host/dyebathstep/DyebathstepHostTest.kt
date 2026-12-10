package io.legado.app.core.host.dyebathstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * dyebathstep 测试：覆盖五阶落阶、四条边界归属（归高阶）、0/负/NaN/Inf、幂等与空态汇总。
 */
class DyebathstepHostTest {

    private val host = DyebathstepHost()

    /** 0 次：布未下缸，落制靛备料档 */
    @Test
    fun `零次落制靛`() {
        val r = host.classify(0)
        assertEquals(DyeStage.INDIGO_MAKING, r.stage)
        assertEquals("备料档", r.tier)
    }

    /** 边界 1：恰满 1 次归高阶建缸，不归制靛 */
    @Test
    fun `边界一次归建缸`() {
        val r = host.classify(1)
        assertEquals(DyeStage.VAT_BUILDING, r.stage)
        assertTrue(r.boundaryHit)
    }

    /** 2 次：仍在建缸试缸档区间内 */
    @Test
    fun `两次落建缸`() {
        assertEquals(DyeStage.VAT_BUILDING, host.classify(2).stage)
    }

    /** 边界 3：恰满 3 次归高阶初染，不归建缸 */
    @Test
    fun `边界三次归初染`() {
        val r = host.classify(3)
        assertEquals(DyeStage.FIRST_DYE, r.stage)
        assertTrue(r.boundaryHit)
    }

    /** 5 次：初染短染档区间内 */
    @Test
    fun `五次落初染`() {
        assertEquals(DyeStage.FIRST_DYE, host.classify(5).stage)
    }

    /** 边界 6：恰满 6 次归高阶复染，不归初染 */
    @Test
    fun `边界六次归复染`() {
        val r = host.classify(6)
        assertEquals(DyeStage.RE_DYE, r.stage)
        assertTrue(r.boundaryHit)
    }

    /** 10 次：复染常染档区间内 */
    @Test
    fun `十次落复染`() {
        assertEquals(DyeStage.RE_DYE, host.classify(10).stage)
    }

    /** 边界 11：恰满 11 次归高阶固色，不归复染 */
    @Test
    fun `边界十一次归固色`() {
        val r = host.classify(11)
        assertEquals(DyeStage.FIXING, r.stage)
        assertTrue(r.boundaryHit)
    }

    /** 15 次：超过固色边界，仍在固色深染档 */
    @Test
    fun `十五次落固色`() {
        assertEquals(DyeStage.FIXING, host.classify(15).stage)
    }

    /** 非法入参：负数次数回负数码，不落工艺阶 */
    @Test
    fun `负数次数判非法`() {
        val r = host.classify(-4)
        assertEquals(StepCode.NEGATIVE, r.errorCode)
        assertFalse(r.boundaryHit)
    }

    /** 脏值：NaN 次数回脏值码 */
    @Test
    fun `NaN 次数判脏值`() {
        val r = host.classify(Double.NaN)
        assertEquals(StepCode.DIRTY_FLOAT, r.errorCode)
    }

    /** 脏值：无穷次数同样拦截，不参与区间比较 */
    @Test
    fun `无穷次数判脏值`() {
        val r = host.classify(Double.POSITIVE_INFINITY)
        assertEquals(StepCode.DIRTY_FLOAT, r.errorCode)
    }

    /** 边界命中：非边界次数不标命中 */
    @Test
    fun `非边界次数不命中`() {
        assertFalse(host.isBoundary(2.0))
        assertFalse(host.isBoundary(10.0))
        assertTrue(host.isBoundary(6.0))
    }

    /** 幂等：同一次数连判两次，阶位与边界标记一致 */
    @Test
    fun `重复落阶结果一致`() {
        val a = host.classify(7)
        val b = host.classify(7)
        assertEquals(a.stage, b.stage)
        assertEquals(a.boundaryHit, b.boundaryHit)
        assertEquals(a.errorCode, b.errorCode)
    }

    /** 空态：空列表汇总五阶计数全为 0，不抛异常 */
    @Test
    fun `空列表汇总为零`() {
        val stats = DyebathstepStats().summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.validCount)
        assertEquals(5, stats.perStage.size)
    }

    /** 分布汇总：制靛、初染、固色各一条，阶位计数对应正确 */
    @Test
    fun `混合列表阶位分布正确`() {
        val results = listOf(host.classify(0), host.classify(3), host.classify(11))
        val stats = DyebathstepStats().summarize(results)
        assertEquals(3, stats.validCount)
        assertEquals(1, DyebathstepStats().countOf(stats, DyeStage.INDIGO_MAKING))
        assertEquals(1, DyebathstepStats().countOf(stats, DyeStage.FIRST_DYE))
        assertEquals(1, DyebathstepStats().countOf(stats, DyeStage.FIXING))
    }

    /** 非法条目只进无效计数，不计入任何阶位分布 */
    @Test
    fun `非法条目不计入分布`() {
        val results = listOf(host.classify(2), host.classify(-1))
        val stats = DyebathstepStats().summarize(results)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.validCount)
        assertEquals(2.0, stats.meanDips, 1e-9)
    }

    /** 阶位档位文案：五阶各自对应既定档位名 */
    @Test
    fun `档位文案与阶位对齐`() {
        assertEquals("试缸档", DyeStage.VAT_BUILDING.tier)
        assertEquals("常染档", DyeStage.RE_DYE.tier)
        assertEquals("深染档", DyeStage.FIXING.tier)
    }

    @Test
    fun `停歇轮次标签区间与末阶判定`() {
        assertEquals(70.0, host.restMinutes(7.0), 1e-9)
        assertEquals(7, host.oxidationRounds(7.9))
        assertEquals("固色", host.stageLabel(DyeStage.FIXING))
        assertEquals("末段固着，锁色牢度", host.describe(DyeStage.FIXING))
        val fixing = host.rangeOf(DyeStage.FIXING)!!
        assertEquals(11.0, fixing.lower, 1e-9)
        assertTrue(fixing.upper == null)
        assertTrue(host.isLastStage(DyeStage.FIXING))
        assertTrue(!host.isLastStage(DyeStage.FIRST_DYE))
    }

    @Test
    fun `氧化轮次对非有限浸染次数返零`() {
        assertEquals(0, host.oxidationRounds(Double.POSITIVE_INFINITY))
        assertEquals(0, host.oxidationRounds(Double.NEGATIVE_INFINITY))
        assertEquals(0, host.oxidationRounds(Double.NaN))
    }

    @Test
    fun `完整档案工序提示与末阶文案`() {
        val profile = host.profileOf(7.0)
        assertEquals(DyeStage.RE_DYE, profile.result.stage)
        assertEquals(3, profile.stageOrder)
        assertEquals(70.0, profile.restMinutes, 1e-9)
        val hint = host.hintOf(10.0)
        assertEquals("复染", hint.current)
        assertEquals("固色", hint.next)
        assertEquals("已到末阶", host.nextStageLabel(15.0))
    }

    @Test
    fun `有效无效占比总次数末阶数边界清单各阶均值`() {
        val results = listOf(host.classify(2), host.classify(-1))
        val calc = DyebathstepStats()
        val stats = calc.summarize(results)
        // 契约补码线虚构成员：validRatio/invalidRatio 是 DyebathstepStats 计算器方法（接 stats 参数），并非 StepStats 属性；已按主源实际 API 改写，未新增主源成员。
        assertEquals(0.5, calc.validRatio(stats), 1e-9)
        assertEquals(0.5, calc.invalidRatio(stats), 1e-9)
        assertEquals(2.0, DyebathstepStats().totalDips(results), 1e-9)
        assertEquals(0, DyebathstepStats().fixingCount(stats))
        assertEquals(listOf(1.0, 3.0, 6.0, 11.0), DyebathstepStats().boundaryList())
        val avg = DyebathstepStats().averageByStage(results)
        assertEquals(2.0, avg[DyeStage.VAT_BUILDING]!!, 1e-9)
    }
}
