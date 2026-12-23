package io.legado.app.core.host.shelpane

/**
 * 书架分栏模型：按屏宽与列数把书序映射到行列下标，纯 JVM 纯数据，不接 Compose / 平台类型。
 *
 * 适用条件：视觉侧只发事件，本包只产出不可变快照；包内类型独立声明，不读系统时钟，
 * 时间若需要一律由调用方以 `nowMs: Long` 入参。
 */

/**
 * 单个书位：index 为书序下标，row / col 为其在分栏网格中的行列下标（均从 0 起）。
 */
data class PaneCell(
    val index: Int,
    val row: Int,
    val col: Int,
)

/**
 * 分栏布局快照：columns 为栏数，rows 为行数，capacity 为整栏容量（rows × columns），
 * cells 按书序升序排列。width / gap / padding 为输入几何参数（整数像素）。
 */
data class PaneLayoutState(
    val width: Int,
    val gap: Int,
    val padding: Int,
    val columns: Int,
    val rows: Int,
    val capacity: Int,
    val cells: List<PaneCell>,
)

/**
 * 事件封闭集合：Host 只认这一集合，外部不得就地改状态。
 */
sealed interface ShelfpaneEvent {
    /** 数据就绪：传入屏宽、书数、栏间距、两侧内边距与期望列数（越界由 Host 钳制）。 */
    data class DataReady(
        val width: Int,
        val count: Int,
        val gap: Int,
        val padding: Int,
        val hintColumns: Int,
    ) : ShelfpaneEvent

    /** 单独调整列数；越界钳到 [COLUMNS_MIN, COLUMNS_MAX]。 */
    data class SetColumns(val columns: Int) : ShelfpaneEvent

    /** 复位：回到空布局快照；累计统计不清零。 */
    data object Reset : ShelfpaneEvent
}

/**
 * 最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[CLAMPED] 列数越界被钳；[EMPTY_INPUT] 书数为 0 空布局；
 * [INVALID] 几何参数非法（负宽 / 负间距 / 负内边距 / 负书数）。
 */
enum class PaneMark {
    PLAIN,
    CLAMPED,
    EMPTY_INPUT,
    INVALID,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 列数被钳；[Empty] 无书位；
 * [Failed] 几何参数非法，无可用布局。
 */
enum class PaneStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
