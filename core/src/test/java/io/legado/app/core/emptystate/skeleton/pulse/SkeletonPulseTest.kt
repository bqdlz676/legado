package io.legado.app.core.emptystate.skeleton.pulse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 脉冲时序纯 JVM 校验（只用 org.junit）：相位取模与负时刻钳零、逐块延迟上限压缩、
 * reduceMotion 固定静止、不可见不推进。每条用例标注改坏哪条规则会让它红。
 */
class SkeletonPulseTest {

    private fun spec(period: Int = 1000, min: Float = 0.25f, max: Float = 0.65f, ease: PulseEase = PulseEase.Linear) =
        PulseSpec(periodMs = period, minAlpha = min, maxAlpha = max, ease = ease)

    @Test
    fun `相位按周期取模落到半开区间`() {
        // 红点：取模算成整除，或相位越出 [0,1)，本用例红。
        assertEquals(0.5f, PulseTimeline.phase(2500, spec()), 1e-6f)
        assertEquals(0f, PulseTimeline.phase(1000, spec()), 1e-6f)
        assertEquals(0.999f, PulseTimeline.phase(999, spec()), 1e-6f)
    }

    @Test
    fun `负时刻钳零不带入负模运算`() {
        // 红点：负 nowMs 进入取模得到负相位，本用例红。
        assertEquals(0f, PulseTimeline.phase(-500, spec()), 1e-6f)
        assertEquals(spec().minAlpha, PulseTimeline.alpha(-500, spec()), 1e-6f)
    }

    @Test
    fun `不透明度落在谷底峰顶闭区间内`() {
        // 红点：插值越界闪黑或闪白，本用例红。
        val s = spec()
        assertEquals(s.minAlpha, PulseTimeline.alpha(0, s), 1e-6f)
        val mid = PulseTimeline.alpha(500, s)
        assertTrue(mid >= s.minAlpha && mid <= s.maxAlpha)
    }

    @Test
    fun `线性缓动中点按比例插值`() {
        assertEquals(0.45f, PulseTimeline.alpha(500, spec()), 1e-6f)
    }

    @Test
    fun `逐块延迟线性递增未触顶时保持基础步长`() {
        // 红点：未触顶就压缩步长，波浪被压平，本用例红。
        val stagger = PulseStagger(stepMs = 40, maxDelayMs = 500)
        assertEquals(listOf(0, 40, 80, 120, 160), stagger.delays(5))
    }

    @Test
    fun `延迟超上限时压缩步长末块恰好压在上限`() {
        // 红点：超上限不压缩，后排块集体迟到；或压缩后末块仍越限，本用例红。
        val stagger = PulseStagger(stepMs = 40, maxDelayMs = 80)
        assertEquals(listOf(0, 20, 40, 60, 80), stagger.delays(5))
    }

    @Test
    fun `任意块数末块延迟不越上限`() {
        val stagger = PulseStagger(stepMs = 50, maxDelayMs = 120)
        val delays = stagger.delays(7)
        assertEquals(7, delays.size)
        assertTrue(delays.last() <= 120)
        assertEquals(0, delays.first())
    }

    @Test
    fun `单块或空块序列延迟全零`() {
        val stagger = PulseStagger(stepMs = 40, maxDelayMs = 300)
        assertEquals(listOf(0), stagger.delays(1))
        assertTrue(stagger.delays(0).isEmpty())
    }

    @Test
    fun `减弱动效下不透明度固定半透不随时间变`() {
        // 红点：reduceMotion 仍走呼吸相位，降级态被漏掉，本用例红。
        assertEquals(0.5f, PulseStop.alpha(visible = true, reduceMotion = true, nowMs = 1200, spec()), 1e-6f)
        assertEquals(0.5f, PulseStop.alpha(visible = false, reduceMotion = true, nowMs = 0, spec()), 1e-6f)
    }

    @Test
    fun `推进闸口可见且未降级才推进`() {
        assertTrue(PulseStop.shouldAdvance(visible = true, reduceMotion = false))
        assertFalse(PulseStop.shouldAdvance(visible = false, reduceMotion = false))
        assertFalse(PulseStop.shouldAdvance(visible = true, reduceMotion = true))
    }

    @Test
    fun `不可见时冻结谷底不透明度不推进相位`() {
        val s = spec()
        assertEquals(s.minAlpha, PulseStop.alpha(visible = false, reduceMotion = false, nowMs = 900, s), 1e-6f)
    }

    @Test
    fun `规格非法值归一周期至少一且谷底不高于峰顶`() {
        val raw = PulseSpec(periodMs = 0, minAlpha = 0.9f, maxAlpha = 0.1f, ease = PulseEase.EaseOut)
        val n = raw.normalized()
        assertEquals(1, n.periodMs)
        assertTrue(n.minAlpha <= n.maxAlpha)
        assertEquals(0.1f, n.minAlpha, 1e-6f)
        assertEquals(0.9f, n.maxAlpha, 1e-6f)
    }
}
