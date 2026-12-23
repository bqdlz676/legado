package io.legado.app.core.host.inkfuse

/**
 * 同层叠墨合并状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 按层序升序处理，同层内按输入先后；先笔保留，后笔若与任一已保留同层笔的
 *   包围盒相交即被吸收丢弃；
 * - 包围盒相交为闭区间：边与边贴住也算相交；
 * - 跨层重叠不合并，各自保留；
 * - 空点列笔画剔除并计 rejected；四态：Ready / Degraded（有丢弃或拒笔）/ Empty / Failed。
 */
class InkfuseHost {

    /** 当前合并结果快照（不可变，外部只读）。 */
    var state: FuseState = FuseState(emptyList(), emptyList(), emptyList())
        private set

    /** 宿主显式状态。 */
    var stage: FuseStage = FuseStage.Empty
        private set

    /** Empty / Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FuseMark = FuseMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkfuseStats = InkfuseStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: FuseEvent): FuseState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is FuseEvent.FuseReady -> onFuseReady(event.strokes)
            is FuseEvent.DataMissing -> onDataMissing(event.reason)
            FuseEvent.Reset -> onReset()
        }
        return state
    }

    private fun onFuseReady(strokes: List<FuseStroke>) {
        val seen = mutableSetOf<String>()
        val valid = ArrayList<FuseStroke>()
        var rejected = 0
        for (stroke in strokes) {
            if (!seen.add(stroke.id)) continue
            if (stroke.points.isEmpty()) {
                rejected += 1
                continue
            }
            valid.add(stroke)
        }
        stats = stats.copy(rejectedCount = stats.rejectedCount + rejected)

        val ordered = valid.sortedBy { it.layer }
        val keptBoxes = ArrayList<Pair<FuseStroke, Box>>()
        val kept = ArrayList<String>()
        val dropped = ArrayList<String>()
        for (stroke in ordered) {
            val box = boxOf(stroke.points)
            val hit = keptBoxes.any { it.first.layer == stroke.layer && intersects(it.second, box) }
            if (hit) {
                dropped.add(stroke.id)
            } else {
                keptBoxes.add(stroke to box)
                kept.add(stroke.id)
            }
        }
        val layers = valid.map { it.layer }.distinct().sorted()
        stats = stats.copy(
            droppedCount = stats.droppedCount + dropped.size,
            keptCount = kept.size,
            layerCount = layers.size,
        )
        state = FuseState(kept, dropped, layers)
        reason = ""
        lastMark = FuseMark.PLAIN
        stage = when {
            valid.isEmpty() -> FuseStage.Empty
            dropped.isNotEmpty() || rejected > 0 -> FuseStage.Degraded
            else -> FuseStage.Ready
        }
    }

    private fun onDataMissing(reason: String) {
        stage = FuseStage.Failed
        this.reason = reason
        lastMark = FuseMark.INVALID
        state = FuseState(emptyList(), emptyList(), emptyList())
    }

    private fun onReset() {
        stage = FuseStage.Empty
        reason = ""
        lastMark = FuseMark.PLAIN
        state = FuseState(emptyList(), emptyList(), emptyList())
    }

    private fun boxOf(pts: List<InkPoint>): Box {
        var minX = pts.first().x
        var minY = pts.first().y
        var maxX = pts.first().x
        var maxY = pts.first().y
        for (pt in pts) {
            if (pt.x < minX) minX = pt.x
            if (pt.y < minY) minY = pt.y
            if (pt.x > maxX) maxX = pt.x
            if (pt.y > maxY) maxY = pt.y
        }
        return Box(minX, minY, maxX, maxY)
    }

    /** 闭区间相交：x 与 y 两个投影都有重叠即相交。 */
    private fun intersects(a: Box, b: Box): Boolean =
        a.maxX >= b.minX && a.minX <= b.maxX && a.maxY >= b.minY && a.minY <= b.maxY

    private data class Box(
        val minX: Int,
        val minY: Int,
        val maxX: Int,
        val maxY: Int,
    )

    companion object {
        /** 空笔画原因码。 */
        const val REASON_EMPTY: String = "EMPTY_STROKE"
    }
}
