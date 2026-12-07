package io.legado.app.core.typescale.fit

/**
 * 字号上下限钳制回执（不可变）。
 *
 * @property size 夹后字号。
 * @property clippedLow 候选是否低于下限、被抬到下限。
 * @property clippedHigh 候选是否高于上限、被压到上限。
 * @property swapped 入参下限大于上限时已自动交换并留痕；交换避免边界配置写反导致整页不可用。
 */
data class ClampResult(
    val size: Float,
    val clippedLow: Boolean,
    val clippedHigh: Boolean,
    val swapped: Boolean,
)

/**
 * 上下限钳制：把反解字号收进 [minSize, maxSize] 合法域。
 *
 * 〔规则〕
 *  - 边界必须为正；任一界限非正时整组回落为不限幅（原样返回候选），不在层内伪造默认档位。
 *  - [minSize] > [maxSize] 视为配置写反，交换后再夹并标 [ClampResult.swapped]。
 *  - 钳制只动数值边界；"低于最小档改走最小档兜底"的业务留痕归 [FitVerdict]。
 */
object FitClamp {

    fun clamp(raw: Float, minSize: Float, maxSize: Float): ClampResult {
        if (minSize <= 0f || maxSize <= 0f || raw.isNaN()) {
            return ClampResult(raw.coerceAtLeast(0f), clippedLow = false, clippedHigh = false, swapped = false)
        }
        var lo = minSize
        var hi = maxSize
        var swapped = false
        if (lo > hi) {
            val t = lo
            lo = hi
            hi = t
            swapped = true
        }
        if (raw < lo) return ClampResult(lo, clippedLow = true, clippedHigh = false, swapped)
        if (raw > hi) return ClampResult(hi, clippedLow = false, clippedHigh = true, swapped)
        return ClampResult(raw, clippedLow = false, clippedHigh = false, swapped)
    }
}
