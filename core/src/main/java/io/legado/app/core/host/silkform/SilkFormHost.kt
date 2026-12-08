package io.legado.app.core.host.silkform

import io.legado.app.core.host.silkform.SilkFormCode.ERR_NAN
import io.legado.app.core.host.silkform.SilkFormCode.ERR_NEGATIVE
import io.legado.app.core.host.silkform.SilkFormCode.OK
import io.legado.app.core.host.silkform.SilkFormCode.ERR_OUT_OF_RANGE
import io.legado.app.core.host.silkform.SilkFormCode.ERR_ZERO_DENSITY
import kotlin.math.max
import kotlin.math.min

/**
 * Host：对单条经纬采样做换算。
 * 设计取向：先校验再计算，任何越界都返回带错误码的确定结果，调用方无需 try/catch。
 */
class SilkFormHost {

    /** 密度上限：超过视为采样失真，不参与周期换算；取值依据是绢帛底纹渲染可分辨的上限。 */
    private val maxDensity = 1.0e6

    /** 张力上限：拉力超过此值说明样本断经风险高，按越界处理。 */
    private val maxTension = 1.0e4

    /** 入口：分析一条样本；返回结果中的 errorCode 非 0 时，其余指标给兜底常量，不保留 NaN。 */
    fun analyze(sample: SilkFormSample): SilkFormResult {
        val code = validate(sample)
        if (code != OK) {
            return SilkFormResult(
                periodWarp = FALLBACK_PERIOD,
                periodWeft = FALLBACK_PERIOD,
                anisotropy = FALLBACK_ANISOTROPY,
                gloss = FALLBACK_GLOSS,
                errorCode = code
            )
        }
        return compute(sample)
    }

    /** 校验顺序写死：先非有限（NaN / ±∞），再负值，再零密度，最后量级越界；顺序固定便于测试逐条对照。 */
    private fun validate(sample: SilkFormSample): Int {
        if (anyNonFinite(sample)) return ERR_NAN
        if (anyNegative(sample)) return ERR_NEGATIVE
        if (sample.warpDensity <= 0.0 || sample.weftDensity <= 0.0) return ERR_ZERO_DENSITY
        if (sample.warpDensity > maxDensity || sample.weftDensity > maxDensity) return ERR_OUT_OF_RANGE
        if (sample.warpTension > maxTension || sample.weftTension > maxTension) return ERR_OUT_OF_RANGE
        return OK
    }

    private fun anyNonFinite(s: SilkFormSample): Boolean {
        return !s.warpDensity.isFinite() || !s.weftDensity.isFinite() ||
            !s.warpTension.isFinite() || !s.weftTension.isFinite()
    }

    private fun anyNegative(s: SilkFormSample): Boolean {
        return s.warpDensity < 0.0 || s.weftDensity < 0.0 ||
            s.warpTension < 0.0 || s.weftTension < 0.0
    }

    /** 有效样本的核心换算：周期取密度倒数；各向异性取大周期比小周期；光泽由张力调和度与密度调和度合成。 */
    private fun compute(s: SilkFormSample): SilkFormResult {
        val periodWarp = 1.0 / s.warpDensity
        val periodWeft = 1.0 / s.weftDensity
        val anisotropy = anisotropyOf(periodWarp, periodWeft)
        val gloss = glossOf(s.warpTension, s.weftTension, s.warpDensity, s.weftDensity)
        return SilkFormResult(
            periodWarp = periodWarp,
            periodWeft = periodWeft,
            anisotropy = anisotropy,
            gloss = gloss,
            errorCode = OK
        )
    }

    /** 各向异性：周期大者比小者，结果恒 ≥1；相等时为 1，代表经纬对称、无方向偏向。 */
    private fun anisotropyOf(pw: Double, pwe: Double): Double {
        val high = max(pw, pwe)
        val low = min(pw, pwe)
        return high / low
    }

