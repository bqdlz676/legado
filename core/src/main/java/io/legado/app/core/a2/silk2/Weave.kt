package io.legado.app.core.a2.silk2

/**
 * 经纬密度比对结果。
 *
 * 为什么把间距与密度分开记：间距是几何量，密度是单位长度内的丝根数，二者互为倒数；
 * 上层对账时既要看织纹疏密（节距），也要看两向是否配平（密度比），混在一个数里会丢口径。
 *
 * @param pitch 织纹节距（经、纬两向间距均值）；非法件记 0
 * @param densityRatio 纬密 / 经密（= 经线间距 / 纬线间距，间距越大越疏）；非法件记 1.0 兜底
 * @param skewed 两向密度偏离等密带，留痕供后续调整络路
 * @param invalid 任一间距非正：节距无从成立，判非法
 */
data class WeaveResult(
    val pitch: Double,
    val densityRatio: Double,
    val skewed: Boolean,
    val invalid: Boolean,
)

/**
 * 绢帛经纬密度分析器。
 *
 * 古代绢多为等密织物，两向密度应接近 1:1；偏离过大说明络路松紧不一，布面会起绺，
 * 故配平与否单列 skewed 痕，不并入非法件——偏密仍可用，只是品相有瑕。
 */
object Weave {

    /** 等密带下限：密度比容许偏低 15%。 */
    const val RATIO_LOW: Double = 0.85

    /** 等密带上限：密度比容许偏高 15%。 */
    const val RATIO_HIGH: Double = 1.15

    /**
     * 按经线间距 [warpSpacing] 与纬线间距 [weftSpacing] 出比对结果。
     *
     * 口径：两向间距任一 ≤0 判 invalid，节距记 0、密度比兜底 1.0；
     * 合法件密度比落在 [RATIO_LOW, RATIO_HIGH] 内为等密，越界标 skewed。
     */
    fun mesh(warpSpacing: Double, weftSpacing: Double): WeaveResult {
        if (warpSpacing <= 0.0 || weftSpacing <= 0.0) {
            return WeaveResult(pitch = 0.0, densityRatio = 1.0, skewed = false, invalid = true)
        }
        val pitch = (warpSpacing + weftSpacing) / 2.0
        val ratio = warpSpacing / weftSpacing
        val skewed = ratio < RATIO_LOW || ratio > RATIO_HIGH
        return WeaveResult(pitch = pitch, densityRatio = ratio, skewed = skewed, invalid = false)
    }
}
