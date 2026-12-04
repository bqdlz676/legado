package io.legado.app.core.text.layout.autofit

import kotlin.math.pow

/**
 * 降字号阶梯回执（不可变）。
 *
 * @property rungs 候选降档倍率，由柔到刚排列，不含基准 1.0；空列表示无可用降档。
 * @property merged 相邻档差小于合并阈值时，是否合并过近档位。
 * @property droppedCount 跌破字号下限被剔除的档数。
 * @property empty 剔除与合并后无可用档。
 */
data class LadderResult(
    val rungs: List<Double>,
    val merged: Boolean,
    val droppedCount: Int,
    val empty: Boolean,
)

/**
 * 阶梯装配：按倍率逐档下探，剔除越下限档，合并肉眼不可辨的近邻档。
 *
 * 〔为什么合并近邻档〕两档差不足 0.01 时试排结果几乎相同，逐档空转只增加裁决面；
 * 合并后保留较柔一档，避免同档重复试排把字号多压一层。
 */
object Ladder {

    /** 缺省每档倍率：一档即回落到下限附近，不再连降。 */
    const val PER_RUNG_RATIO: Double = 0.92

    /** 相邻档差小于此值视为同一档。 */
    const val PLATEAU_EPS: Double = 0.01

    /**
     * 生成降档序列。
     *
     * @param stepDown 最多降档数；非正按无档处理。
     * @param minScale 字号下限倍率；低于它的档整档剔除。
     * @param perRung 每档倍率；非法时回落 [PER_RUNG_RATIO]。
     */
    fun build(stepDown: Int, minScale: Double, perRung: Double = PER_RUNG_RATIO): LadderResult {
        if (stepDown < 1) {
            return LadderResult(emptyList(), merged = false, droppedCount = 0, empty = true)
        }
        val ratio = if (perRung <= 0.0 || perRung > 1.0) PER_RUNG_RATIO else perRung

        val raw = ArrayList<Double>(stepDown)
        for (i in 1..stepDown) {
            raw.add(ratio.pow(i.toDouble()))
        }

        var dropped = 0
        val aboveFloor = ArrayList<Double>(raw.size)
        for (rung in raw) {
            if (rung < minScale) {
                dropped += 1
            } else {
                aboveFloor.add(rung)
            }
        }

        val mergedRungs = ArrayList<Double>(aboveFloor.size)
        var merged = false
        for (rung in aboveFloor) {
            val last = mergedRungs.lastOrNull()
            if (last == null || last - rung >= PLATEAU_EPS) {
                mergedRungs.add(rung)
            } else {
                merged = true
            }
        }

        return LadderResult(
            rungs = mergedRungs,
            merged = merged,
            droppedCount = dropped,
            empty = mergedRungs.isEmpty(),
        )
    }
}
