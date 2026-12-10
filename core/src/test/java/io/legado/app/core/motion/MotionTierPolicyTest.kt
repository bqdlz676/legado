package io.legado.app.core.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 动效档位与降级策略单测（纯 JVM，只用 org.junit + JDK，不引 Android / Compose 类型）。
 *
 * 覆盖口径：三档时长与弹簧开关；低帧连续三窗降档；省电直降精简；显式选档覆盖信号并留痕；
 * 关闭档直落终态；未知档回落完整；帧率非法（0 / 负 / 超上界）；双信号优先级；下限钳位；
 * 确定性；窗口不足与混合窗口不触发。断言全部针对真实结论数值（档位 + 时长），
 * 不写恒真断言，不跑编译（禁本地编译，跑留 C 段）。
 */
class MotionTierPolicyTest {

    private fun decide(
        preference: MotionTierPolicy.StoredPreference = MotionTierPolicy.StoredPreference.UNRECOGNIZED,
        fps: List<Double> = emptyList(),
        saver: Boolean = false,
    ): MotionTierResult = MotionTierPolicy.decide(
        MotionTierPolicy.MotionTierRequest(preference = preference, recentFps = fps, powerSaver = saver)
    )

    private fun resolved(result: MotionTierResult): MotionTierResult.Resolved =
        result as MotionTierResult.Resolved

    @Test
    fun `unrecognized preference falls back to full with trace note`() {
        // 未知档位回落：无显式偏好、无信号 → 完整档，且留痕回落说明。
        val r = resolved(decide())
        assertEquals(MotionTierPolicy.MotionTier.FULL, r.tier)
        assertEquals(300L, r.durationMillis)
        assertTrue("完整档启用弹簧", r.springEnabled)
        assertFalse("完整档不直落终态", r.dropToTerminal)
        assertTrue(r.notes.any { it.contains("未知档位回落完整档") })
    }

    @Test
    fun `full tier keeps 300 millis and spring enabled`() {
        // 完整档时长：显式选完整 → 300ms，弹簧开，非直落。
        val r = resolved(decide(MotionTierPolicy.StoredPreference.FULL))
        assertEquals(MotionTierPolicy.MotionTier.FULL, r.tier)
        assertEquals(300L, r.durationMillis)
        assertTrue(r.springEnabled)
        assertFalse(r.dropToTerminal)
    }

    @Test
    fun `reduced tier keeps 180 millis and spring disabled`() {
        // 精简档时长：显式选精简 → 180ms，弹簧关。
        val r = resolved(decide(MotionTierPolicy.StoredPreference.REDUCED))
        assertEquals(MotionTierPolicy.MotionTier.REDUCED, r.tier)
        assertEquals(180L, r.durationMillis)
        assertFalse("精简档关闭弹簧", r.springEnabled)
        assertFalse(r.dropToTerminal)
    }

    @Test
    fun `power saver drops straight to reduced with 180 millis`() {
        // 省电降档：无显式偏好 + 省电 → 直降精简，180ms，留痕省电原因。
        val r = resolved(decide(saver = true))
        assertEquals(MotionTierPolicy.MotionTier.REDUCED, r.tier)
        assertEquals(180L, r.durationMillis)
        assertFalse(r.springEnabled)
        assertTrue(r.notes.any { it.contains("省电模式") })
    }

    @Test
    fun `three trailing low frames degrade one notch full to reduced`() {
        // 低帧降档：末尾三帧均低于 45fps → 完整降一档到精简，180ms。
        val r = resolved(decide(fps = listOf(60.0, 40.0, 42.0, 41.0)))
        assertEquals(MotionTierPolicy.MotionTier.REDUCED, r.tier)
        assertEquals(180L, r.durationMillis)
        assertFalse(r.springEnabled)
        assertTrue(r.notes.any { it.contains("连续低帧") || it.contains("降一档") })
    }

    @Test
    fun `explicit choice overrides active signals and records suppression`() {
        // 显式选档覆盖：完整偏好同时压过省电与低帧，档位不动，signalSuppressed 留痕。
        val r = resolved(
            decide(
                preference = MotionTierPolicy.StoredPreference.FULL,
                fps = listOf(40.0, 41.0, 42.0),
                saver = true,
            )
        )
        assertEquals(MotionTierPolicy.MotionTier.FULL, r.tier)
        assertEquals(300L, r.durationMillis)
        assertTrue("显式选档压制了低帧与省电信号", r.signalSuppressed)
        assertTrue(r.notes.any { it.contains("显式选档覆盖信号") })
    }

    @Test
    fun `explicit off beats power saver and drops to terminal`() {
        // 双信号优先级：用户关闭优先于省电；关闭档 0ms 且显式直落终态。
        val r = resolved(
            decide(
                preference = MotionTierPolicy.StoredPreference.OFF,
                saver = true,
            )
        )
        assertEquals(MotionTierPolicy.MotionTier.OFF, r.tier)
        assertEquals(0L, r.durationMillis)
        assertTrue("关闭档显式直落终态", r.dropToTerminal)
        assertFalse(r.springEnabled)
        assertTrue("关闭偏好压制了省电信号", r.signalSuppressed)
    }

