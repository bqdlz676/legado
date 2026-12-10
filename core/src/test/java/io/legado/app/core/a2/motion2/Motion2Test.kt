package io.legado.app.core.a2.motion2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缓动曲线与采样统计单测：锁定四型走向、进度钳制、未知型兜底、等距布点、
 * 非法点数、单点不除零、回弹越界、统计对账与空集归零。
 * 纯 JVM，无 android / ui 依赖。
 */
class Motion2Test {

    @Test
    fun `linear returns progress as value`() {
        // 断言①：线性曲线输出与进度相等。
        val eval = Eases.evaluate(EaseType.LINEAR, 0.4)
        assertEquals(0.4, eval.value, 1e-9)
        assertFalse(eval.clamped)
        assertFalse(eval.assumed)
    }

    @Test
    fun `easeOut stays above linear at mid progress`() {
        // 断言②：先快后慢在中段取值高于线性；起步快、末段慢的走向成立。
        val out = Eases.curve(EaseType.EASE_OUT, 0.5)
        assertTrue(out > 0.5)
        assertEquals(0.875, out, 1e-9)
    }

    @Test
    fun `easeIn stays below linear at mid progress`() {
        // 断言③：先慢后快在中段取值低于线性；起步慢、末段快的走向成立。
        val inCurve = Eases.curve(EaseType.EASE_IN, 0.5)
        assertTrue(inCurve < 0.5)
        assertEquals(0.125, inCurve, 1e-9)
    }

    @Test
    fun `back curve overshoots beyond one near end`() {
        // 断言④：回弹曲线在末段越过终点 1，输出值大于 1。
        val value = Eases.curve(EaseType.BACK, 0.9)
        assertTrue(value > 1.0)
    }

    @Test
    fun `progress below zero clamped and flagged`() {
        // 断言⑤：负进度钳到 0，标 clamped；原始越界进度不保留。
        val eval = Eases.evaluate(EaseType.LINEAR, -0.3)
        assertEquals(0.0, eval.progress, 1e-9)
        assertTrue(eval.clamped)
    }

    @Test
    fun `progress above one clamped and flagged`() {
        // 断言⑥：进度大于 1 钳到 1，标 clamped。
        val eval = Eases.evaluate(EaseType.EASE_IN, 1.4)
        assertEquals(1.0, eval.progress, 1e-9)
        assertTrue(eval.clamped)
    }

    @Test
    fun `unknown type assumed to linear`() {
        // 断言⑦：不识的曲线名回退线性，assumed 标 true，类型记 LINEAR 留痕。
        val eval = Eases.evaluateNamed("bounce", 0.6)
        assertEquals(EaseType.LINEAR, eval.type)
        assertTrue(eval.assumed)
        assertEquals(0.6, eval.value, 1e-9)
    }

    @Test
    fun `known type is not assumed`() {
        // 断言⑧：合法型名走自身曲线，assumed 为 false；别名大小写空白不敏感。
        val eval = Eases.evaluateNamed(" Back ", 0.5)
        assertEquals(EaseType.BACK, eval.type)
        assertFalse(eval.assumed)
    }

    @Test
    fun `sample produces evenly spaced endpoints`() {
        // 断言⑨：多点采样首尾落在进度 0 与 1，点数与入参一致。
        val outcome = MotionSampler.sample(EaseType.LINEAR, 5)
        val sampled = requireNotNull(outcome as? SampleOutcome.Sampled)
        assertEquals(5, sampled.points.size)
        assertEquals(0.0, sampled.points.first().progress, 1e-9)
        assertEquals(1.0, sampled.points.last().progress, 1e-9)
    }

    @Test
    fun `zero point count is invalid`() {
        // 断言⑩：采样点数为 0 判 Invalid；无法布点。
        assertTrue(MotionSampler.sample(EaseType.LINEAR, 0) is SampleOutcome.Invalid)
    }

    @Test
    fun `negative point count is invalid`() {
        // 断言⑪：负点数同判 Invalid；堵住脏参数把布点区间反转。
        assertTrue(MotionSampler.sample(EaseType.BACK, -3) is SampleOutcome.Invalid)
    }

    @Test
    fun `single point sample does not divide by zero`() {
        // 断言⑫：单点采样取中点作代表；不做点数减一的除法，不崩。
        val sampled = requireNotNull(MotionSampler.sample(EaseType.EASE_OUT, 1) as? SampleOutcome.Sampled)
        assertEquals(1, sampled.points.size)
        assertEquals(0.5, sampled.points.first().progress, 1e-9)
    }

    @Test
    fun `back sample records overshoot count`() {
        // 断言⑬：回弹采样序列里存在越界点，overshootCount 大于 0。
        val sampled = requireNotNull(MotionSampler.sample(EaseType.BACK, 11) as? SampleOutcome.Sampled)
        assertTrue(sampled.overshootCount > 0)
        assertTrue(sampled.points.any { it.overshoot })
    }

    @Test
    fun `recorder reconciles counts`() {
        // 断言⑭：两批采样（线性 5 点、回弹 6 点）加一次钳制求值、一次兜底求值、一条 invalid，逐项对账。
        val recorder = MotionStatsRecorder()
        val linearBatch = requireNotNull(MotionSampler.sample(EaseType.LINEAR, 5) as? SampleOutcome.Sampled)
        val backBatch = requireNotNull(MotionSampler.sample(EaseType.BACK, 6) as? SampleOutcome.Sampled)
        recorder.addSampled(linearBatch, EaseType.LINEAR)
        recorder.addSampled(backBatch, EaseType.BACK)
        recorder.addEvaluation(Eases.evaluate(EaseType.LINEAR, -0.2))
        recorder.addEvaluation(Eases.evaluateNamed("ghost", 0.7))
        recorder.addInvalid()
        val stats = recorder.snapshot()
        assertEquals(11, stats.sampleCount)
        assertEquals(5, stats.linearCount)
        assertEquals(6, stats.backCount)
        assertTrue(stats.overshootCount > 0)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.invalidCount)
    }

    @Test
    fun `empty stats snapshot is zero`() {
        // 断言⑮：空累加器快照全归零。
        val stats = MotionStatsRecorder().snapshot()
        assertEquals(MotionStats.Empty, stats)
        assertEquals(0, stats.sampleCount)
        assertEquals(0, stats.invalidCount)
    }
}
