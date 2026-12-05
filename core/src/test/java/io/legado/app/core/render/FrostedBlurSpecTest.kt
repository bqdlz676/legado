package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 磨砂模糊口径与采样表契约单测（纯 JVM，不依赖平台 / 视觉层运行时）。
 *
 * 锁定口径：档位决定降采样倍率与叠层基调；dp→px 按密度线性换算；小半径走两遍可分离
 * 高斯，大半径走多次小半径近似；低档落降级态；边缘统一夹边；tap 权重归一和为 1 且
 * 不超上限；叠层不透明度随半径衰减；半径 0 / 倍率 0 / 档位未知 / 密度 ≤0 / tap 上限
 * 越界 / 非有限输入各有独立拒绝态；同输入两次求解逐项确定。
 */
class FrostedBlurSpecTest {

    private fun plan(
        radiusDp: Double = 12.0,
        density: Double = 2.0,
        tier: RenderBudgetContract.DeviceTier? = RenderBudgetContract.DeviceTier.HIGH,
        maxTaps: Int = 9,
        downscaleOverride: Double? = null,
    ) = FrostedBlurSpecContract.Contract.plan(
        radiusDp,
        density,
        tier,
        maxTaps,
        downscaleOverride,
    )

    private fun requireSpecified(
        outcome: FrostedBlurSpecContract.FrostedBlurOutcome,
    ): FrostedBlurSpecContract.FrostedBlurOutcome.Specified {
        assertTrue("应落全量口径 Specified，实得 $outcome",
            outcome is FrostedBlurSpecContract.FrostedBlurOutcome.Specified)
        return outcome as FrostedBlurSpecContract.FrostedBlurOutcome.Specified
    }

    @Test
    fun `downscale factor follows tier profile and honors override`() {
        // 降采样倍率：高档 1/2、中档 1/3、低档 1/4；外部覆盖值在高档被原样采用。
        val high = requireSpecified(plan(tier = RenderBudgetContract.DeviceTier.HIGH))
        val medium = requireSpecified(plan(tier = RenderBudgetContract.DeviceTier.MEDIUM))
        val low = plan(tier = RenderBudgetContract.DeviceTier.LOW)
        val overridden = requireSpecified(
            plan(tier = RenderBudgetContract.DeviceTier.HIGH, downscaleOverride = 2.5),
        )

        assertEquals("高档默认倍率 2.0", 2.0, high.spec.downscaleFactor, 1e-9)
        assertEquals("中档默认倍率 3.0", 3.0, medium.spec.downscaleFactor, 1e-9)
        assertTrue("低档应落降级态", low is FrostedBlurSpecContract.FrostedBlurOutcome.Downgraded)
        val lowSpec = (low as FrostedBlurSpecContract.FrostedBlurOutcome.Downgraded).spec
        assertEquals("低档默认倍率 4.0", 4.0, lowSpec.downscaleFactor, 1e-9)
        assertEquals("外部倍率覆盖 2.5 被采用", 2.5, overridden.spec.downscaleFactor, 1e-9)
    }

    @Test
    fun `radius converts dp to pixel by density and shrinks on buffer`() {
        // dp→px：12.0dp × 密度 2.0 = 24.0px（≤ 可分离上界 24px，落 Specified）；1/2 降采样后缓冲层等效半径 12.0px。
        val resolved = requireSpecified(plan(radiusDp = 12.0, density = 2.0))
        assertEquals("全分辨率半径像素", 24.0, resolved.spec.radiusPx, 1e-9)
        assertEquals("缓冲层等效半径像素", 12.0, resolved.spec.shrunkenRadiusPx, 1e-9)
        assertEquals("换算函数与快照口径一致",
            24.0, FrostedBlurSpecContract.Contract.toPx(12.0, 2.0), 1e-9)
    }

    @Test
    fun `small radius chooses separable gaussian two passes`() {
        // 小半径：6px 不超可分离上界，走横纵两遍可分离高斯，passCount = 2。
        val resolved = requireSpecified(plan(radiusDp = 6.0, density = 1.0))
        assertEquals("小半径核形为可分离高斯",
            FrostedBlurSpecContract.KernelStyle.SEPARABLE_GAUSS, resolved.spec.kernelStyle)
        assertEquals("可分离两遍横纵", 2, resolved.spec.passCount)
    }

    @Test
    fun `large radius chooses repeated small gaussian approximation`() {
        // 大半径：40dp × 密度 3.0 = 120px 超上界，落 Approximated，三遍小核堆叠。
        val outcome = plan(radiusDp = 40.0, density = 3.0, tier = RenderBudgetContract.DeviceTier.HIGH)
        assertTrue("大半径应落近似态",
            outcome is FrostedBlurSpecContract.FrostedBlurOutcome.Approximated)
        val approx = outcome as FrostedBlurSpecContract.FrostedBlurOutcome.Approximated
        assertEquals("近似核形为多次小高斯",
            FrostedBlurSpecContract.KernelStyle.REPEATED_SMALL_GAUSS, approx.spec.kernelStyle)
        assertEquals("堆叠遍数 3", FrostedBlurSpecContract.Contract.APPROX_PASS_COUNT,
            approx.spec.passCount)
        assertTrue("近似理由留痕堆叠口径", approx.reason.contains("遍小核"))
    }

