package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 墨迹晕染内核单测：主路径（墨量速度档 / 吸墨扩散 / 相位差异 / 粗糙度毛边 / 湿边带 /
 * 确定性复现）+ 边界（速度 0 / 压感越界 / 吸墨 0 / 采样数 0 / 上限负 / 粗糙度越界 /
 * 非有限 / 低墨干透）。单测只写不跑，留 B 段云端 CI 执行。
 */
class InkBleedProfileTest {

    /** 推演门面：默认中段相位、固定种子；调参用 copy 配置覆盖。 */
    private fun bleed(
        speed: Double,
        pressure: Double? = null,
        phase: StrokePhase = StrokePhase.MIDDLE,
        seed: Long = 7L,
        config: InkBleedProfileConfig = InkBleedProfileConfig.Default,
    ): InkBleedResult = InkBleedProfile.bleed(
        input = BleedStrokeInput(speed = speed, pressure = pressure, phase = phase),
        seed = seed,
        config = config,
    )

    /** 取正常晕开剖面；非 Bled 态直接让类型转换抛错，测试即失败，不做假兜底。 */
    private fun bledProfile(result: InkBleedResult): InkBleedProfileSnapshot =
        (result as InkBleedResult.Bled).profile

    @Test
    fun `slow crawl lays more ink than a fast sweep`() {
        val slow = bledProfile(bleed(speed = 1.0))
        val fast = bledProfile(bleed(speed = 20.0))
        // 无压感纯速度模型：速度越慢留墨越多，两段都在干透阈值以上才取得到 Bled 剖面。
        assertTrue(slow.inkAmount > fast.inkAmount)
        assertTrue(slow.inkAmount > 0.5)
    }

    @Test
    fun `fast sweep retains less ink than the slow stroke`() {
        val slow = bledProfile(bleed(speed = 1.0))
        val fast = bledProfile(bleed(speed = 20.0))
        assertTrue(fast.inkAmount < slow.inkAmount)
        assertTrue(fast.inkAmount < 0.2)
    }

    @Test
    fun `diffusion radius grows with the paper absorbency coefficient`() {
        const val lowAbsorbency = 0.3
        const val highAbsorbency = 0.9
        val thinPaper = bledProfile(bleed(
            speed = 1.0,
            config = InkBleedProfileConfig(absorbency = lowAbsorbency),
        ))
        val soggyPaper = bledProfile(bleed(
            speed = 1.0,
            config = InkBleedProfileConfig(absorbency = highAbsorbency),
        ))
        // 两段半径都压在上限以下，单调递增不被天花板截断掩盖。
        assertTrue(soggyPaper.diffusionRadius > thinPaper.diffusionRadius)
        assertTrue(soggyPaper.diffusionRadius < InkBleedProfileConfig.Default.maxDiffusionRadius)
    }

    @Test
    fun `jitter sequence replays identically under the same seed`() {
        val first = bledProfile(bleed(speed = 1.0, seed = 42L))
        val second = bledProfile(bleed(speed = 1.0, seed = 42L))
        assertEquals(first.jitterPoints.size, second.jitterPoints.size)
        for (i in first.jitterPoints.indices) {
            assertEquals(first.jitterPoints[i], second.jitterPoints[i])
        }
        assertEquals(first, second)
    }

    @Test
    fun `wet edge band width and concentration follow radius and ink amount`() {
        val profile = bledProfile(bleed(speed = 1.0))
        val band = profile.wetEdgeBand
        assertTrue(band.width > 0.0)
        // 带宽 = 扩散半径 × 湿边宽度比例；浓度 = 墨量 × 基调，夹在 [0,1]。
        assertEquals(
            profile.diffusionRadius * InkBleedProfileConfig.Default.wetWidthRatio,
            band.width,
            TOLERANCE,
        )
        assertTrue(band.concentration > 0.0)
        assertTrue(band.concentration <= 1.0)
    }

    @Test
    fun `retract bleed spreads less than the onset contact`() {
        val onset = bledProfile(bleed(speed = 1.0, phase = StrokePhase.ONSET))
        val retract = bledProfile(bleed(speed = 1.0, phase = StrokePhase.RETRACT))
        // 落笔墨汁先落纸渗开略多；收笔墨汁将尽晕开最少，半径次序钉死。
        assertTrue(retract.diffusionRadius < onset.diffusionRadius)
        assertTrue(retract.spreadRatio < onset.spreadRatio)
    }

    @Test
    fun `rough paper produces larger edge burr amplitude`() {
        val smooth = bledProfile(bleed(
            speed = 1.0,
            config = InkBleedProfileConfig(roughness = 0.1),
        ))
        val coarse = bledProfile(bleed(
            speed = 1.0,
            config = InkBleedProfileConfig(roughness = 0.9),
        ))
        fun maxBurr(p: InkBleedProfileSnapshot): Double =
            p.jitterPoints.maxOf { abs(it.radialRatio) }
        assertTrue(maxBurr(coarse) > maxBurr(smooth))
    }

    @Test
    fun `zero speed rejected as unsupported`() {
        val result = bleed(speed = 0.0)
        assertTrue(result is InkBleedResult.Unsupported)
        assertEquals(
            InkBleedRejectionReason.SPEED_NON_POSITIVE,
            (result as InkBleedResult.Unsupported).reason,
        )
    }

