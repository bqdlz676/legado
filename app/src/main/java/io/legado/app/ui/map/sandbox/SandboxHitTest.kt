package io.legado.app.ui.map.sandbox

import kotlin.math.hypot

/**
 * 点击命中判定（纯 JVM）。
 *
 * 为什么单独一层：`SandboxLayout` 只回答「每个点画在哪、标签放哪」，不回答
 * 「手指点在 (x,y) 到底选中谁」。把命中塞进布局会让布局带状态，也让
 * 「两个点挨得很近时选哪个」这件事无处安放。
 *
 * 体块的几何事实是：`PlacedNode` 只有中心 `(cx, cy)`，没有外接矩形——
 * 体块是自绘的，形状随 type 变化（塔/桥/殿各不相同）。所以命中按半径判，
 * 不做矩形包含；半径取 [HIT_RADIUS]，与短点手势的触点大小对应。
 *
 * 标签的几何事实是：`labelX/labelY` 存的是标签矩形的**底边中心**
 * （见 `SandboxLayout.labelRect`：left=cx-32, top=cy-18, right=cx+32, bottom=cy），
 * 所以包含判定要按这个锚点反推。
 */
object SandboxHitTest {

    /** 体块命中半径（像素）。取 18 是为了手指按上去有容错，又不至于把邻点吃掉。 */
    const val HIT_RADIUS: Float = 18f

    /**
     * 体块命中：返回命中的节点 id，未命中 null。
     *
     * 优先级：距离最近者胜；距离相同按 id 字典序（两次点击不能因为列表顺序不同选中不同人）。
     * `hidden` 的节点照样可命中——标签没地方放不代表点不能点。
     */
    fun hit(nodes: List<PlacedNode>, x: Float, y: Float, radius: Float = HIT_RADIUS): String? {
        if (nodes.isEmpty()) return null
        if (!x.isFinite() || !y.isFinite() || !radius.isFinite() || radius <= 0f) return null
        var bestId: String? = null
        var bestDist = Float.MAX_VALUE
        for (n in nodes) {
            val d = hypot(x - n.cx, y - n.cy)
            if (d > radius) continue
            if (d < bestDist || (d == bestDist && bestId != null && n.id < bestId)) {
                bestDist = d
                bestId = n.id
            }
        }
        return bestId
    }

    /**
     * 标签命中：返回命中的节点 id，未命中 null。
     *
     * 与体块分成两个入口，是因为标签是 64×18 的小矩形、体块是圆形区域，
     * 两者重叠时语义不同：点标签通常是要读详情，点体块通常是要选中。
     */
    fun hitLabel(nodes: List<PlacedNode>, x: Float, y: Float): String? {
        if (nodes.isEmpty()) return null
        if (!x.isFinite() || !y.isFinite()) return null
        var bestId: String? = null
        for (n in nodes) {
            if (n.hidden) continue
            val left = n.labelX - SandboxLayout.LABEL_W / 2f
            val right = n.labelX + SandboxLayout.LABEL_W / 2f
            val top = n.labelY - SandboxLayout.LABEL_H
            val bottom = n.labelY
            if (x < left || x > right || y < top || y > bottom) continue
            if (bestId == null || n.id < bestId) bestId = n.id
        }
        return bestId
    }

    /** 点到某节点的屏幕距离，供上层做「近点聚合」与长按放大镜定位。 */
    fun distanceTo(n: PlacedNode, x: Float, y: Float): Float = hypot(x - n.cx, y - n.cy)
}