    @Test
    fun `low tier resolves downgraded spec with reason`() {
        // 低档降级：落 Downgraded，倍率 / 基调按低档剖面收窄，理由点明降级项。
        val outcome = plan(radiusDp = 10.0, density = 2.0, tier = RenderBudgetContract.DeviceTier.LOW)
        assertTrue("低档应落降级态",
            outcome is FrostedBlurSpecContract.FrostedBlurOutcome.Downgraded)
        val downgraded = outcome as FrostedBlurSpecContract.FrostedBlurOutcome.Downgraded
        assertEquals("低档基调不透明度 0.18", 0.18, downgraded.spec.overlayBaseOpacity, 1e-9)
        assertTrue("降级理由须点明低档", downgraded.reason.contains("低档"))
    }

    @Test
    fun `edge sampling policy clamps to edge`() {
        // 夹边策略：本契约只登记 CLAMP_TO_EDGE，三种可达态快照均带同一策略。
        val specified = requireSpecified(plan())
        val approximated = plan(radiusDp = 40.0, density = 3.0, tier = RenderBudgetContract.DeviceTier.HIGH)
        val downgraded = plan(tier = RenderBudgetContract.DeviceTier.LOW)
        assertEquals("全量口径夹边",
            FrostedBlurSpecContract.EdgePolicy.CLAMP_TO_EDGE, specified.spec.edgePolicy)
        assertEquals("近似口径夹边",
            FrostedBlurSpecContract.EdgePolicy.CLAMP_TO_EDGE,
            (approximated as FrostedBlurSpecContract.FrostedBlurOutcome.Approximated).spec.edgePolicy)
        assertEquals("降级口径夹边",
            FrostedBlurSpecContract.EdgePolicy.CLAMP_TO_EDGE,
            (downgraded as FrostedBlurSpecContract.FrostedBlurOutcome.Downgraded).spec.edgePolicy)
    }

    @Test
    fun `tap weights sum to one and stay non negative`() {
        // tap 权重：整表归一和为 1.0，单项权重非负；中心 tap 偏移为 0。
        val resolved = requireSpecified(plan(maxTaps = 9))
        val taps = resolved.taps
        val sum = taps.sumOf { it.weight }
        assertEquals("tap 权重和为 1.0", 1.0, sum, 1e-9)
        assertTrue("所有权重非负", taps.all { it.weight >= 0.0 })
        val center = taps.firstOrNull { it.offsetPx == 0.0 }
        assertTrue("存在中心 tap", center != null)
    }

    @Test
    fun `tap count respects caller upper cap and stays odd`() {
        // tap 上限：单维 tap 数不超过调用方上限，对称核总数为奇数。
        val resolved = requireSpecified(plan(maxTaps = 5))
        assertTrue("tap 数不超上限", resolved.taps.size <= 5)
        assertTrue("tap 总数为奇数", resolved.taps.size % 2 == 1)
        assertEquals("5 上限对称核取 5 个", 5, resolved.taps.size)
    }

    @Test
    fun `overlay opacity decays with radius and never exceeds base`() {
        // 透明度衰减：半径越大叠层越薄；两条口径衰减后均不超过各自档位基调。
        val small = requireSpecified(plan(radiusDp = 4.0, density = 1.0))
        val large = requireSpecified(plan(radiusDp = 18.0, density = 1.0))
        assertTrue("小半径叠层不透明度 ≤ 基调",
            small.spec.overlayOpacity <= small.spec.overlayBaseOpacity + 1e-9)
        assertTrue("大半径叠层不透明度 ≤ 基调",
            large.spec.overlayOpacity <= large.spec.overlayBaseOpacity + 1e-9)
        assertTrue("大半径衰减更多", large.spec.overlayOpacity < small.spec.overlayOpacity)
    }

    @Test
    fun `zero radius rejected as insufficient data`() {
        // 半径 0：零半径不构成模糊核，落 InsufficientData，不截断为最小半径兜底。
        val outcome = plan(radiusDp = 0.0, density = 2.0)
        assertTrue("零半径应被拒绝",
            outcome is FrostedBlurSpecContract.FrostedBlurOutcome.InsufficientData)
        val rejected = outcome as FrostedBlurSpecContract.FrostedBlurOutcome.InsufficientData
        assertTrue("理由须点明半径", rejected.reason.contains("半径"))
    }

