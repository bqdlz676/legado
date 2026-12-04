package io.legado.app.core.text.layout.spring2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 弹簧动画曲线内核单测（纯 JVM，只用 org.junit；不读资产、不联网、不依赖兄弟包）。
 *
 * 断言回源生产件口径：三态裁决、参数非法回落与负值钳制、三类解析解形态、终点收敛、
 * 超时兜底、过冲留痕、非法步长、统计计数。每条用例标注「改坏哪条规则会让它红」。
 * 本文件不改生产件，不跑本地编译。
 */
class SpringCurveTest {

    /** ① 三阻尼类型判定：ζ<1 欠阻尼、ζ=1 临界、ζ>1 过阻尼。 */
    @Test
    fun `regime classifies underdamped critical overdamped`() {
        // 红点：阻尼比两侧串态，本用例红。
        assertEquals(SpringRegime.UNDERDAMPED, Spring(150.0, 0.5, 1.0).regime)
        assertEquals(SpringRegime.CRITICAL, Spring(150.0, 1.0, 1.0).regime)
        assertEquals(SpringRegime.OVERDAMPED, Spring(150.0, 1.5, 1.0).regime)
    }

    /** ② 刚度 ≤0 或质量 ≤0 判 invalid，回落默认参数并标 assumed，ω₀ 不除零。 */
    @Test
    fun `non positive stiffness or mass marks invalid and assumed`() {
        // 红点：非法参数照常出 ω₀ 或抛除零，或漏标 invalid / assumed，本用例红。
        val zeroStiffness = Spring(0.0, 0.7, 1.0)
        assertTrue(zeroStiffness.invalid)
        assertTrue(zeroStiffness.assumed)
        assertTrue(zeroStiffness.omega0 > 0.0)

        val zeroMass = Spring(150.0, 0.7, 0.0)
        assertTrue(zeroMass.invalid)
        assertTrue(zeroMass.assumed)
        assertTrue(zeroMass.omega0 > 0.0)
    }

    /** ③ 阻尼比负值钳到 0.0 标 clamped；刚度 / 质量仍合法，不连带 invalid。 */
    @Test
    fun `negative damping ratio clamps to zero and marks clamped`() {
        // 红点：负值原样放行，或漏标 clamped / 误标 invalid，本用例红。
        val spring = Spring(150.0, -0.3, 1.0)
        assertTrue(spring.clamped)
        assertEquals(0.0, spring.dampingRatio, 1e-12)
        assertFalse(spring.invalid)
        assertFalse(spring.assumed)
    }

    /** ④ 欠阻尼衰减：轨迹越过终点形成可见峰值，末段包络衰减回 1。 */
    @Test
    fun `underdamped trajectory oscillates and decays toward one`() {
        // 红点：欠阻尼解不出现过冲峰，或末段不收敛，本用例红。
        val sample = SpringSampler().sample(Spring(150.0, 0.3, 1.0), step = 0.01)
        val peak = sample.points.maxOf { it.progress }
        assertTrue(peak > 1.01)
        assertEquals(1.0, sample.points.last().progress, 0.02)
    }

    /** ⑤ 临界阻尼无过冲：全程进度不超过终点。 */
    @Test
    fun `critically damped trajectory never overshoots`() {
        // 红点：临界解出现 >1 的峰值，本用例红。
        val sample = SpringSampler().sample(Spring(150.0, 1.0, 1.0), step = 0.01)
        assertTrue(sample.points.all { it.progress <= 1.0 + 1e-9 })
    }

    /** ⑥ 过阻尼单调：进度只增不减。 */
    @Test
    fun `overdamped trajectory stays monotonic`() {
        // 红点：过阻尼解出现回落振荡，本用例红。
        val sample = SpringSampler().sample(Spring(150.0, 2.0, 1.0), step = 0.01)
        val progress = sample.points.map { it.progress }
        progress.zipWithNext().forEach { (prev, next) ->
            assertTrue(next >= prev - 1e-9)
        }
    }

