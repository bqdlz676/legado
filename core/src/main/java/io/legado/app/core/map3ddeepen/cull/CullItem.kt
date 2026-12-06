package io.legado.app.core.map3ddeepen.cull

/**
 * 待裁剪条目：投影后的屏幕坐标 + 可选外接矩形（纯 JVM 不可变）。
 *
 * 为什么外接矩形可空：点标注（地名圆点、节点）没有尺寸，按点判定；面标注（注记块、
 * 图例行）带宽高，按四角判定跨边界。两种口径在同一条目上由引擎分派，不拆两套类型。
 *
 * @param id 条目唯一标识；留痕与回查靠它，禁止空白。
 * @param x 投影后屏幕横坐标；非有限由引擎判 INVALID_PROJECTION，不在构造期拒绝。
 * @param y 投影后屏幕纵坐标。
 * @param boxWidth 外接矩形宽；null 表示按点判定。与 [boxHeight] 必须同时给或同时空。
 * @param boxHeight 外接矩形高；同上。
 */
data class CullItem(
    val id: String,
    val x: Double,
    val y: Double,
    val boxWidth: Double?,
    val boxHeight: Double?,
) {
    init {
        require(id.isNotBlank()) { "条目 id 禁止空白" }
        val bothNull = boxWidth == null && boxHeight == null
        val bothPresent = boxWidth != null && boxHeight != null
        require(bothNull || bothPresent) { "宽高必须同时给或同时空: $id" }
        if (boxWidth != null) {
            require(boxWidth > 0.0 && (boxHeight ?: 0.0) > 0.0) { "外接矩形宽高必须为正: $id" }
        }
    }

    /** 是否带外接矩形；false 时按单点判定。 */
    fun hasBox(): Boolean = boxWidth != null
}

/**
 * 裁剪裁决原因封闭枚举：四值穷尽，`when` 分派无漏支。
 *
 * 为什么跨边界单列：INSIDE 是整框在视口内，STRADDLES_EDGE 是部分越界但仍可见，
 * OUTSIDE_VIEWPORT 是整框在外，INVALID_PROJECTION 是投影本身失效；可见性与回查
 * 处置各不相同，混记会让接线层把失效投影当成普通剔除。
 */
enum class CullReason {

    /** 整框 / 单点在视口内（含贴边），可见。 */
    INSIDE,

    /** 外接矩形跨视口边界：部分在内部分在外，按规格计入可见。 */
    STRADDLES_EDGE,

    /** 整框 / 单点在视口外，剔除。 */
    OUTSIDE_VIEWPORT,

    /** 投影坐标非有限（NaN / 无穷），结果不可信，剔除并留痕。 */
    INVALID_PROJECTION,
}