    @Test
    fun `non positive downscale factor rejected`() {
        // 倍率 0 与负倍率：规格外输入，落 InsufficientData；小于 1 的放大倍率同样拒入。
        val zeroFactor = plan(downscaleOverride = 0.0)
        val negativeFactor = plan(downscaleOverride = -1.5)
        val upscaleFactor = plan(downscaleOverride = 0.6)
        assertTrue("倍率 0 被拒绝",
            zeroFactor is FrostedBlurSpecContract.FrostedBlurOutcome.InsufficientData)
        assertTrue("负倍率被拒绝",
            negativeFactor is FrostedBlurSpecContract.FrostedBlurOutcome.InsufficientData)
        assertTrue("小于 1 的放大倍率被拒绝",
            upscaleFactor is FrostedBlurSpecContract.FrostedBlurOutcome.InsufficientData)
    }

    @Test
    fun `unknown tier rejected not nearest tier`() {
        // 档位未知：null 不猜最近档位，落 InsufficientData，理由点明档位。
        val outcome = plan(tier = null)
        assertTrue("档位未知应被拒绝",
            outcome is FrostedBlurSpecContract.FrostedBlurOutcome.InsufficientData)
        val rejected = outcome as FrostedBlurSpecContract.FrostedBlurOutcome.InsufficientData
        assertTrue("理由须说明档位未知", rejected.reason.contains("档位"))
    }

    @Test
    fun `repeated calls with same input are deterministic`() {
        // 确定性：纯函数同输入两次求解，口径快照与 tap 表逐项相等，不夹带随机 / 时序因素。
        val first = requireSpecified(plan(radiusDp = 12.0, density = 2.0))
        val second = requireSpecified(plan(radiusDp = 12.0, density = 2.0))
        assertEquals("两次口径快照相等", first.spec, second.spec)
        assertEquals("两次 tap 表相等", first.taps, second.taps)
    }

    @Test
    fun `non positive density rejected`() {
        // 密度 ≤0：dp 无法换算像素，0 与负值均落 InsufficientData，不猜默认密度。
        val zeroDensity = plan(density = 0.0)
        val negativeDensity = plan(density = -2.0)
        assertTrue("密度 0 被拒绝",
            zeroDensity is FrostedBlurSpecContract.FrostedBlurOutcome.InsufficientData)
        assertTrue("负密度被拒绝",
            negativeDensity is FrostedBlurSpecContract.FrostedBlurOutcome.InsufficientData)
        val rejected = zeroDensity as FrostedBlurSpecContract.FrostedBlurOutcome.InsufficientData
        assertTrue("理由须点明密度", rejected.reason.contains("密度"))
    }

    @Test
    fun `tap cap below minimum rejected`() {
        // tap 上限越界：低于最小对称核宽度（3），1 与 2 均拒入，不就近补中心单点兜底。
        val oneTap = plan(maxTaps = 1)
        val twoTaps = plan(maxTaps = 2)
        assertTrue("上限 1 越界",
            oneTap is FrostedBlurSpecContract.FrostedBlurOutcome.InsufficientData)
        assertTrue("上限 2 越界",
            twoTaps is FrostedBlurSpecContract.FrostedBlurOutcome.InsufficientData)
        val rejected = oneTap as FrostedBlurSpecContract.FrostedBlurOutcome.InsufficientData
        assertTrue("理由须点明 tap 上限", rejected.reason.contains("tap"))
    }

    @Test
    fun `non finite inputs yield insufficient data`() {
        // 非有限输入：NaN / ±Infinity 参与半径换算与权重计算无意义，落 InsufficientData。
        val nanRadius = plan(radiusDp = Double.NaN)
        val infDensity = plan(density = Double.POSITIVE_INFINITY)
        val nanFactor = plan(downscaleOverride = Double.NaN)
        assertTrue("半径 NaN 未定",
            nanRadius is FrostedBlurSpecContract.FrostedBlurOutcome.InsufficientData)
        assertTrue("密度 Inf 未定",
            infDensity is FrostedBlurSpecContract.FrostedBlurOutcome.InsufficientData)
        assertTrue("倍率 NaN 未定",
            nanFactor is FrostedBlurSpecContract.FrostedBlurOutcome.InsufficientData)
    }

    @Test
    fun `layer order fixed background to foreground`() {
        // 叠层顺序：自下而上背景 → 降采样缓冲 → 模糊缓冲 → 毛玻璃叠层 → 前景，逐位钉死。
        val resolved = requireSpecified(plan())
        assertEquals("叠层序与固定表逐项一致",
            FrostedBlurSpecContract.Contract.LAYER_ORDER, resolved.spec.layerOrder)
        assertEquals("最下层为背景",
            FrostedBlurSpecContract.BlurLayerRole.BACKGROUND, resolved.spec.layerOrder.first())
        assertEquals("最上层为前景",
            FrostedBlurSpecContract.BlurLayerRole.FOREGROUND, resolved.spec.layerOrder.last())
    }
}
