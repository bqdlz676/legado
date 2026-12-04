package io.legado.app.core.text.layout.gesture

/**
 * 触点落在阅读页的区位：左 / 中 / 右三栏，加上下两条边缘热区。
 * 边缘热区优先于三栏判定；纵向热区留给调光拖拽 / 系统手势，三栏留给轻点分区。
 */
enum class GestureZone {
    LEFT,
    MIDDLE,
    RIGHT,
    TOP_EDGE,
    BOTTOM_EDGE,
}

/**
 * 三栏与上下热区的划分口径；比例全部可注入，缺省按常用阅读页兜底。
 *
 * 〔边界归属·冻结〕
 * - 左栏：x < width × sideRatio；分界点（恰等 cut）不归左栏。
 * - 右栏：x ≥ width × (1 − sideRatio)；分界点归入右栏。
 * - 其余落中栏：左分界点与右分界点之间（含两侧边界）都归中栏。
 * - 上热区：y < height × edgeRatio；下热区：y ≥ height × (1 − edgeRatio)；
 *   恰在上分界线上的点不归上热区；恰在下分界线上的点归下热区。
 * 边缘判定先于三栏：落在热区高度内的点直接返边缘，不再归栏。
 *
 * 〔命名·20261204〕本类与同包 enum GestureZone 同名会导致 Kotlin 重声明（C 线分诊点名 2 条真撞名之一），
 * 故类名改为 GestureZoneGrid；enum 保留原名，因为它是对外语义（LEFT/MIDDLE/RIGHT/上下边缘）。
 *
 * @param sideRatio 左右栏各占页宽的比例；取值 (0, 1/2]，超过半幅时中栏收空。
 * @param edgeRatio 上下热区各占页高的比例；取值 [0, 1/2]。
 */
class GestureZoneGrid(
    private val sideRatio: Float = DEFAULT_SIDE_RATIO,
    private val edgeRatio: Float = DEFAULT_EDGE_RATIO,
) {

    /**
     * 判触点区位。宽高 ≤ 0 时退化为中栏、不返边缘，避免负几何把点划进热区。
     */
    fun zoneOf(x: Float, y: Float, width: Float, height: Float): GestureZone {
        val safeHeight = height.coerceAtLeast(0f)
        if (safeHeight > 0f) {
            val topCut = safeHeight * edgeRatio
            val bottomCut = safeHeight * (1f - edgeRatio)
            if (y < topCut) return GestureZone.TOP_EDGE
            if (y >= bottomCut) return GestureZone.BOTTOM_EDGE
        }

        val safeWidth = width.coerceAtLeast(0f)
        if (safeWidth <= 0f) return GestureZone.MIDDLE
        val leftCut = safeWidth * sideRatio
        val rightCut = safeWidth * (1f - sideRatio)
        return when {
            x < leftCut -> GestureZone.LEFT
            x >= rightCut -> GestureZone.RIGHT
            else -> GestureZone.MIDDLE
        }
    }

    companion object {

        /** 左右栏缺省各占页宽三分之一；中栏守三分之一，轻点菜单落在版心。 */
        const val DEFAULT_SIDE_RATIO: Float = 1f / 3f

        /** 上下热区缺省各占页高 0.12；过宽会吃掉首行 / 页码，过窄调光难触发。 */
        const val DEFAULT_EDGE_RATIO: Float = 0.12f
    }
}