    /** ⑦ 终点收敛：三类阻尼在兜底时长末点进度都贴近 1。 */
    @Test
    fun `all regimes converge to one at max duration`() {
        // 红点：某类阻尼末点离 1 超出容差，本用例红。
        listOf(0.3, 1.0, 2.0).forEach { zeta ->
            val point = SpringSampler().progressAt(Spring(150.0, zeta, 1.0), time = 2.0)
            assertEquals(1.0, point.progress, 0.01)
        }
    }

    /** ⑧ 超时兜底：轨迹始终未进双阈值区间，记 timedOut，稳定时长落满窗口。 */
    @Test
    fun `unsettled trajectory falls back to timedOut at max duration`() {
        // 红点：慢漂移轨迹被判 settled，或漏标 timedOut / 稳定时长不落满窗口，本用例红。
        val sample = SampleResult(
            points = listOf(
                SamplePoint(0.0, 0.0),
                SamplePoint(0.5, 0.4),
                SamplePoint(1.0, 0.7),
                SamplePoint(1.5, 0.85),
                SamplePoint(2.0, 0.92),
            ),
            invalid = false,
            clamped = false,
        )
        val result = Settle().analyze(sample)
        assertTrue(result.timedOut)
        assertFalse(result.settled)
        assertEquals(2.0, result.settleTime, 1e-12)
    }

    /** ⑨ 过冲留痕：欠阻尼峰值越过终点 5%，裁决标 overshoot。 */
    @Test
    fun `overshooting trajectory marks overshoot`() {
        // 红点：越过 5% 峰值未标 overshoot，本用例红。
        val spring = Spring(150.0, 0.3, 1.0)
        val sample = SpringSampler().sample(spring, step = 0.01)
        val result = Settle().analyze(sample)
        assertTrue(result.overshoot)
    }

    /** ⑩ 采样步长 ≤0 判 invalid，点列返空；不产出任何时刻样本。 */
    @Test
    fun `non positive step marks invalid with empty points`() {
        // 红点：零 / 负步长照常采样，或漏标 invalid，本用例红。
        val sampler = SpringSampler()
        val zeroStep = sampler.sample(Spring(150.0, 0.7, 1.0), step = 0.0)
        assertTrue(zeroStep.invalid)
        assertTrue(zeroStep.points.isEmpty())

        val negativeStep = sampler.sample(Spring(150.0, 0.7, 1.0), step = -0.05)
        assertTrue(negativeStep.invalid)
        assertTrue(negativeStep.points.isEmpty())
    }

    /** ⑪ 统计计数：三态、过冲、非法参数与平均稳定时长逐字段对账；Empty 全零。 */
    @Test
    fun `stats snapshot matches recorded inputs`() {
        // 红点：任一计数或平均时长与记账样本对不上，本用例红。
        val stats = SpringStats()
        val sampler = SpringSampler()
        val settle = Settle()

        val under = Spring(150.0, 0.3, 1.0)
        val underSample = sampler.sample(under, step = 0.01)
        stats.record(under, settle.analyze(underSample), underSample)

        val critical = Spring(150.0, 1.0, 1.0)
        val criticalSample = sampler.sample(critical, step = 0.01)
        stats.record(critical, settle.analyze(criticalSample), criticalSample)

        val over = Spring(150.0, 2.0, 1.0)
        val overSample = sampler.sample(over, step = 0.01)
        stats.record(over, settle.analyze(overSample), overSample)

        val bad = Spring(0.0, -1.0, 1.0)
        val badSample = sampler.sample(bad, step = 0.01)
        stats.record(bad, settle.analyze(badSample), badSample)

        val snap = stats.snapshot()
        assertEquals(1, snap.underdampedCount)
        assertEquals(1, snap.criticalCount)
        assertEquals(1, snap.overdampedCount)
        assertEquals(1, snap.invalidCount)
        // 过冲仅欠阻尼一条；临界 / 过阻尼未越终点。
        assertEquals(1, snap.overshootCount)
        // 四条样本均在窗口内落定，超时留痕为 0。
        assertEquals(0, snap.timedOutCount)
        assertTrue(snap.avgSettleDurationSec > 0.0)

        assertEquals(0, SpringStatsSnapshot.Empty.underdampedCount)
        assertEquals(0, SpringStatsSnapshot.Empty.timedOutCount)
        assertEquals(0.0, SpringStatsSnapshot.Empty.avgSettleDurationSec, 1e-12)
    }
}
