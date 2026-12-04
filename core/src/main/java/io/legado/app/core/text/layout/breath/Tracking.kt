package io.legado.app.core.text.layout.breath

import kotlin.math.max
import kotlin.math.min

/**
 * 字距收放结果（不可变）。
 *
 * @property gapPx 生效字距 px；恒落在归一化后的 [minGapPx, maxGapPx] 内。
 * @property clamped 基准缝越界、被钳回边界的留痕。
 * @property invalid 边界非法（minGap > maxGap），已按大小序归一后钳回。
 */
data class TrackingResult(
    val gapPx: Double,
    val clamped: Boolean,
    val invalid: Boolean,
)

/**
 * 按密度档出字距：DENSE 收到下限，AIRY 放到上限，NORMAL 保基准缝。
 *
 * 〔钳制口径〕边界非法（minGap > maxGap）判 invalid，先按大小序归一，再出缝；
 * 基准缝越界钳回边界并标 clamped。最终缝恒在 [min, max] 内，不允许负缝把字叠在一起。
 *
 * 〔纯函数〕不改入参；同输入两次结果逐字段一致；本层只算缝宽，不画字。
 */
class Tracking {

    /**
     * 出一档字距。
     *
     * @param density 密度档（[DensityTier]）。
     * @param baseGapPx 基准缝 px；NORMAL 档直接采用，越界钳回。
     * @param minGapPx 字距下限 px。
     * @param maxGapPx 字距上限 px。
     */
    fun tracking(
        density: DensityTier,
        baseGapPx: Double,
        minGapPx: Double,
        maxGapPx: Double,
    ): TrackingResult {
        val invalid = minGapPx > maxGapPx
        val lo = min(minGapPx, maxGapPx)
        val hi = max(minGapPx, maxGapPx)
        val raw = when (density) {
            DensityTier.DENSE -> lo
            DensityTier.AIRY -> hi
            DensityTier.NORMAL -> baseGapPx
        }
        val clamped = raw < lo || raw > hi
        val gap = raw.coerceIn(lo, hi)
        // 区间不变量：钳制后缝宽必须落在归一区间内，越界即实现事故，不静默放行。
        check(gap in lo..hi)
        return TrackingResult(gap, clamped, invalid)
    }
}