    @Test
    fun `pressure outside zero one range rejected`() {
        val tooHard = bleed(speed = 1.0, pressure = 1.4)
        val tooLight = bleed(speed = 1.0, pressure = -0.2)
        assertTrue(tooHard is InkBleedResult.Unsupported)
        assertTrue(tooLight is InkBleedResult.Unsupported)
        assertEquals(
            InkBleedRejectionReason.PRESSURE_OUT_OF_RANGE,
            (tooHard as InkBleedResult.Unsupported).reason,
        )
        assertEquals(
            InkBleedRejectionReason.PRESSURE_OUT_OF_RANGE,
            (tooLight as InkBleedResult.Unsupported).reason,
        )
    }

    @Test
    fun `non positive absorbency rejected`() {
        val zeroAbsorb = bleed(
            speed = 1.0,
            config = InkBleedProfileConfig(absorbency = 0.0),
        )
        val negativeAbsorb = bleed(
            speed = 1.0,
            config = InkBleedProfileConfig(absorbency = -0.5),
        )
        assertTrue(zeroAbsorb is InkBleedResult.Unsupported)
        assertTrue(negativeAbsorb is InkBleedResult.Unsupported)
        assertEquals(
            InkBleedRejectionReason.ABSORBENCY_NON_POSITIVE,
            (zeroAbsorb as InkBleedResult.Unsupported).reason,
        )
        assertEquals(
            InkBleedRejectionReason.ABSORBENCY_NON_POSITIVE,
            (negativeAbsorb as InkBleedResult.Unsupported).reason,
        )
    }

    @Test
    fun `zero jitter sample count rejected`() {
        val result = bleed(
            speed = 1.0,
            config = InkBleedProfileConfig(jitterSampleCount = 0),
        )
        assertTrue(result is InkBleedResult.Unsupported)
        assertEquals(
            InkBleedRejectionReason.JITTER_COUNT_NON_POSITIVE,
            (result as InkBleedResult.Unsupported).reason,
        )
    }

    @Test
    fun `negative diffusion radius cap rejected`() {
        val result = bleed(
            speed = 1.0,
            config = InkBleedProfileConfig(maxDiffusionRadius = -1.0),
        )
        assertTrue(result is InkBleedResult.Unsupported)
        assertEquals(
            InkBleedRejectionReason.MAX_RADIUS_NEGATIVE,
            (result as InkBleedResult.Unsupported).reason,
        )
    }

    @Test
    fun `roughness outside zero one range rejected`() {
        val result = bleed(
            speed = 1.0,
            config = InkBleedProfileConfig(roughness = 1.3),
        )
        assertTrue(result is InkBleedResult.Unsupported)
        assertEquals(
            InkBleedRejectionReason.ROUGHNESS_OUT_OF_RANGE,
            (result as InkBleedResult.Unsupported).reason,
        )
    }

    @Test
    fun `same inputs twice produce an identical result`() {
        val first = bleed(speed = 2.0, pressure = 0.6, phase = StrokePhase.ONSET, seed = 11L)
        val second = bleed(speed = 2.0, pressure = 0.6, phase = StrokePhase.ONSET, seed = 11L)
        assertEquals(first, second)
    }

    @Test
    fun `non finite input reported as insufficient data`() {
        val nanSpeed = bleed(speed = Double.NaN)
        val infPressure = bleed(speed = 1.0, pressure = Double.POSITIVE_INFINITY)
        assertTrue(nanSpeed is InkBleedResult.InsufficientData)
        assertTrue(infPressure is InkBleedResult.InsufficientData)
        assertEquals(
            InkBleedInsufficientReason.NON_FINITE_INPUT,
            (nanSpeed as InkBleedResult.InsufficientData).reason,
        )
        assertEquals(
            InkBleedInsufficientReason.NON_FINITE_INPUT,
            (infPressure as InkBleedResult.InsufficientData).reason,
        )
    }

    @Test
    fun `low ink amount lands in dried state with zero wet band`() {
        // 零压感 + 快行笔：墨量 = 速度副项 0.3 × 低 speedTerm，低于干透阈值。
        val result = bleed(speed = 30.0, pressure = 0.0)
        assertTrue(result is InkBleedResult.Dried)
        val dried = result as InkBleedResult.Dried
        assertEquals(DriedReason.LOW_INK_AMOUNT, dried.reason)
        assertEquals(0.0, dried.profile.wetEdgeBand.width, TOLERANCE)
        assertEquals(0.0, dried.profile.wetEdgeBand.concentration, TOLERANCE)
        assertTrue(dried.profile.inkAmount < InkBleedProfileConfig.Default.dryInkThreshold)
    }

    @Test
    fun `different seed diverges the jitter radial offsets`() {
        val a = bledProfile(bleed(speed = 1.0, seed = 1L))
        val b = bledProfile(bleed(speed = 1.0, seed = 999L))
        assertTrue(a.jitterPoints.zip(b.jitterPoints).any { (p, q) ->
            p.radialRatio != q.radialRatio || p.angleRadians != q.angleRadians
        })
    }

    private companion object {
        /** 浮点容差：纯 JVM 双精度推演，单测不绑像素级精度。 */
        const val TOLERANCE: Double = 1e-6
    }
}
