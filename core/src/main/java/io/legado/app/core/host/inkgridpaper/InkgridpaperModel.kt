package io.legado.app.core.host.inkgridpaper

/**
 * 稿纸格纯数据模型（为什么这样做：把行列尺寸、线宽与显隐状态收口成不可变快照；
 * 适用条件：纯 JVM 调度层，供写作 / 笔记页方格底纹复用，三包互不 import）。
 */

/**
 * 稿纸格规格快照（不可变，外部只读）。
 *
 * @property rows 行数，钳到 [1, 60]（判据①）。
 * @property cols 列数，钳到 [1, 60]（判据①）。
 * @property linePx 格线线宽，钳到 [0.5, 2.0]（判据②）；未设尺寸时为 0。
 */
data class GridSpec(
    val rows: Int,
    val cols: Int,
    val linePx: Float,
)

/**
 * 稿纸格状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设尺寸时行列与线宽均为 0。
 * @property visible 格线是否应绘制；过密被自动压制或未设尺寸时为 false（判据③）。
 */
data class GridState(
    val spec: GridSpec,
    val visible: Boolean,
)

/** 事件封闭集合：写作页侧发动作，钳制与压制规则收口在 [InkgridpaperHost]。 */
sealed interface InkgridpaperEvent {

    /** 按行列铺格；行列越界钳制，过密自动隐藏格线（判据①③）。 */
    data class Resize(val rows: Int, val cols: Int) : InkgridpaperEvent

    /** 设置格线线宽；越界钳到 [0.5, 2.0]（判据②）。 */
    data class SetLineWidth(val width: Float) : InkgridpaperEvent

    /** 显式显隐；无尺寸时置 true 被拒（判据⑤）。 */
    data class SetVisible(val flag: Boolean) : InkgridpaperEvent

    /** 复位到未铺格态；累计统计不清零。 */
    data object Reset : InkgridpaperEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 过密压制 / 无尺寸拒入。 */
enum class GridMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** rows / cols / linePx 越界被钳回。 */
    CLAMPED,

    /** 行列积超 1200，格线被自动压制隐藏。 */
    SUPPRESSED,

    /** 无尺寸时显式置 true 被拒。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 clamped / suppressed）/ Empty（未设尺寸）/ Failed。 */
enum class GridStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
