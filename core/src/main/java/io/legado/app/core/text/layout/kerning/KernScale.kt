package io.legado.app.core.text.layout.kerning

import kotlin.math.abs

/**
 * 缩放后一字对结果（不可变）。
 *
 * @param left 前字类。@param right 后字类。
 * @param ratio 查表生效比。
 * @param gapPx 换算后缝宽（px）；超最大绝对缝被钳后写钳后值。
 * @param clamped 表项比越界钳制留痕，回源 [PairTable]。
 * @param fallback 未登记回落 0 留痕。
 * @param excess 换算缝宽超可注入最大绝对值被钳制的留痕。
 */
data class ScaledEntry(
    val left: GlyphClass,
    val right: GlyphClass,
    val ratio: Double,
    val gapPx: Double,
    val clamped: Boolean,
    val fallback: Boolean,
    val excess: Boolean,
)

/**
 * 整表缩放快照（不可变）。
 *
 * @param entries 登记字对的逐项缩放结果。
 * @param charSizePx 生效字号（px）；入参 ≤0 钳到 1。
 * @param densityScale 生效密度缩放；入参 ≤0 钳到 1。
 * @param inputClamped 字号或密度入参被钳 1 的留痕。
 */
data class ScaledResult(
    val entries: List<ScaledEntry>,
    val charSizePx: Double,
    val densityScale: Double,
    val inputClamped: Boolean,
)

/**
 * 把比值表按字号与密度换算成像素缝。
 *
 * 〔缩放口径〕缝宽 = 比 × 字号 × 密度；字号是缝宽的基准 em，密度是设备倍率。
 * 两者 ≤0 属非法入参，钳到 1 并标 [ScaledResult.inputClamped]，不抛。
 *
 * 〔上限口径〕可注入最大绝对缝默认 0.5 × 字号；超出后向 ± 界内钳制并标 [excess]，
 * 防止配置比放大后把行撑飞。上限可注入覆写；上限 ≤0 时不做上限钳制，避免把缝清成 0。
 */
object KernScale {

    /** 缺省最大绝对缝占字号比：半字宽，再多必然刺眼。 */
    const val DEFAULT_MAX_ABS_RATIO: Double = 0.5

    /**
     * 整表换算。
     *
     * @param table 字对比表。
     * @param charSizePx 字号（px）；≤0 钳 1。
     * @param densityScale 密度倍率；≤0 钳 1。
     * @param maxAbsGapPx 最大绝对缝（px）；null 取缺省 0.5 × 生效字号。
     */
    fun scaled(
        table: PairTable,
        charSizePx: Double,
        densityScale: Double,
        maxAbsGapPx: Double? = null,
    ): ScaledResult {
        val sizeClamped = charSizePx <= 0
        val densityClamped = densityScale <= 0
        val size = if (sizeClamped) 1.0 else charSizePx
        val density = if (densityClamped) 1.0 else densityScale
        val cap = maxAbsGapPx ?: (DEFAULT_MAX_ABS_RATIO * size)

        val entries = table.snapshot().map { (left, right, kern) ->
            val raw = kern.ratio * size * density
            val excess = cap > 0 && abs(raw) > cap
            val gap = when {
                excess && raw > 0 -> cap
                excess -> -cap
                else -> raw
            }
            ScaledEntry(left, right, kern.ratio, gap, kern.clamped, kern.fallback, excess)
        }
        return ScaledResult(
            entries = entries,
            charSizePx = size,
            densityScale = density,
            inputClamped = sizeClamped || densityClamped,
        )
    }
}
