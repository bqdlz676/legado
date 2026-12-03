package io.legado.app.core.text.layout.atlas

/**
 * 标注分层：标注仅在 [minZoom]..[maxZoom] 区间内出现；
 * [priority] 越高越先保留，同级按世界 y 排序，次序稳定。
 */
data class LabelTier(
    val minZoom: Double,
    val maxZoom: Double,
    val priority: Int,
) {
    /** 该 zoom 是否落在显隐区间（含两端）。 */
    fun visibleAt(zoom: Double): Boolean = zoom in minZoom..maxZoom
}

/** 一条地名标注；[x] / [y] 为世界坐标，同级并列时先看 y。 */
data class MapLabel(
    val id: String,
    val x: Double,
    val y: Double,
    val tier: LabelTier,
)

/** 标注取舍结果：[kept] 保留上线，[dropped] 因超同屏上限被裁下。 */
data class LabelPick(
    val kept: List<MapLabel>,
    val dropped: List<MapLabel>,
)

/**
 * 标注取舍器：先按 zoom 区间显隐，再按 priority 降序、同级 y 升序排，
 * 取前 [maxCount]；超出部分进 [LabelPick.dropped]。
 */
object LabelTierPlanner {

    /**
     * @param labels 候选标注；入参序即并列时的稳定次序，内部不改写入参。
     * @param zoom 当前缩放倍率。
     * @param maxCount 同屏标注上限；≤0 时一条不上线。
     */
    fun pickLabels(labels: List<MapLabel>, zoom: Double, maxCount: Int): LabelPick {
        val ordered = labels
            .filter { it.tier.visibleAt(zoom) }
            .sortedWith(
                compareByDescending<MapLabel> { it.tier.priority }
                    .thenBy { it.y },
            )
        val limit = maxCount.coerceAtLeast(0)
        return LabelPick(kept = ordered.take(limit), dropped = ordered.drop(limit))
    }
}
