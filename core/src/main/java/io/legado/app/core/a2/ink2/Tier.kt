package io.legado.app.core.a2.ink2

import kotlin.math.abs

/**
 * 墨分五色：焦最枯黑，清最浅近白，档位按明度自左向右递增。
 * 顺序即深浅序，取深档时直接回退下标。
 */
enum class InkTier { JIAO, NONG, ZHONG, DAN, QING }

/**
 * 明度归档结果。
 *
 * @param tier 归档档位；invalid 时按钳后明度归档，不返 null
 * @param lightness 参与归档的明度（越界已钳入 0..1）
 * @param invalid 明度不在 0..1（含非有限值），已钳制兜底
 * @param ambiguous 落在相邻两档中点 ±[AMBIGUITY_BAND] 抖动带内，取深档
 */
data class TierResult(
    val tier: InkTier,
    val lightness: Double,
    val invalid: Boolean,
    val ambiguous: Boolean,
)

/**
 * 按明度把墨色归档到五档。
 *
 * 为什么阈值带取 0.2/0.4/0.6/0.8 等分：五档在明度轴上等宽才不偏向任一浓淡；
 * 抖动带单独绕开中点，是因为临界明度在取色噪声下本就两可，硬归一档会让同一处
 * 墨色在两次采样间跳档，先压进深档更稳。
 */
object Tier {

    /** 抖动带半宽：距档间中点在此范围内视为两档难分。 */
    const val AMBIGUITY_BAND = 0.02

    /** 五档明度上界（不含）：焦[0,.2)、浓[.2,.4)、重[.4,.6)、淡[.6,.8)、清[.8,1]。 */
    private val bandUpper = doubleArrayOf(0.2, 0.4, 0.6, 0.8, 1.0)

    /** 相邻两档的分界中点，与 bandUpper 同位。 */
    private val midpoints = doubleArrayOf(0.2, 0.4, 0.6, 0.8)

    /** 归档入口：先钳制明度，再判抖动带，最后选档；任何非法输入不抛到内核边界。 */
    fun classify(lightness: Double): TierResult {
        val invalid = !lightness.isFinite() || lightness < 0.0 || lightness > 1.0
        val clamped = if (!lightness.isFinite()) 0.0 else lightness.coerceIn(0.0, 1.0)
        val ambiguous = midpoints.any { abs(clamped - it) <= AMBIGUITY_BAND }
        val tier = resolve(clamped, ambiguous)
        return TierResult(tier = tier, lightness = clamped, invalid = invalid, ambiguous = ambiguous)
    }

    /** 抖动带内取深档：临界值不被采样波动抬到浅档；已在最深档不再回退。 */
    private fun resolve(value: Double, ambiguous: Boolean): InkTier {
        var index = bandUpper.indexOfFirst { value < it }
        if (index < 0) index = InkTier.values().size - 1
        if (ambiguous && index > 0) index--
        return InkTier.values()[index]
    }
}
