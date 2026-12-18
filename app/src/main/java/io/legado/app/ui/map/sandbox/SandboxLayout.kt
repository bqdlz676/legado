package io.legado.app.ui.map.sandbox

import kotlin.math.abs
import kotlin.math.hypot

/**
 * 一个待布点的节点（纯 JVM）。坐标是局部平面，不是经纬度。
 * role 只有三档，与 `LiteraturePerson.role` 同口径；priority 用于同档内再分先后（越大越先）。
 */
data class LayoutNode(
    val id: String,
    val x: Double,
    val y: Double,
    val role: String = "other",
    val priority: Int = 0,
)

/** 屏幕矩形（像素）。 */
data class ScreenRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun intersects(o: ScreenRect): Boolean =
        left < o.right && o.left < right && top < o.bottom && o.top < bottom
}

/**
 * 布好点的节点。`labelX/labelY` 是标签锚点（已经避开其他标签），
 * `hidden` 表示点可画但标签放不下——这时只画点不画字，比把字叠在一起可读。
 */
data class PlacedNode(
    val id: String,
    val cx: Float,
    val cy: Float,
    val labelX: Float,
    val labelY: Float,
    val labelAbove: Boolean,
    val hidden: Boolean,
)

/**
 * 布点结果。`hiddenIds` 是被密度上限截掉的节点，留给上层做「+N」气泡或降级提示。
 */
data class LayoutResult(
    val placed: List<PlacedNode>,
    val hiddenIds: List<String>,
)

/**
 * 沙盘布点与标签避让（纯 JVM，无 Android 依赖）。
 *
 * 为什么单独成类：布点要能被单测逐条打靶（极密集、单点、出界、空输入），
 * 塞进 Compose 绘制里就只剩「看着还行」这一种判据。
 *
 * 三条写死的规则：
 * 1. 同屏上限优先按 role 保主角，同档按离画布中心近的优先，最后按 id 字典序（保证确定性——两次渲染不能出现两种布点）。
 * 2. 标签默认在点上方，与已放标签相交就每次上移一格，最多 4 次；上方全满改放下方，再满则只画点不画字。
 * 3. 出界或非法坐标不丢弃，clamp 到画布内边距——丢点会让用户以为数据没了。
 */
object SandboxLayout {

    /** 画布内边距（像素）：贴边的点其标签会被裁，留出标签高度。 */
    const val CANVAS_PAD: Float = 16f

    /** 标签估算尺寸：宽 64、高 18（中文 4 字）。用估算而非实测，是为了让布点保持纯函数。 */
    const val LABEL_W: Float = 64f
    const val LABEL_H: Float = 18f

    /** 标签相对点的垂直偏移（像素）。 */
    const val LABEL_GAP: Float = 10f

    /** 上方最多尝试次数；超过改放下方。 */
    const val MAX_UP_TRIES: Int = 4

    /** role 判定权重：数字小的先放。 */
    private fun roleRank(role: String): Int = when (role) {
        "protagonist" -> 0
        "supporting" -> 1
        else -> 2
    }

