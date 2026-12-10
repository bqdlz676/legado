package io.legado.app.ui.book.read.gesture

/**
 * FU-301 手势分区（乙-1 阅读页，依赖 FU-213）。
 *
 * 纯函数分区判定：[zoneOf] 不持有状态、不触碰 View，可直接单测。
 *
 * 边界口径（与断言一一对应）：
 *  - 分界线归属：触摸点恰落在左分界 `x == leftBand` 时不归左侧（归中央 / 右侧侧）；
 *    恰落在右分界 `x == w - rightBand` 时归右侧。纵向同理：上分界 `y == topBand`
 *    不归顶部（归中央 / 下侧侧）；下分界 `y == h - bottomBand` 归底部。即分界线
 *    一律归右侧 / 下侧。
 *  - 极窄屏：当 `w < 3 × sideBand` 时中央区优先扩占，左右两侧各保底
 *    [ZoneConfig.sideFloorRatio]（默认 15%）宽度，其余宽度全部划入中央区。
 *  - 角点优先级：左右竖带优先于上下横带判定，故左上角先归 LEFT、左下角先归 LEFT。
 */

/** 手势分区。 */
enum class Zone {
    /** 左侧竖带（翻页 / 目录）。 */
    LEFT,

    /** 顶部横带（菜单）。 */
    TOP,

    /** 右侧竖带（翻页）。 */
    RIGHT,

    /** 底部横带（工具栏）。 */
    BOTTOM,

    /** 中央区（正文滚动）。 */
    CENTER
}

/**
 * 手势分区配置。
 *
 * @param sideBand 常规屏左右竖带宽度（px）
 * @param topBand 顶部横带高度（px）
 * @param bottomBand 底部横带高度（px）
 * @param sideFloorRatio 极窄屏左右保底比例，默认 0.15（15%）
 */
data class ZoneConfig(
    val sideBand: Float,
    val topBand: Float,
    val bottomBand: Float,
    val sideFloorRatio: Float = DEFAULT_SIDE_FLOOR_RATIO
) {
    companion object {
        const val DEFAULT_SIDE_FLOOR_RATIO = 0.15f
    }
}

/**
 * 判定触摸点 `(x, y)` 落在哪个手势分区。
 *
 * @param x 触摸点横坐标（px，相对视图左缘）
 * @param y 触摸点纵坐标（px，相对视图上缘）
 * @param w 视图宽度（px）
 * @param h 视图高度（px）
 * @param config 分区配置
 * @return 命中的 [Zone]；尺寸退化或坐标非有限时返回 [Zone.CENTER]，不抛异常
 */
fun zoneOf(x: Float, y: Float, w: Float, h: Float, config: ZoneConfig): Zone {
    if (w <= 0f || h <= 0f) return Zone.CENTER
    if (!x.isFinite() || !y.isFinite() || !w.isFinite() || !h.isFinite()) return Zone.CENTER

    val narrow = w < 3f * config.sideBand
    val leftBand: Float
    val rightBand: Float
    if (narrow) {
        leftBand = w * config.sideFloorRatio.coerceIn(0f, 0.5f)
        rightBand = w * config.sideFloorRatio.coerceIn(0f, 0.5f)
    } else {
        leftBand = config.sideBand
        rightBand = config.sideBand
    }

    if (x < leftBand) return Zone.LEFT
    if (x >= w - rightBand) return Zone.RIGHT
    if (y < config.topBand) return Zone.TOP
    if (y >= h - config.bottomBand) return Zone.BOTTOM
    return Zone.CENTER
}
