package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * 暖金扫光与呼吸辉光时序内核契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：扫光起点 / 中点 / 结束位置随缓动进度推进；三方向轴向长度各取宽 / 高 / 对角线；
 * 呼吸包络首半周期单调上升；同类触发间隔内节流并返回剩余等待；在场数封顶按最旧淘汰并如实
 * 上报；低端降级关闭扫光但保留辉光；元素 0、时长 0、t 非有限、缓动未知、触发类型未知各有
 * 独立边界态；同输入两次采样逐项相等。
 */
class GlowSweepContractTest {

    private fun sample(
        width: Double = 120.0,
        height: Double = 80.0,
        trigger: GlowSweepContract.TriggerType? = GlowSweepContract.TriggerType.CLICK,
        easing: GlowSweepContract.Easing? = GlowSweepContract.Easing.LINEAR,
        direction: GlowSweepContract.SweepDirection? = GlowSweepContract.SweepDirection.LEFT_TO_RIGHT,
        tier: FrostedGlassContract.CapabilityTier? = FrostedGlassContract.CapabilityTier.HIGH,
        durationMs: Double = 600.0,
        t: Double = 0.0,
        lastTriggerAtMs: Double? = null,
        nowMs: Double = 1000.0,
        activeGlowCount: Int = 0,
    ) = GlowSweepContract.Contract.sample(
        width,
        height,
        trigger,
        easing,
        direction,
        tier,
        durationMs,
        t,
        lastTriggerAtMs,
        nowMs,
        activeGlowCount,
    )

    private fun requireSampled(outcome: GlowSweepContract.GlowSweepOutcome):
        GlowSweepContract.GlowSweepOutcome.Sampled {
        assertTrue("应采样成功，实得 $outcome",
            outcome is GlowSweepContract.GlowSweepOutcome.Sampled)
        return outcome as GlowSweepContract.GlowSweepOutcome.Sampled
    }

    @Test
    fun `sweep band starts at edge on zero time`() {
        // 起点：t = 0 进度 0、扫光带在起点边缘，事件包络辉光强度起幅为 0。
        val sampled = requireSampled(sample(t = 0.0))
        val frame = sampled.frame
        assertEquals("起点进度为 0", 0.0, frame.progress, 1e-9)
        assertEquals("起点扫光带位置在边缘 0", 0.0, frame.bandPosition, 1e-9)
        assertEquals("起点辉光强度起幅为 0", 0.0, frame.glowStrength, 1e-9)
    }

    @Test
    fun `sweep band reaches middle at half duration`() {
        // 中点：线性缓动 t = 时长一半，进度 / 带位置 ≈ 0.5，半正弦包络达峰。
        val sampled = requireSampled(sample(t = 300.0, durationMs = 600.0))
        val frame = sampled.frame
        assertEquals("中点进度 ≈ 0.5", 0.5, frame.progress, 1e-9)
        assertEquals("中点扫光带位置 ≈ 0.5", 0.5, frame.bandPosition, 1e-9)
        assertEquals("中点辉光达扫光峰值",
            GlowSweepContract.Contract.SWEEP_GLOW_PEAK, frame.glowStrength, 1e-9)
    }

    @Test
    fun `sweep band exits at end of duration`() {
        // 结束：t = 时长，进度 / 带位置 ≈ 1.0，事件包络辉光收幅为 0。
        val sampled = requireSampled(sample(t = 600.0, durationMs = 600.0))
        val frame = sampled.frame
        assertEquals("结束进度 ≈ 1.0", 1.0, frame.progress, 1e-9)
        assertEquals("结束扫光带位置在边缘 1.0", 1.0, frame.bandPosition, 1e-9)
        assertEquals("结束辉光强度收幅为 0", 0.0, frame.glowStrength, 1e-9)
    }

    @Test
    fun `left to right axis equals element width`() {
        // 方向一式：左→右轴向长度取元素宽度，不混入高度。
        val sampled = requireSampled(
            sample(direction = GlowSweepContract.SweepDirection.LEFT_TO_RIGHT,
                width = 120.0, height = 80.0),
        )
        assertEquals("左→右轴向 = 宽度", 120.0, sampled.frame.axisLengthDp, 1e-9)
    }