    /**
     * 光泽度：张力调和度 = 1 - |张力差|/两者之和；密度调和度同理。
     * 两者各占一半权重，再夹到 0..1。张力悬殊会让纱线绷紧发硬，反光发死；密度悬殊则纹理参差。
     */
    private fun glossOf(tw: Double, twe: Double, dw: Double, dwe: Double): Double {
        val tensionBalance = balance(tw, twe)
        val densityBalance = balance(dw, dwe)
        val raw = 0.5 * tensionBalance + 0.5 * densityBalance
        return raw.coerceIn(0.0, 1.0)
    }

    /** 调和度：两数和为 0 时返回 1（视作对称）；否则用 1 - 差/和 表达接近程度。 */
    private fun balance(a: Double, b: Double): Double {
        val sum = a + b
        if (sum <= 0.0) return 1.0
        val diff = kotlin.math.abs(a - b)
        return (1.0 - diff / sum).coerceIn(0.0, 1.0)
    }

    /** 屈曲度：张力差相对两者均值的比例，张力越不齐屈曲越明显；和为零记 0。 */
    fun crimpFactor(tw: Double, twe: Double): Double {
        val mean = (tw + twe) / 2.0
        if (mean <= 0.0) return 0.0
        return (kotlin.math.abs(tw - twe) / mean).coerceIn(0.0, 1.0)
    }

    /** 调和平均密度：取倒数平均再还原，疏密悬殊时比算术平均更能反映实际交织松紧。 */
    fun harmonicDensity(dw: Double, dwe: Double): Double {
        if (dw <= 0.0 || dwe <= 0.0) return 0.0
        return 2.0 * dw * dwe / (dw + dwe)
    }

    /** 手感指数：密度调和与张力调和各占一半，值越高纱线贴手越柔；供磨砂毛玻璃柔度参考。 */
    fun handFeel(tw: Double, twe: Double, dw: Double, dwe: Double): Double {
        val tensionBalance = balance(tw, twe)
        val densityBalance = balance(dw, dwe)
        return (0.5 * tensionBalance + 0.5 * densityBalance).coerceIn(0.0, 1.0)
    }

    /** 反光角度估算：光泽越高反光越趋近正面直射，角度从掠射 20° 到正面 90° 线性映射。 */
    fun lusterAngle(gloss: Double): Double {
        val clamped = gloss.coerceIn(0.0, 1.0)
        return 20.0 + 70.0 * clamped
    }

    /** 织纹重复距离：周期乘以基准边长 100，得到可铺陈的纹格重复长度。 */
    fun repeatDistance(period: Double): Double {
        if (period <= 0.0) return 0.0
        return period * BASE_SIDE
    }

    /** 张力散布：两张力极差，用于判断是否需要在渲染时拉开经纬层次。 */
    fun tensionSpread(tw: Double, twe: Double): Double {
        return kotlin.math.abs(tw - twe)
    }

    /** 纹理大类：各向异性低取平纹，中取斜纹，高取缎纹；光泽只作辅助说明不改主判定。 */
    fun classifyTexture(anisotropy: Double, gloss: Double): SilkTexture {
        return when {
            anisotropy >= SilkTextureRule.ANISOTROPY_SATIN -> SilkTexture.SATIN
            anisotropy >= SilkTextureRule.ANISOTROPY_TWILL -> SilkTexture.TWILL
            else -> SilkTexture.PLAIN
        }
    }

    /** 光泽档位：连续光泽度三档离散化，边界值归高档，与染色落阶口径保持一致。 */
    fun glossBandOf(gloss: Double): SilkGlossBand {
        val clamped = gloss.coerceIn(0.0, 1.0)
        return when {
            clamped >= SilkTextureRule.GLOSS_LUSTROUS -> SilkGlossBand.LUSTROUS
            clamped >= SilkTextureRule.GLOSS_MATT -> SilkGlossBand.SHEEN
            else -> SilkGlossBand.MATT
        }
    }

    companion object {
        /** 兜底周期：1.0 对应密度 1，仅用于错误结果占位，避免下游渲染拿到 NaN。 */
        const val FALLBACK_PERIOD = 1.0
        const val FALLBACK_ANISOTROPY = 1.0
        const val FALLBACK_GLOSS = 0.0
        private const val BASE_SIDE = 100.0
    }
}
