package io.legado.app.core.scrollletter

import io.legado.app.core.scrollletter.axis.AxisCurvePreset
import io.legado.app.core.scrollletter.axis.AxisStage
import io.legado.app.core.scrollletter.axis.ScrollAxisLayout
import io.legado.app.core.scrollletter.axis.ScrollAxisSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ScrollAxisLayout] 卷轴横轴决策单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：进度折算、三种曲线形状、回弹三相位、行程叠加、各规格闸、
 * 确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class AxisTest {

    /** 标准规格：总行程 20 格，时长 1000ms，回弹 2 格（未超 25% 比例上限）。 */
    private fun spec(
        travel: Float = 20f,
        duration: Long = 1000L,
        overshoot: Float = 2f,
    ) = ScrollAxisSpec(travel, duration, overshoot)

    @Test
    fun `标准规格落定快照回传规格原值`() {
        // 红点：规格原值被改写或漏回传，三项相等断言会红。
        val result = ScrollAxisLayout.plan(spec(), AxisCurvePreset.LINEAR, nowMs = 500L, startMs = 0L)
        assertTrue(result is io.legado.app.core.scrollletter.axis.AxisResult.Laid)
        val laid = result as io.legado.app.core.scrollletter.axis.AxisResult.Laid
        assertEquals(20f, laid.snapshot.spec.totalTravelCells, 1e-6f)
        assertEquals(1000L, laid.snapshot.spec.durationMs)
        assertEquals(2f, laid.snapshot.spec.overshootCells, 1e-6f)
    }

    @Test
    fun `未到端进度按已耗时长比时长折算`() {
        // 红点：进度按曲线占比误算或未钳制，progress 断言会红。
        val laid = ScrollAxisLayout.plan(spec(), AxisCurvePreset.LINEAR, 500L, 0L)
            as io.legado.app.core.scrollletter.axis.AxisResult.Laid
        assertEquals(0.5f, laid.snapshot.progress, 1e-6f)
    }

    @Test
    fun `匀速曲线占比等于进度`() {
        // 红点：匀速分支被叠入缓动形状，eased 断言会红。
        val laid = ScrollAxisLayout.plan(spec(), AxisCurvePreset.LINEAR, 500L, 0L)
            as io.legado.app.core.scrollletter.axis.AxisResult.Laid
        assertEquals(0.5f, laid.snapshot.easedFraction, 1e-6f)
    }

    @Test
    fun `先快后缓中点占比高于匀速`() {
        // 红点：EASE_OUT 形状写成先慢后快或匀速，高低比较断言会红。
        val linear = ScrollAxisLayout.plan(spec(), AxisCurvePreset.LINEAR, 500L, 0L)
            as io.legado.app.core.scrollletter.axis.AxisResult.Laid
        val out = ScrollAxisLayout.plan(spec(), AxisCurvePreset.EASE_OUT, 500L, 0L)
            as io.legado.app.core.scrollletter.axis.AxisResult.Laid
        assertTrue(out.snapshot.easedFraction > linear.snapshot.easedFraction)
    }

    @Test
    fun `两端缓曲线中点占比恰为一半`() {
        // 红点：EASE_IN_OUT 中点偏离 0.5，smoothstep 形状断言会红。
        val laid = ScrollAxisLayout.plan(spec(), AxisCurvePreset.EASE_IN_OUT, 500L, 0L)
            as io.legado.app.core.scrollletter.axis.AxisResult.Laid
        assertEquals(0.5f, laid.snapshot.easedFraction, 1e-6f)
    }

    @Test
    fun `未到端相位展开中回弹量为零`() {
        // 红点：未到端即叠加回弹，或相位判错，相位 / 回弹断言会红。
        val laid = ScrollAxisLayout.plan(spec(), AxisCurvePreset.LINEAR, 400L, 0L)
            as io.legado.app.core.scrollletter.axis.AxisResult.Laid
        assertEquals(AxisStage.ROLLING, laid.snapshot.stage)
        assertEquals(0f, laid.snapshot.reboundCells, 1e-6f)
    }

    @Test
    fun `到端瞬时处于回弹中回弹量取满量`() {
        // 红点：到端即判落定，或回弹量被衰减为 0，相位 / 回弹断言会红。
        val laid = ScrollAxisLayout.plan(spec(), AxisCurvePreset.LINEAR, 1000L, 0L)
            as io.legado.app.core.scrollletter.axis.AxisResult.Laid
        assertEquals(AxisStage.REBOUNDING, laid.snapshot.stage)
        assertEquals(2f, laid.snapshot.reboundCells, 1e-6f)
    }

    @Test
    fun `回弹窗口结束相位落定回弹量归零`() {
        // 红点：窗口结束后残留回弹或相位仍在回弹中，相位 / 回弹断言会红。
        val laid = ScrollAxisLayout.plan(spec(), AxisCurvePreset.LINEAR, 1400L, 0L)
            as io.legado.app.core.scrollletter.axis.AxisResult.Laid
        assertEquals(AxisStage.SETTLED, laid.snapshot.stage)
        assertEquals(0f, laid.snapshot.reboundCells, 1e-6f)
    }

    @Test
    fun `回弹中行程为总行程加剩余回弹`() {
        // 红点：回弹相位行程漏加剩余回弹，travel 断言会红。
        val laid = ScrollAxisLayout.plan(spec(), AxisCurvePreset.LINEAR, 1150L, 0L)
            as io.legado.app.core.scrollletter.axis.AxisResult.Laid
        // afterEnd=150ms，剩余回弹 = 2 × (1 - 150/300) = 1 格；行程 = 20 + 1 = 21。
        assertEquals(21f, laid.snapshot.travelCells, 1e-6f)
    }

    @Test
    fun `总行程非正走数据不足分支`() {
        // 红点：零行程被按 0 行程静默推演，分支断言会红。
        val result = ScrollAxisLayout.plan(spec(travel = 0f), AxisCurvePreset.LINEAR, 100L, 0L)
        assertTrue(result is io.legado.app.core.scrollletter.axis.AxisResult.InsufficientData)
    }

    @Test
    fun `时长非正走数据不足分支`() {
        // 红点：零时长被猜默认时长继续推演，分支断言会红。
        val result = ScrollAxisLayout.plan(spec(duration = 0L), AxisCurvePreset.LINEAR, 100L, 0L)
        assertTrue(result is io.legado.app.core.scrollletter.axis.AxisResult.InsufficientData)
    }

    @Test
    fun `回弹量为负走数据不足分支`() {
        // 红点：负回弹被钳成 0 静默兜底，分支断言会红。
        val result = ScrollAxisLayout.plan(spec(overshoot = -1f), AxisCurvePreset.LINEAR, 100L, 0L)
        assertTrue(result is io.legado.app.core.scrollletter.axis.AxisResult.InsufficientData)
    }

    @Test
    fun `回弹量超比例上限走数据不足分支`() {
        // 红点：超比例回弹被硬钳到上限继续推演，分支断言会红。
        val result = ScrollAxisLayout.plan(spec(overshoot = 6f), AxisCurvePreset.LINEAR, 100L, 0L)
        assertTrue(result is io.legado.app.core.scrollletter.axis.AxisResult.InsufficientData)
    }

    @Test
    fun `当前时刻早于起始时刻走数据不足分支`() {
        // 红点：时钟回拨被钳成 0 时长继续推演，分支断言会红。
        val result = ScrollAxisLayout.plan(spec(), AxisCurvePreset.LINEAR, nowMs = 0L, startMs = 100L)
        assertTrue(result is io.legado.app.core.scrollletter.axis.AxisResult.InsufficientData)
    }

    @Test
    fun `同输入两次推演逐位一致确定性可复现`() {
        // 红点：推演混入随机抖动导致两次结果发散，相等断言会红。
        val first = ScrollAxisLayout.plan(spec(), AxisCurvePreset.EASE_OUT, 600L, 0L)
        val second = ScrollAxisLayout.plan(spec(), AxisCurvePreset.EASE_OUT, 600L, 0L)
        assertEquals(first, second)
    }
}
