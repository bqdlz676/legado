package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkStrokeSnapshot] 决策表回归 pin 测试（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕既有 [InkStrokeProfileTest] 已覆盖起收笔 / 顿笔 / 弯道对称 / 压力速度模型与多数边界；
 * 本件只对既有测试未显式钉住的配置常量字面值、既有未覆盖分支（采样上限非法、压感 / 时间戳
 * 非有限、基准宽 NaN）与确定性口径补回归钉住。沿用既有实现，不新增口径；不引入新语义，
 * 只钉既有行为（W22）。每条断言注释回源到被 pin 的源码行号。
 *
 * 被 pin 源码：core/src/main/java/io/legado/app/core/render/InkStrokeProfile.kt
 *
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class InkPinStrokeProfileContractTest {

    /** 直线夹具：x 等距铺开，y 恒 0，压感取中位 0.6。 */
    private fun line(count: Int = 6): List<StrokePointInput> =
        (0 until count).map { i -> StrokePointInput(i * 10.0, 0.0, 0.6) }

    /** 直角折线夹具：(0,0) → (10,0) → (10,10)，非共线合法路径。 */
    private fun cornerLike(): List<StrokePointInput> = listOf(
        StrokePointInput(0.0, 0.0, 0.6),
        StrokePointInput(10.0, 0.0, 0.6),
        StrokePointInput(10.0, 10.0, 0.6),
    )

    @Test
    fun `默认配置常量沿用既有取值`() {
        // 被 pin：InkStrokeProfile.kt:420 DEFAULT_BASE_WIDTH=8.0；:421 DEFAULT_MAX_SAMPLES=256；
        // :422 DEFAULT_ONSET_RATIO=0.12；:423 DEFAULT_RELEASE_RATIO=0.15；:425 DEFAULT_CORNER_ANGLE；
        // :426 DEFAULT_CORNER_BOOST=1.35；:427 DEFAULT_JITTER_RATIO=0.06；:428 DEFAULT_TIP_RATIO=0.04；
        // :429 DEFAULT_SPEED_SCALE=0.3；:430 DEFAULT_ZERO_EPS=1e-9。沿用既有实现，不新增口径。
        val cfg = InkStrokeProfileConfig.Default
        assertEquals(8.0, cfg.baseWidth.toDouble(), 1e-12)
        assertEquals(256, cfg.maxSampleCount)
        assertEquals(0.12, cfg.onsetRatio.toDouble(), 1e-12)
        assertEquals(0.15, cfg.releaseRatio.toDouble(), 1e-12)
        assertEquals(0.6108652381980153, cfg.cornerAngleRadians.toDouble(), 1e-15)
        assertEquals(1.35, cfg.cornerBoost.toDouble(), 1e-12)
        assertEquals(0.06, cfg.jitterAmplitudeRatio.toDouble(), 1e-12)
        assertEquals(0.04, cfg.tipWidthRatio.toDouble(), 1e-12)
        assertEquals(0.3, cfg.speedScale.toDouble(), 1e-12)
        assertEquals(1e-9, cfg.zeroLengthEps, 1e-18)
    }

    @Test
    fun `空路径拒入为 EMPTY_PATH`() {
        // 被 pin：InkStrokeProfile.kt:37-39 空路径先于一切坐标校验拒入，不产空快照兜底。
        val result = InkStrokeProfile.profile(emptyList(), seed = 1L)
        assertTrue(result is InkStrokeProfileResult.Rejected)
        assertEquals(
            InkStrokeRejectionReason.EMPTY_PATH,
            (result as InkStrokeProfileResult.Rejected).reason,
        )
    }

    @Test
    fun `基准宽非正或非有限拒入为 BASE_WIDTH_NON_POSITIVE`() {
        // 被 pin：InkStrokeProfile.kt:41-43 baseWidth ≤0 或非有限先于坐标判定拒入。
        val zero = InkStrokeProfile.profile(line(), seed = 1L, config = InkStrokeProfileConfig(baseWidth = 0.0))
        val negative = InkStrokeProfile.profile(line(), seed = 1L, config = InkStrokeProfileConfig(baseWidth = -2.0))
        val nan = InkStrokeProfile.profile(line(), seed = 1L, config = InkStrokeProfileConfig(baseWidth = Double.NaN))
        assertEquals(
            InkStrokeRejectionReason.BASE_WIDTH_NON_POSITIVE,
            (zero as InkStrokeProfileResult.Rejected).reason,
        )
        assertEquals(
            InkStrokeRejectionReason.BASE_WIDTH_NON_POSITIVE,
            (negative as InkStrokeProfileResult.Rejected).reason,
        )
        assertEquals(
            InkStrokeRejectionReason.BASE_WIDTH_NON_POSITIVE,
            (nan as InkStrokeProfileResult.Rejected).reason,
        )
    }

    @Test
    fun `采样上限小于 2 拒入为 SAMPLE_LIMIT_INVALID`() {
        // 被 pin：InkStrokeProfile.kt:45-47 maxSampleCount < 2 属配置错误，显式拒入。
        val one = InkStrokeProfile.profile(line(), seed = 1L, config = InkStrokeProfileConfig(maxSampleCount = 1))
        val zero = InkStrokeProfile.profile(line(), seed = 1L, config = InkStrokeProfileConfig(maxSampleCount = 0))
        assertEquals(
            InkStrokeRejectionReason.SAMPLE_LIMIT_INVALID,
            (one as InkStrokeProfileResult.Rejected).reason,
        )
        assertEquals(
            InkStrokeRejectionReason.SAMPLE_LIMIT_INVALID,
            (zero as InkStrokeProfileResult.Rejected).reason,
        )
    }

    @Test
    fun `压感或时间戳非有限拒入为 NON_FINITE_INPUT`() {
        // 被 pin：InkStrokeProfile.kt:49-56 压感 / 时间戳任一非有限沿宽度速度链污染整笔，入口即拒。
        val badPressure = listOf(StrokePointInput(0.0, 0.0), StrokePointInput(5.0, 5.0, pressure = Double.NaN))
        val badElapsed = listOf(
            StrokePointInput(0.0, 0.0),
            StrokePointInput(5.0, 5.0, elapsedSeconds = Double.POSITIVE_INFINITY),
        )
        assertEquals(
            InkStrokeRejectionReason.NON_FINITE_INPUT,
            (InkStrokeProfile.profile(badPressure, seed = 1L) as InkStrokeProfileResult.Rejected).reason,
        )
        assertEquals(
            InkStrokeRejectionReason.NON_FINITE_INPUT,
            (InkStrokeProfile.profile(badElapsed, seed = 1L) as InkStrokeProfileResult.Rejected).reason,
        )
    }

    @Test
    fun `相邻点全重合拒入为 ZERO_LENGTH_PATH`() {
        // 被 pin：InkStrokeProfile.kt:62-66 总长度 ≤ zeroLengthEps 退化成点，零长度段无法定义速度法向。
        val points = listOf(StrokePointInput(5.0, 5.0), StrokePointInput(5.0, 5.0))
        val result = InkStrokeProfile.profile(points, seed = 1L)
        assertEquals(
            InkStrokeRejectionReason.ZERO_LENGTH_PATH,
            (result as InkStrokeProfileResult.Rejected).reason,
        )
    }

    @Test
    fun `单点回显数据不足 SINGLE_POINT`() {
        // 被 pin：InkStrokeProfile.kt:58-60 单点无对偶方向可算法向切线，落 InsufficientData 不兜底成线段。
        val result = InkStrokeProfile.profile(listOf(StrokePointInput(3.0, 4.0)), seed = 1L)
        assertTrue(result is InkStrokeProfileResult.InsufficientData)
        assertEquals(
            InkStrokeInsufficientReason.SINGLE_POINT,
            (result as InkStrokeProfileResult.InsufficientData).reason,
        )
    }

    @Test
    fun `合法路径出 Sampled 剖面且宽度恒正`() {
        // 被 pin：InkStrokeProfile.kt:85 正常推演落 Sampled；:117 宽度 coerceAtLeast 尾锋残宽恒正；
        // :138-142 段列相邻索引连续、长度为抖动前几何长。
        val result = InkStrokeProfile.profile(cornerLike(), seed = 7L)
        assertTrue(result is InkStrokeProfileResult.Sampled)
        val profile = (result as InkStrokeProfileResult.Sampled).profile
        assertEquals(cornerLike().size, profile.points.size)
        assertTrue(profile.totalLength > 0.0)
        profile.points.forEach { assertTrue(it.width > 0.0) }
        assertEquals(profile.points.size - 1, profile.segments.size)
    }

    @Test
    fun `超上限抽稀落 Smoothed 并保留首尾与计数`() {
        // 被 pin：InkStrokeProfile.kt:70-74 超上限均匀抽稀强留首尾；:77-83 Smoothed 回显原始 / 保留点数与策略。
        val config = InkStrokeProfileConfig(maxSampleCount = 16)
        val source = line(40)
        val result = InkStrokeProfile.profile(source, seed = 9L, config = config)
        assertTrue(result is InkStrokeProfileResult.Smoothed)
        val smoothed = result as InkStrokeProfileResult.Smoothed
        assertEquals(SmoothReason.OVERSAMPLED_DECIMATED, smoothed.reason)
        assertEquals(40, smoothed.originalCount)
        assertEquals(16, smoothed.keptCount)
        assertEquals(16, smoothed.profile.points.size)
        assertEquals(source.first().x, smoothed.profile.points.first().x, 1e-6)
        assertEquals(source.last().x, smoothed.profile.points.last().x, 1e-6)
    }

    @Test
    fun `同种子逐点复现同一剖面`() {
        // 被 pin：InkStrokeProfile.kt:103,121-122 抖动由种子驱动确定性序列，同种子逐点复现。
        fun run(seed: Long) =
            (InkStrokeProfile.profile(cornerLike(), seed = seed) as InkStrokeProfileResult.Sampled).profile
        assertEquals(run(42L), run(42L))
        assertEquals(run(42L).segments, run(42L).segments)
    }
}
