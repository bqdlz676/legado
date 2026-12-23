package io.legado.app.core.a2.tagcloud2

/**
 * 一个字号档带：档序号、权重区间与字号缩放系数。
 *
 * 为什么档带独立成数据类：分档与装箱都要读同一套区间；把区间散在判断式里，
 * 调整档数时要改多处，容易出现高带与中带边界重叠或留缝。
 *
 * @param tierIndex 档序号（0 起，越小越重）
 * @param minWeight 带内权重下限（含）
 * @param maxWeight 带内权重上限（含）
 * @param fontScale 字号缩放系数；接线层按基础字号乘此系数出实际字号
 */
data class TierBand(
    val tierIndex: Int,
    val minWeight: Int,
    val maxWeight: Int,
    val fontScale: Double,
)

/**
 * 分档与装箱辅助件（第二支路）：按权重划三档、档位下压、行列坐标换算；门面收口口径。
 *
 * 为什么分档独立成件：核心件只认排序与容量，档带边界、降档下限这些规则单独维护，
 * 核心件保持纯编排；调档表时只动本件，不必改装箱流程。
 */
object CloudPacker {

    /** 高档字号系数：权重最大的一档。 */
    const val HIGH_SCALE: Double = 1.2

    /** 中档字号系数。 */
    const val MID_SCALE: Double = 1.0

    /** 低档字号系数：权重最小的一档。 */
    const val LOW_SCALE: Double = 0.85

    /**
     * 按最大权重划三档带；最大权重 ≤0 时三档都落在 0 权重上，不除零。
     *
     * 区间按权重三等分：高带 ≥ 上三分点，中带 ≥ 中三分点，其余进低带；边界权重
     * 归高不归低，保证重头标签一定进高档。
     */
    fun bands(maxWeight: Int): List<TierBand> {
        if (maxWeight <= 0) {
            return listOf(
                TierBand(0, 0, 0, HIGH_SCALE),
                TierBand(1, 0, 0, MID_SCALE),
                TierBand(2, 0, 0, LOW_SCALE),
            )
        }
        val highCut = maxWeight * 2 / 3
        val midCut = maxWeight / 3
        return listOf(
            TierBand(0, highCut, maxWeight, HIGH_SCALE),
            TierBand(1, midCut, highCut - 1, MID_SCALE),
            TierBand(2, 0, midCut - 1, LOW_SCALE),
        )
    }

    /**
     * 权重落档：从上往下匹配区间；落在档带外（脏值已钳零）回低档，不抛错。
     */
    fun tierOf(weight: Int, bands: List<TierBand>): Int {
        val safe = if (weight < 0) 0 else weight
        bands.forEach { band ->
            if (safe in band.minWeight..band.maxWeight) return band.tierIndex
        }
        return bands.lastOrNull()?.tierIndex ?: 2
    }

    /** 档位下压一档；已在低档停留，不回绕到高档。 */
    fun downgrade(tier: Int): Int {
        val next = tier + 1
        return if (next < CloudPlanner.TIER_COUNT) next else CloudPlanner.TIER_COUNT - 1
    }

    /** 行优先装箱的行序号：序号除以列数取整；列数非正回 0 不崩。 */
    fun rowOf(index: Int, columns: Int): Int =
        if (columns > 0) index / columns else 0

    /** 行优先装箱的列序号：序号对列数取余；列数非正回 0 不崩。 */
    fun colOf(index: Int, columns: Int): Int =
        if (columns > 0) index % columns else 0
}