    @Test
    fun `top to bottom axis equals element height`() {
        // 方向二式：上→下轴向长度取元素高度，不混入宽度。
        val sampled = requireSampled(
            sample(direction = GlowSweepContract.SweepDirection.TOP_TO_BOTTOM,
                width = 120.0, height = 80.0),
        )
        assertEquals("上→下轴向 = 高度", 80.0, sampled.frame.axisLengthDp, 1e-9)
    }

    @Test
    fun `diagonal axis equals element hypotenuse`() {
        // 方向三式：对角轴向长度取宽高对角线 √(w² + h²)。
        val sampled = requireSampled(
            sample(direction = GlowSweepContract.SweepDirection.DIAGONAL,
                width = 120.0, height = 80.0),
        )
        assertEquals("对角轴向 = 宽高对角线",
            sqrt(120.0 * 120.0 + 80.0 * 80.0), sampled.frame.axisLengthDp, 1e-9)
    }

    @Test
    fun `breathe strength rises monotonically over first half period`() {
        // 呼吸单调：首半周期（0 → 800ms）正弦包络强度不得回落，逐拍非递减。
        val samples = listOf(0.0, 200.0, 400.0, 600.0, 800.0).map { t ->
            requireSampled(
                sample(trigger = GlowSweepContract.TriggerType.BREATHE, t = t),
            ).frame.glowStrength
        }
        for (i in 1 until samples.size) {
            assertTrue("呼吸强度第 ${i - 1} 拍 ≤ 第 $i 拍：${samples[i - 1]} → ${samples[i]}",
                samples[i - 1] <= samples[i] + 1e-9)
        }
        assertTrue("呼吸基调强度大于 0（未取消辉光）", samples.first() > 0.0)
    }

    @Test
    fun `throttle rejects repeated trigger within minimum interval`() {
        // 节流生效：点击距上次 50ms，小于 120ms 最小间隔，落 Throttled 且剩余等待为正。
        val outcome = sample(
            trigger = GlowSweepContract.TriggerType.CLICK,
            lastTriggerAtMs = 1000.0,
            nowMs = 1050.0,
        )
        assertTrue("间隔内重发应落 Throttled",
            outcome is GlowSweepContract.GlowSweepOutcome.Throttled)
        val throttled = outcome as GlowSweepContract.GlowSweepOutcome.Throttled
        assertEquals("剩余等待 = 120 − 50 = 70ms", 70.0, throttled.waitMs, 1e-9)
        assertTrue("剩余等待为正", throttled.waitMs > 0.0)
    }

    @Test
    fun `throttle passes once minimum interval elapsed`() {
        // 节流放行：距上次 150ms ≥ 120ms 间隔，正常采样，不再进 Throttled 分支。
        val outcome = sample(
            trigger = GlowSweepContract.TriggerType.CLICK,
            lastTriggerAtMs = 1000.0,
            nowMs = 1150.0,
        )
        requireSampled(outcome)
    }

    @Test
    fun `stacking cap evicts oldest when full`() {
        // 叠加淘汰：在场数达上限 4，新辉光顶掉最旧一名，淘汰标记如实上报。
        val sampled = requireSampled(
            sample(activeGlowCount = GlowSweepContract.Contract.MAX_CONCURRENT_GLOWS),
        )
        assertTrue("满员时应标记淘汰最旧一名", sampled.frame.evictedOldest)
    }

    @Test
    fun `below stacking cap keeps eviction flag false`() {
        // 未达上限：在场 0 与在场 3 均不触发淘汰，淘汰标记为 false。
        val empty = requireSampled(sample(activeGlowCount = 0))
        val roomy = requireSampled(sample(activeGlowCount = 3))
        assertTrue("在场 0 不淘汰", !empty.frame.evictedOldest)
        assertTrue("在场 3 未满员不淘汰", !roomy.frame.evictedOldest)
    }

