package io.legado.app.ui.map.lod

/**
 * 待排标签（MAP-LOD-01 纯 JVM 输入模型）。
 *
 * @param id 稳定唯一标识；同优先级时按 id 字典序稳定排序
 * @param priority 优先级，数值越大越优先保留
 * @param width 估算标签宽（视口坐标单位），负值或 NaN 按 0 兜底
 * @param height 估算标签高（视口坐标单位），负值或 NaN 按 0 兜底
 * @param anchorX 锚点左上 x
 * @param anchorY 锚点左上 y
 * @param category 所属要素类别，先过显隐表再参与重叠裁剪
 * @param layer 所属场景层
 */
data class LodLabel(
    val id: String,
    val priority: Int,
    val width: Double,
    val height: Double,
    val anchorX: Double,
    val anchorY: Double,
    val category: MapElement,
    val layer: MapSceneLayer,
)

/** 视口矩形（MAP-LOD-01）；零尺寸或负尺寸按安全兜底处理，不抛异常。 */
data class LodViewport(
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
)

/**
 * 排标签结果（MAP-LOD-01）。
 *
 * @param selected 最终入选标签，两两不相交，顺序即优先级从高到低
 * @param filteredOut 被显隐表过滤掉的数量
 * @param outsideViewport 落在视口外的数量
 * @param droppedByOverlap 因与已选标签矩形相交被丢弃的数量
 * @param droppedByCapacity 因密度上限被丢弃的数量
 * @param atlasLimit 标签 atlas 张数上限，供渲染侧挂载
 */
data class LodPlan(
    val selected: List<LodLabel>,
    val filteredOut: Int,
    val outsideViewport: Int,
    val droppedByOverlap: Int,
    val droppedByCapacity: Int,
    val atlasLimit: Int,
)

/**
 * 标签 LOD 规划器（MAP-LOD-01，确定性纯 JVM）。
 *
 * 流程：先按 [LayerVisibilityTable] 过滤要素显隐，再按优先级降序、id 升序稳定排序，
 * 贪心保留与已选标签矩形（含 padding）不相交的条目；达到密度上限即停止入选。
 * 两次相同输入必得相同输出，过程不引入时间源或随机源。
 *
 * 矩形相交按半开区间判定：边与边接触不算重叠，避免边界贴边的合法标签被误杀。
 * 纯 JVM：不引用 Android / Compose 类型，JVM 单测可直接断言。
 *
 * @param padding 标签矩形四周留白，相交判定一并计入
 * @param maxLabels 密度上限，一张 atlas 内能稳妥排下的标签数，超出即停
 * @param atlasLimit atlas 张数上限，默认 1，对齐 MAP-EXIST-01 红线
 */
class LabelLodPlanner(
    private val padding: Double = DEFAULT_PADDING,
    private val maxLabels: Int = DEFAULT_MAX_LABELS,
    private val atlasLimit: Int = LayerVisibilityTable.NORMAL_ATLAS_LIMIT,
) {

    /** 标签矩形（半开区间）。 */
    private data class LodRect(
        val x1: Double,
        val y1: Double,
        val x2: Double,
        val y2: Double,
    ) {
        /** 半开相交：边界接触不算重叠。 */
        fun intersects(other: LodRect): Boolean =
            x1 < other.x2 && other.x1 < x2 && y1 < other.y2 && other.y1 < y2
    }

    /**
     * 正常态排标签。
     * 显隐过滤先于重叠裁剪：不可见要素不进入后续排序与贪心，计数记在 [LodPlan.filteredOut]。
     */
    fun plan(labels: List<LodLabel>, viewport: LodViewport): LodPlan {
        val visible = labels.filter { LayerVisibilityTable.visible(it.layer, it.category) }
        val filteredOut = labels.size - visible.size

        val ordered = visible.sortedWith(
            compareByDescending<LodLabel> { it.priority }.thenBy { it.id }
        )

        val vp = viewportRect(viewport)
        val vpDegenerate = vp.x2 <= vp.x1 || vp.y2 <= vp.y1

        val kept = ArrayList<LodLabel>()
        val keptRects = ArrayList<LodRect>()
        var outside = 0
        var overlap = 0
        var capacity = 0

        for (label in ordered) {
            if (kept.size >= maxLabels) {
                capacity++
                continue
            }
            val rect = rectOf(label)
            if (vpDegenerate || !vp.intersects(rect)) {
                outside++
                continue
            }
            if (keptRects.any { it.intersects(rect) }) {
                overlap++
                continue
            }
            kept.add(label)
            keptRects.add(rect)
        }

        return LodPlan(
            selected = kept,
            filteredOut = filteredOut,
            outsideViewport = outside,
            droppedByOverlap = overlap,
            droppedByCapacity = capacity,
            atlasLimit = atlasLimit,
        )
    }

    /**
     * kill switch 降级排标签（LOD 计算失败时）。
     * 显隐表不做过滤，全量进入候选；不做重叠裁剪；atlasLimit 钉死为 1。
     * 密度上限仍生效，防止单帧标签数冲破一张 atlas 的承载；视口外条目依旧不入选。
     */
    fun planFallback(labels: List<LodLabel>, viewport: LodViewport): LodPlan {
        val ordered = labels.sortedWith(
            compareByDescending<LodLabel> { it.priority }.thenBy { it.id }
        )

        val vp = viewportRect(viewport)
        val vpDegenerate = vp.x2 <= vp.x1 || vp.y2 <= vp.y1

        val kept = ArrayList<LodLabel>()
        var outside = 0
        var capacity = 0

        for (label in ordered) {
            if (kept.size >= maxLabels) {
                capacity++
                continue
            }
            if (vpDegenerate || !vp.intersects(rectOf(label))) {
                outside++
                continue
            }
            kept.add(label)
        }

        return LodPlan(
            selected = kept,
            filteredOut = 0,
            outsideViewport = outside,
            droppedByOverlap = 0,
            droppedByCapacity = capacity,
            atlasLimit = LayerVisibilityTable.FALLBACK_ATLAS_LIMIT,
        )
    }

    private fun viewportRect(viewport: LodViewport): LodRect {
        val w = safeDim(viewport.width)
        val h = safeDim(viewport.height)
        return LodRect(viewport.x, viewport.y, viewport.x + w, viewport.y + h)
    }

    private fun rectOf(label: LodLabel): LodRect {
        val w = safeDim(label.width)
        val h = safeDim(label.height)
        return LodRect(
            x1 = label.anchorX - padding,
            y1 = label.anchorY - padding,
            x2 = label.anchorX + w + padding,
            y2 = label.anchorY + h + padding,
        )
    }

    private fun safeDim(value: Double): Double =
        if (value.isNaN()) 0.0 else value.coerceAtLeast(0.0)

    companion object {
        /** 默认标签矩形留白（视口坐标单位）。 */
        const val DEFAULT_PADDING: Double = 2.0

        /** 默认密度上限：一张 atlas 稳妥排下的标签数。 */
        const val DEFAULT_MAX_LABELS: Int = 64
    }
}