    /**
     * 布点主入口。
     *
     * @param canvasW 画布宽（像素），≤0 时返回空结果
     * @param canvasH 画布高（像素），≤0 时返回空结果
     * @param worldMinX / worldMaxX / worldMinY / worldMaxY 世界边界，退化时返回空结果
     * @param maxOnScreen 同屏上限，≤0 视为不限
     */
    fun layout(
        canvasW: Float,
        canvasH: Float,
        worldMinX: Double,
        worldMaxX: Double,
        worldMinY: Double,
        worldMaxY: Double,
        nodes: List<LayoutNode>,
        maxOnScreen: Int = 0,
    ): LayoutResult {
        if (canvasW <= 0f || canvasH <= 0f) return LayoutResult(emptyList(), nodes.map { it.id })
        if (worldMaxX <= worldMinX || worldMaxY <= worldMinY) {
            return LayoutResult(emptyList(), nodes.map { it.id })
        }

        val cxWorld = (worldMinX + worldMaxX) / 2.0
        val cyWorld = (worldMinY + worldMaxY) / 2.0

        // 排序必须完全确定：role → priority 降序 → 离中心距离 → id
        val ordered = nodes
            .filter { !it.x.isNaN() && !it.y.isNaN() }
            .sortedWith(
                compareBy<LayoutNode> { roleRank(it.role) }
                    .thenByDescending { it.priority }
                    .thenBy { hypot(it.x - cxWorld, it.y - cyWorld) }
                    .thenBy { it.id },
            )

        val keep = if (maxOnScreen > 0 && ordered.size > maxOnScreen) {
            ordered.subList(0, maxOnScreen)
        } else {
            ordered
        }
        val dropped = if (ordered.size > keep.size) ordered.subList(keep.size, ordered.size) else emptyList()

        val placed = ArrayList<PlacedNode>(keep.size)
        val takenLabels = ArrayList<ScreenRect>(keep.size)

        for (n in keep) {
            val rawX = ((n.x - worldMinX) / (worldMaxX - worldMinX) * canvasW).toFloat()
            val rawY = ((n.y - worldMinY) / (worldMaxY - worldMinY) * canvasH).toFloat()
            // 出界不丢点：clamp 到内边距内，保证点仍然可见
            val px = clamp(rawX, CANVAS_PAD, canvasW - CANVAS_PAD)
            val py = clamp(rawY, CANVAS_PAD, canvasH - CANVAS_PAD)

            val slot = findLabelSlot(px, py, canvasW, canvasH, takenLabels)
            if (slot == null) {
                placed.add(PlacedNode(n.id, px, py, px, py, true, hidden = true))
            } else {
                takenLabels.add(slot.second)
                placed.add(
                    PlacedNode(
                        id = n.id,
                        cx = px,
                        cy = py,
                        labelX = slot.first.first,
                        labelY = slot.first.second,
                        labelAbove = slot.third,
                        hidden = false,
                    ),
                )
            }
        }

        return LayoutResult(placed, dropped.map { it.id })
    }

    /** 标签候选位：先向上 0..MAX_UP_TRIES 格，再向下 1..MAX_UP_TRIES 格。 */
    private fun findLabelSlot(
        px: Float,
        py: Float,
        canvasW: Float,
        canvasH: Float,
        taken: List<ScreenRect>,
    ): Triple<Pair<Float, Float>, ScreenRect, Boolean>? {
        for (i in 0..MAX_UP_TRIES) {
            val ly = py - LABEL_GAP - i * LABEL_H
            val rect = labelRect(px, ly)
            if (inside(rect, canvasW, canvasH) && taken.none { it.intersects(rect) }) {
                return Triple(px to ly, rect, true)
            }
        }
        for (i in 1..MAX_UP_TRIES) {
            val ly = py + LABEL_GAP + i * LABEL_H
            val rect = labelRect(px, ly)
            if (inside(rect, canvasW, canvasH) && taken.none { it.intersects(rect) }) {
                return Triple(px to ly, rect, false)
            }
        }
        return null
    }

    private fun labelRect(cx: Float, cy: Float): ScreenRect =
        ScreenRect(cx - LABEL_W / 2f, cy - LABEL_H, cx + LABEL_W / 2f, cy)

    private fun inside(r: ScreenRect, w: Float, h: Float): Boolean =
        r.left >= 0f && r.top >= 0f && r.right <= w && r.bottom <= h

    private fun clamp(v: Float, lo: Float, hi: Float): Float = when {
        v < lo -> lo
        v > hi -> hi
        else -> v
    }

    /** 两点屏幕距离，供上层做「近点聚合」。 */
    fun distance(a: PlacedNode, b: PlacedNode): Float = abs(hypot(a.cx - b.cx, a.cy - b.cy))
}