    @Test
    fun `off tier reports zero duration and terminal flag`() {
        // 关闭直落终态：时长 0、无中间帧标记为 true。
        val r = resolved(decide(MotionTierPolicy.StoredPreference.OFF))
        assertEquals(MotionTierPolicy.MotionTier.OFF, r.tier)
        assertEquals(0L, r.durationMillis)
        assertTrue(r.dropToTerminal)
    }

    @Test
    fun `illegal zero fps returns illegal frame rate state`() {
        // 帧率非法：样本 0 ≤ 下界 → 非法态，不产出档位。
        val r = decide(fps = listOf(0.0, 60.0))
        assertTrue(r is MotionTierResult.IllegalFrameRate)
        assertTrue((r as MotionTierResult.IllegalFrameRate).reason.contains("帧率非法"))
    }

    @Test
    fun `illegal negative fps returns illegal frame rate state`() {
        // 帧率非法：负样本 → 非法态。
        val r = decide(fps = listOf(-3.0))
        assertTrue(r is MotionTierResult.IllegalFrameRate)
        assertTrue((r as MotionTierResult.IllegalFrameRate).reason.contains("-3.0"))
    }

    @Test
    fun `fps over upper bound returns illegal frame rate state`() {
        // 帧率非法：样本 241 > 上界 240 → 非法态。
        val r = decide(fps = listOf(241.0))
        assertTrue(r is MotionTierResult.IllegalFrameRate)
        assertTrue((r as MotionTierResult.IllegalFrameRate).reason.contains("241.0"))
    }

    @Test
    fun `both signals combine reduced then off with zero duration`() {
        // 双信号叠加：省电先到精简，连续低帧再降一档到关闭；时长 0、直落终态。
        val r = resolved(decide(saver = true, fps = listOf(40.0, 41.0, 42.0)))
        assertEquals(MotionTierPolicy.MotionTier.OFF, r.tier)
        assertEquals(0L, r.durationMillis)
        assertTrue(r.dropToTerminal)
    }

    @Test
    fun `downgrade clamps at off and never falls below`() {
        // 下限钳位：完整→精简→关闭；已是关闭再降仍为关闭，不跌破。
        assertEquals(
            MotionTierPolicy.MotionTier.REDUCED,
            MotionTierPolicy.downgradeClamped(MotionTierPolicy.MotionTier.FULL)
        )
        assertEquals(
            MotionTierPolicy.MotionTier.OFF,
            MotionTierPolicy.downgradeClamped(MotionTierPolicy.MotionTier.REDUCED)
        )
        assertEquals(
            MotionTierPolicy.MotionTier.OFF,
            MotionTierPolicy.downgradeClamped(MotionTierPolicy.MotionTier.OFF)
        )
    }

    @Test
    fun `fewer than three low frames does not degrade`() {
        // 窗口不足：仅两帧低帧，未达连续三窗 → 保持完整档。
        val r = resolved(decide(fps = listOf(60.0, 40.0, 41.0)))
        assertEquals(MotionTierPolicy.MotionTier.FULL, r.tier)
        assertEquals(300L, r.durationMillis)
    }

    @Test
    fun `mixed trailing window not all low does not degrade`() {
        // 混合窗口：末尾三帧含一帧正常帧率 → 不触发低帧降档，仍为完整档 300ms。
        val r = resolved(decide(fps = listOf(40.0, 41.0, 60.0)))
        assertEquals(MotionTierPolicy.MotionTier.FULL, r.tier)
        assertEquals(300L, r.durationMillis)
    }

    @Test
    fun `identical inputs produce identical result deterministically`() {
        // 确定性：同输入两次判定结论逐项相等；纯函数不读时钟 / 随机。
        val req = MotionTierPolicy.MotionTierRequest(
            preference = MotionTierPolicy.StoredPreference.REDUCED,
            recentFps = listOf(30.0, 31.0, 32.0),
            powerSaver = true,
        )
        assertEquals(MotionTierPolicy.decide(req), MotionTierPolicy.decide(req))
    }

    @Test
    fun `fps at upper bound 240 is legal and stays full`() {
        // 帧率上界闭区间：240.0 不越界，无低帧信号，保持完整档 300ms。
        val r = resolved(decide(fps = listOf(240.0, 60.0, 60.0)))
        assertEquals(MotionTierPolicy.MotionTier.FULL, r.tier)
        assertEquals(300L, r.durationMillis)
    }

    @Test
    fun `frame at threshold 45 does not count as low`() {
        // 低帧阈值边界：末帧恰为 45.0（不低于 45），窗口非全低，不触发降档。
        val r = resolved(decide(fps = listOf(40.0, 41.0, 45.0)))
        assertEquals(MotionTierPolicy.MotionTier.FULL, r.tier)
    }

    @Test
    fun `resolved duration matches centralized tier constant`() {
        // 时长口径：结论时长必须等于档位集中定义的基准时长，不另立副本。
        val r = resolved(decide(saver = true))
        assertEquals(MotionTierPolicy.MotionTier.REDUCED.baseDurationMillis, r.durationMillis)
    }
}
