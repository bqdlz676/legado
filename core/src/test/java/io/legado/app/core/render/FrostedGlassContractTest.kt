package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 磨砂毛玻璃合成参数契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：三档参数各自成立；可读性不足时自动加深叠色，达标不加深；触顶仍不足落
 * Clamped 并显式标记；低档无模糊只加叠色并标 degraded；辉光随档位单调；未知档位、
 * 非有限输入、负半径、越界亮度 / 对比度各有独立边界态；同输入两次求解结果确定。
 */
class FrostedGlassContractTest {

    private fun resolve(
        backgroundLuminance: Double,
        foregroundLuminance: Double,
        contrastTarget: Double = 4.5,
        tier: FrostedGlassContract.CapabilityTier? = FrostedGlassContract.CapabilityTier.HIGH,
        blurRadiusOverride: Double? = null,
    ) = FrostedGlassContract.Contract.resolve(
        backgroundLuminance,
        foregroundLuminance,
        contrastTarget,
        tier,
        blurRadiusOverride,
    )

    private fun requireResolved(outcome: FrostedGlassContract.FrostedOutcome):
        FrostedGlassContract.FrostedOutcome.Resolved {
        assertTrue("应求解成功，实得 $outcome",
            outcome is FrostedGlassContract.FrostedOutcome.Resolved)
        return outcome as FrostedGlassContract.FrostedOutcome.Resolved
    }

    @Test
    fun `high tier resolves full frosted profile with token blur radius`() {
        // 高档主路径：模糊 18.0dp 回 token，辉光 0.30 / 12.0dp，不标 degraded。
        val resolved = requireResolved(resolve(backgroundLuminance = 0.5, foregroundLuminance = 0.08))
        val params = resolved.params
        assertEquals("高档模糊半径 18.0dp", 18.0, params.blurRadiusDp, 1e-9)
        assertEquals("高档辉光强度 0.30", 0.30, params.glow.strength, 1e-9)
        assertEquals("高档辉光半径 12.0dp", 12.0, params.glow.radiusDp, 1e-9)
        assertTrue("高档不标 degraded", !resolved.degraded)
        assertTrue("叠色 alpha 落在 [0, 1]", params.overlay.alpha in 0.0..1.0)
    }

    @Test
    fun `medium tier resolves transition profile between high and low`() {
        // 中档主路径：模糊收窄 10.0dp，辉光 0.18 / 8.0dp，非 degraded。
        val resolved = requireResolved(
            resolve(
                backgroundLuminance = 0.5,
                foregroundLuminance = 0.9,
                contrastTarget = 3.0,
                tier = FrostedGlassContract.CapabilityTier.MEDIUM,
            ),
        )
        val params = resolved.params
        assertEquals("中档模糊半径 10.0dp", 10.0, params.blurRadiusDp, 1e-9)
        assertEquals("中档辉光强度 0.18", 0.18, params.glow.strength, 1e-9)
        assertEquals("中档辉光半径 8.0dp", 8.0, params.glow.radiusDp, 1e-9)
        assertTrue("中档不标 degraded", !resolved.degraded)
    }

    @Test
    fun `low tier degrades to overlay only and marks degraded`() {
        // 低档降级：按落文-设计规格:531 不走模糊，模糊半径 0.0、辉光关闭，结果标 degraded。
        val resolved = requireResolved(
            resolve(
                backgroundLuminance = 0.5,
                foregroundLuminance = 0.9,
                contrastTarget = 3.0,
                tier = FrostedGlassContract.CapabilityTier.LOW,
            ),
        )
        val params = resolved.params
        assertTrue("低档模糊半径为 0（不启用模糊）", params.blurRadiusDp == 0.0)
        assertEquals("低档辉光强度关闭", 0.0, params.glow.strength, 1e-9)
        assertEquals("低档辉光半径关闭", 0.0, params.glow.radiusDp, 1e-9)
        assertTrue("低档必须标 degraded", resolved.degraded)
        assertTrue("低档仍保留叠色维持可读性", params.overlay.alpha > 0.0)
    }

    @Test
    fun `insufficient contrast deepens overlay beyond tier base alpha`() {
        // 可读性不足自动加深：目标对比度 7.0 高于高档基调可达，叠色 alpha 必须被抬高。
        val resolved = requireResolved(
            resolve(backgroundLuminance = 0.45, foregroundLuminance = 0.08, contrastTarget = 7.0),
        )
        assertTrue("叠色 alpha 应高于高档基调 0.32", resolved.params.overlay.alpha > 0.32)
        assertTrue("加深后 alpha 不得触顶",
            resolved.params.overlay.alpha < FrostedGlassContract.Contract.MAX_OVERLAY_ALPHA)
    }

    @Test
    fun `clamped when overlay reaches top and contrast still insufficient`() {
        // 触顶标记：目标 21.0 超出叠色可达上限，必须落 Clamped，alpha 触顶 0.92 并带理由。
        val outcome = resolve(backgroundLuminance = 0.5, foregroundLuminance = 0.35, contrastTarget = 21.0)
        assertTrue("触顶仍不足应落 Clamped", outcome is FrostedGlassContract.FrostedOutcome.Clamped)
        val clamped = outcome as FrostedGlassContract.FrostedOutcome.Clamped
        assertEquals("叠色 alpha 触顶值",
            FrostedGlassContract.Contract.MAX_OVERLAY_ALPHA,
            clamped.params.overlay.alpha, 1e-9)
        assertTrue("理由须点明触顶", clamped.reason.contains("触顶"))
    }