    @Test
    fun `low tier degrades sweep off but keeps breathing glow`() {
        // 低端降级：扫光带位置 / 宽度归零，只留呼吸式辉光；显式标 degraded，不删辉光。
        val sampled = requireSampled(
            sample(tier = FrostedGlassContract.CapabilityTier.LOW, t = 400.0),
        )
        assertTrue("低档必须标 degraded", sampled.degraded)
        assertEquals("低档扫光带位置归零", 0.0, sampled.frame.bandPosition, 1e-9)
        assertEquals("低档扫光带宽度归零", 0.0, sampled.frame.bandWidthRatio, 1e-9)
        assertTrue("降级后仍保留呼吸辉光", sampled.frame.glowStrength > 0.0)
    }

    @Test
    fun `zero element size is rejected`() {
        // 元素 0 拒绝：宽度 0 无边缘可扫，落 Rejected，不夹取到最小边长。
        val outcome = sample(width = 0.0, height = 80.0)
        assertTrue("元素尺寸 0 应落 Rejected",
            outcome is GlowSweepContract.GlowSweepOutcome.Rejected)
        val rejected = outcome as GlowSweepContract.GlowSweepOutcome.Rejected
        assertTrue("理由须点明元素尺寸", rejected.reason.contains("尺寸"))
    }

    @Test
    fun `zero duration is rejected`() {
        // 时长 0 拒绝：时长为 0 无法构成扫光轨迹，落 Rejected，不静默按默认时长兜底。
        val outcome = sample(durationMs = 0.0)
        assertTrue("时长 0 应落 Rejected",
            outcome is GlowSweepContract.GlowSweepOutcome.Rejected)
        val rejected = outcome as GlowSweepContract.GlowSweepOutcome.Rejected
        assertTrue("理由须点明时长", rejected.reason.contains("时长"))
    }

    @Test
    fun `non finite t yields insufficient data`() {
        // t 非有限：NaN / ±Infinity 参与时序推进无意义，落 InsufficientData，不抛异常。
        val nanT = sample(t = Double.NaN)
        val infT = sample(t = Double.POSITIVE_INFINITY)
        assertTrue("t 为 NaN 应落 InsufficientData",
            nanT is GlowSweepContract.GlowSweepOutcome.InsufficientData)
        assertTrue("t 为 +Infinity 应落 InsufficientData",
            infT is GlowSweepContract.GlowSweepOutcome.InsufficientData)
    }

    @Test
    fun `unknown easing is rejected`() {
        // 缓动未知：null 不就近取线性兜底，落 Rejected，须上层显式传入缓动枚举。
        val outcome = sample(easing = null)
        assertTrue("缓动未知应落 Rejected",
            outcome is GlowSweepContract.GlowSweepOutcome.Rejected)
        val rejected = outcome as GlowSweepContract.GlowSweepOutcome.Rejected
        assertTrue("理由须点明缓动", rejected.reason.contains("缓动"))
    }

    @Test
    fun `unknown trigger type is rejected`() {
        // 触发类型未知：null 不猜默认类型，落 Rejected，交上层补类型后重算。
        val outcome = sample(trigger = null)
        assertTrue("触发类型未知应落 Rejected",
            outcome is GlowSweepContract.GlowSweepOutcome.Rejected)
        val rejected = outcome as GlowSweepContract.GlowSweepOutcome.Rejected
        assertTrue("理由须点明触发类型", rejected.reason.contains("触发类型"))
    }

    @Test
    fun `repeated sampling is deterministic`() {
        // 确定性：纯函数同输入两次采样，快照字段与 degraded 标记逐项相等。
        val first = requireSampled(sample(t = 300.0, activeGlowCount = 2))
        val second = requireSampled(sample(t = 300.0, activeGlowCount = 2))
        assertEquals("两次采样快照逐项相等", first.frame, second.frame)
        assertEquals("两次采样 degraded 标记一致", first.degraded, second.degraded)
    }
}
