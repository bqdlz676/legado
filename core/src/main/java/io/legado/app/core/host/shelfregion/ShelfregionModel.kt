package io.legado.app.core.host.shelfregion

/**
 * 书架区域命中模型：点击坐标 + 网格参数 → 命中书本下标；越界返回 Miss。
 * 纯 JVM 纯数据，不接 Compose / 平台类型，不读系统时钟。
 */

/**
 * 网格几何：columns / rows 为行列数，cellWidth / cellHeight 为单卡尺寸，gap 为卡间距，
 * padding 为两侧内边距，count 为当前书数。坐标与尺寸均为整数像素。
 */
data class RegionGrid(
    val columns: Int,
    val rows: Int,
    val cellWidth: Int,
    val cellHeight: Int,
    val gap: Int,
    val padding: Int,
    val count: Int,
)

/**
 * 命中结果封闭集合：[Hit] 落到具体书位；[Miss] 给出未命中原因文案键。
 */
sealed interface RegionHit {
    /** 命中：index 为书序下标，row / col 为行列下标。 */
    data class Hit(val index: Int, val row: Int, val col: Int) : RegionHit

    /** 未命中：reason 为原因文案键。 */
    data class Miss(val reason: String) : RegionHit
}

/**
 * 区域命中快照：grid 为当前网格，hit 为最近一次点击结果。
 */
data class ShelfregionState(
    val grid: RegionGrid,
    val hit: RegionHit,
)

/**
 * 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
 */
sealed interface ShelfregionEvent {
    /** 网格就绪：传入整份几何参数。 */
    data class GridReady(
        val columns: Int,
        val rows: Int,
        val cellWidth: Int,
        val cellHeight: Int,
        val gap: Int,
        val padding: Int,
        val count: Int,
    ) : ShelfregionEvent

    /** 点击坐标。 */
    data class Tap(val x: Int, val y: Int) : ShelfregionEvent

    /** 复位：回到无网格快照；累计统计不清零。 */
    data object Reset : ShelfregionEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规；[HIT] 命中书位；[MISS] 未命中；[OUT_OF_BOUNDS] 越界；[INVALID] 网格非法。
 */
enum class RegionMark {
    PLAIN,
    HIT,
    MISS,
    OUT_OF_BOUNDS,
    INVALID,
}

/**
 * 宿主四态：[Ready] 最近点击命中；[Degraded] 最近点击未命中；[Empty] 无网格；
 * [Failed] 网格几何非法。
 */
enum class RegionStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