    @Test
    fun `contrast already met does not deepen overlay`() {
        // 达标不加深：基调叠色已达目标对比度，alpha 必须保持档位基调，不做无谓加深。
        val resolved = requireResolved(
            resolve(backgroundLuminance = 0.2, foregroundLuminance = 0.9, contrastTarget = 3.0),
        )
        assertEquals("达标后叠色 alpha 保持高档基调 0.32",
            0.32, resolved.params.overlay.alpha, 1e-9)
    }

    @Test
    fun `warm glow strength and radius are monotonic across tiers`() {
        // 辉光三档单调：低 ≤ 中 ≤ 高；低档关闭，高档取满档。
        val low = requireResolved(resolve(0.5, 0.9, 2.0, FrostedGlassContract.CapabilityTier.LOW))
        val medium = requireResolved(resolve(0.5, 0.9, 2.0, FrostedGlassContract.CapabilityTier.MEDIUM))
        val high = requireResolved(resolve(0.5, 0.9, 2.0, FrostedGlassContract.CapabilityTier.HIGH))
        assertTrue("辉光强度 低 ≤ 中", low.params.glow.strength <= medium.params.glow.strength)
        assertTrue("辉光强度 中 ≤ 高", medium.params.glow.strength <= high.params.glow.strength)
        assertTrue("辉光半径 低 ≤ 中", low.params.glow.radiusDp <= medium.params.glow.radiusDp)
        assertTrue("辉光半径 中 ≤ 高", medium.params.glow.radiusDp <= high.params.glow.radiusDp)
    }

    @Test
    fun `unknown tier label resolves to unsupported not nearest tier`() {
        // 未知档位：规格外标签解析不出，resolve 落 Unsupported，不猜最近档位。
        assertEquals("未知标签解析不出档位", null, FrostedGlassContract.Contract.parseTier("台风"))
        val outcome = resolve(0.5, 0.9, tier = null)
        assertTrue("档位未知应落 Unsupported",
            outcome is FrostedGlassContract.FrostedOutcome.Unsupported)
        val unsupported = outcome as FrostedGlassContract.FrostedOutcome.Unsupported
        assertTrue("理由须说明档位未知", unsupported.reason.contains("档位"))
    }

    @Test
    fun `non finite inputs yield insufficient data`() {
        // 非有限输入：NaN / ±Infinity 参与对比度计算无意义，落 InsufficientData，不兜底。
        val nanBackground = resolve(Double.NaN, 0.9)
        val infForeground = resolve(0.5, Double.POSITIVE_INFINITY)
        val nanTarget = resolve(0.5, 0.9, Double.NaN)
        assertTrue("背景 NaN 应未定", nanBackground is FrostedGlassContract.FrostedOutcome.InsufficientData)
        assertTrue("前景 Inf 应未定", infForeground is FrostedGlassContract.FrostedOutcome.InsufficientData)
        assertTrue("对比度 NaN 应未定", nanTarget is FrostedGlassContract.FrostedOutcome.InsufficientData)
    }

    @Test
    fun `negative blur radius override yields unsupported`() {
        // 负半径：外部指定模糊半径为负属规格外输入，落 Unsupported，不截断为 0。
        val outcome = resolve(0.5, 0.9, 4.5, FrostedGlassContract.CapabilityTier.HIGH, -1.0)
        assertTrue("负半径应落 Unsupported",
            outcome is FrostedGlassContract.FrostedOutcome.Unsupported)
        val unsupported = outcome as FrostedGlassContract.FrostedOutcome.Unsupported
        assertTrue("理由须点明半径为负", unsupported.reason.contains("负"))
    }

    @Test
    fun `boundary luminance zero and one both resolve`() {
        // 边界亮度：0.0（纯黑）与 1.0（纯白）都是合法闭区间端点，必须可求解成功。
        val blackBackground = requireResolved(resolve(0.0, 1.0))
        val whiteBackground = requireResolved(resolve(1.0, 0.0))
        assertTrue("纯黑背景 + 亮前景可求解", blackBackground.params.overlay.alpha in 0.0..1.0)
        assertTrue("纯白背景 + 暗前景可求解", whiteBackground.params.overlay.alpha in 0.0..1.0)
    }

    @Test
    fun `repeated calls with same input are deterministic`() {
        // 确定性：纯函数同输入两次求解，参数集必须逐项相等，不夹带随机 / 时序因素。
        val first = requireResolved(resolve(0.5, 0.08, 4.5, FrostedGlassContract.CapabilityTier.HIGH))
        val second = requireResolved(resolve(0.5, 0.08, 4.5, FrostedGlassContract.CapabilityTier.HIGH))
        assertEquals("两次求解参数集相等", first.params, second.params)
        assertEquals("两次求解 degraded 标记一致", first.degraded, second.degraded)
    }

    @Test
    fun `contrast target outside range yields unsupported`() {
        // 对比度目标越界：低于 1.0 或高于 21.0 均落 Unsupported，不就近截断到端点。
        val tooLow = resolve(0.5, 0.9, 0.5)
        val tooHigh = resolve(0.5, 0.9, 22.0)
        assertTrue("目标 0.5 越界", tooLow is FrostedGlassContract.FrostedOutcome.Unsupported)
        assertTrue("目标 22.0 越界", tooHigh is FrostedGlassContract.FrostedOutcome.Unsupported)
    }

    @Test
    fun `luminance outside zero one range yields unsupported`() {
        // 亮度越界：有限值但超出 [0, 1] 闭区间落 Unsupported，不夹取到端点。
        val overOne = resolve(1.2, 0.9)
        val underZero = resolve(0.5, -0.3)
        assertTrue("亮度 1.2 越界", overOne is FrostedGlassContract.FrostedOutcome.Unsupported)
        assertTrue("亮度 -0.3 越界", underZero is FrostedGlassContract.FrostedOutcome.Unsupported)
    }
}
