package io.legado.app.core.text.layout.breath

/**
 * 密度三档：密排 / 常态 / 疏排。
 *
 * 〔档义〕DENSE 字挤，字距向下限收；AIRY 字疏，字距向上限放；NORMAL 保基准缝。
 */
enum class DensityTier {
    DENSE,
    NORMAL,
    AIRY,
}

/**
 * 密度估计结果（不可变）。
 *
 * @property density 字数 / 跨度 px；跨度非正判 invalid，记 0.0。
 * @property tier 三档判定结果；invalid 时回落 NORMAL。
 * @property invalid 跨度 ≤0 无法估计，或注入阈值逆序不可用。
 * @property assumed 阈值逆序（下界 > 上界），已回落默认阈值的留痕。
 */
data class DensityResult(
    val density: Double,
    val tier: DensityTier,
    val invalid: Boolean,
    val assumed: Boolean,
)

/**
 * 密度估计器：`glyphCount / spanPx`，按可注入阈值分三档。
 *
 * 〔口径〕密度 = 字数 / 跨度 px，密度越高字越挤；跨度 ≤0 不做除法，返 0 标 invalid。
 * 阈值两道：[airyCut] 密度低于此归 AIRY，[denseCut] 密度高于此归 DENSE，之间为 NORMAL。
 * 注入阈值逆序（airyCut > denseCut）判 invalid，回落默认阈值并标 assumed，不抛异常。
 *
 * 〔纯函数〕不改入参；同输入两次结果逐字段一致；不读资产、不绑平台。
 */
class Density(
    private val airyCut: Double = DEFAULT_AIRY_CUT,
    private val denseCut: Double = DEFAULT_DENSE_CUT,
) {

    /** 阈值是否有序：下界（疏排切点）不得高于上界（密排切点）。 */
    private val thresholdsOrdered: Boolean = airyCut <= denseCut

    /**
     * 估计一段跨度上的密度。
     *
     * @param glyphCount 段内字数；负数先钳 0，避免脏样本把密度顶成负档。
     * @param spanPx 段跨度 px；≤0 判 invalid。
     */
    fun estimate(glyphCount: Int, spanPx: Double): DensityResult {
        if (spanPx <= 0) {
            return DensityResult(0.0, DensityTier.NORMAL, invalid = true, assumed = false)
        }
        val assumed = !thresholdsOrdered
        val lo = if (assumed) DEFAULT_AIRY_CUT else airyCut
        val hi = if (assumed) DEFAULT_DENSE_CUT else denseCut
        val density = glyphCount.coerceAtLeast(0).toDouble() / spanPx
        val tier = when {
            density <= lo -> DensityTier.AIRY
            density >= hi -> DensityTier.DENSE
            else -> DensityTier.NORMAL
        }
        return DensityResult(density, tier, invalid = assumed, assumed = assumed)
    }

    companion object {

        /** 默认疏排切点：每 px 字数低于此归 AIRY。 */
        const val DEFAULT_AIRY_CUT: Double = 0.04

        /** 默认密排切点：每 px 字数高于此归 DENSE。 */
        const val DEFAULT_DENSE_CUT: Double = 0.08
    }
}
