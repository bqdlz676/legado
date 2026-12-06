package io.legado.app.ui2.reader.gesture

/**
 * 阅读屏横向点按分区：左区上一页、右区下一页、中央开菜单；[None] 为非法几何兜底。
 *
 * 分区只判横向三段，纵向不切；纵向滑动另由 [SwipeAxis] 裁决，二者在 [GestureIntent] 汇合。
 */
enum class TapZone {

    /** 左侧边带：点按上一页。 */
    Left,

    /** 中央带：点按开菜单 / 目录。 */
    Center,

    /** 右侧边带：点按下一页。 */
    Right,

    /** 非法宽度 / 越界兜底，不产生翻页意图。 */
    None;

    companion object {

        /** 默认边带占比：两侧各 30%，中央 40%。 */
        const val DEFAULT_EDGE_RATIO = 0.3f

        /**
         * 按触点 x 与屏宽划分三带。
         *
         * 为何不抛异常：宽度 ≤0 是布局尚未测量完的正常时序，此时归 [None] 由上层忽略，
         * 而不是崩在手势回调里；x 越界先夹回 [0, width) 再判定，负值 / 超宽点按不越带。
         *
         * @param x 触点横向坐标（px）。
         * @param width 屏宽（px）；≤0 一律返回 [None]。
         * @param edgeRatio 单边边带占比，夹在 0f..0.5f；0.5 时中央带消失。
         */
        fun zoneOf(x: Float, width: Float, edgeRatio: Float = DEFAULT_EDGE_RATIO): TapZone {
            if (width <= 0f) return None
            val safeRatio = edgeRatio.coerceIn(0f, 0.5f)
            val px = x.coerceIn(0f, width)
            val leftEdge = width * safeRatio
            val rightEdge = width * (1f - safeRatio)
            return when {
                px < leftEdge -> Left
                px >= rightEdge -> Right
                else -> Center
            }
        }
    }
}
