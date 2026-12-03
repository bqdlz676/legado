package io.legado.app.core.text.layout.glow

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 多级叠加权重结果：归一后各级权重与 falloff 是否被钳制。
 *
 * @property weights 各级权重（和归一为 1.0，内层最重、外层递减）。
 * @property clamped falloff 越界（≤0 或 ≥1，含非有限）被钳制过。
 */
data class BlendWeights(
    val weights: List<Double>,
    val clamped: Boolean,
)

/**
 * 一级辉光贡献：待混色 ARGB 与该级权重。
 *
 * @property argb 该级辉光颜色（打包 ARGB）。
 * @property weight 该级叠加权重（≥0）。
 */
data class GlowContribution(
    val argb: Int,
    val weight: Double,
)

/**
 * 多级辉光叠加：几何衰减权重表 + 按权重合成 ARGB。本件只做加权混色与通道钳制，
 * 不跑模糊卷积；各级色值由上层过门后提供。
 */
object GlowBlend {

    /** falloff 安全区间下限：再小外层权重瞬间归零，塔只剩紧光一层。 */
    private const val FALLOFF_MIN: Double = 0.1

    /** falloff 安全区间上限：再大各级权重拉平，远近光晕分不出层。 */
    private const val FALLOFF_MAX: Double = 0.9

    /** falloff 非法兜底值：中性衰减，内层略重、外层略轻。 */
    private const val FALLOFF_FALLBACK: Double = 0.5

    /** 归一化容差：权重和与 1.0 偏差校验用。 */
    const val EPS: Double = 1e-9

    /**
     * 出各级几何衰减权重：raw_i = falloff^i，逐项除总和归一。falloff ≤0 或 ≥1
     * （含非有限）钳进安全区间并标 [clamped]；级数 <1 兜底为 1，不造空表。
     * raw 和非正 / 非有限时退化为各级等权，保证归一可成，不抛。
     */
    fun weights(levels: Int, falloff: Double): BlendWeights {
        val levelCount = levels.coerceAtLeast(1)
        val falloffClamped = !falloff.isFinite() || falloff <= 0.0 || falloff >= 1.0
        val safeFalloff = when {
            !falloff.isFinite() -> FALLOFF_FALLBACK
            falloff <= 0.0 -> FALLOFF_FALLBACK
            falloff >= 1.0 -> FALLOFF_MAX
            else -> falloff
        }

        val raw = ArrayList<Double>(levelCount)
        var sum = 0.0
        for (i in 0 until levelCount) {
            val w = safeFalloff.pow(i)
            raw += w
            sum += w
        }

        val normalized = if (sum > 0.0 && sum.isFinite()) {
            raw.map { it / sum }
        } else {
            List(levelCount) { 1.0 / levelCount }
        }
        return BlendWeights(normalized, falloffClamped)
    }

    /**
     * 按权重合成：底色占剩余权重（1 − 已分配权重），其余由各级贡献加权；四通道
     * （A/R/G/B）同口径混合后逐项钳 0..255。权重和超过 1 时底色余量记 0，不再补底；
     * 贡献表为空直接回底色，不除零、不抛。
     */
    fun composite(baseArgb: Int, contributions: List<GlowContribution>): Int {
        val base = decode(baseArgb)
        val allocated = contributions.sumOf { it.weight.coerceAtLeast(0.0) }
        val baseRemain = (1.0 - allocated).coerceAtLeast(0.0)

        val acc = DoubleArray(4) { base[it] * baseRemain }
        for (c in contributions) {
            val w = c.weight.coerceAtLeast(0.0)
            if (w == 0.0) continue
            val px = decode(c.argb)
            for (ch in 0..3) {
                acc[ch] += w * px[ch]
            }
        }

        val a = acc[0].roundToInt().coerceIn(0, 255)
        val r = acc[1].roundToInt().coerceIn(0, 255)
        val g = acc[2].roundToInt().coerceIn(0, 255)
        val b = acc[3].roundToInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** 拆打包 ARGB 为 [A, R, G, B]，各通道 0..255。 */
    private fun decode(argb: Int): IntArray = intArrayOf(
        (argb ushr 24) and 0xFF,
        (argb ushr 16) and 0xFF,
        (argb ushr 8) and 0xFF,
        argb and 0xFF,
    )
}
