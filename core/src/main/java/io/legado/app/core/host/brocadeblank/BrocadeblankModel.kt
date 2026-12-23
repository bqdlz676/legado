package io.legado.app.core.host.brocadeblank

// 空态收口模型：单元为零、版心非法、线宽为零三种空态归一口径，纯 JVM 纯整数。

/** 空态归因：READY 齐备；CELL_ZERO 单元为零；PAGE_INVALID 版心非法；LINE_ZERO 线宽为零；INVALID 入参非法。 */
enum class BlankReason {
    READY,
    CELL_ZERO,
    PAGE_INVALID,
    LINE_ZERO,
    INVALID,
}

/** 空态结论（全部整数，禁 null 兜底）。 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val cellSide: Int,
    val pageWidth: Int,
    val pageHeight: Int,
    val lineW: Int,
    val cellZero: Boolean,
    val pageInvalid: Boolean,
    val lineZero: Boolean,
)

/** 事件封闭集合：壳层发动作，空态规则收口在 [BrocadeblankHost]。 */
sealed interface BlankEvent {

    /** 按单元、版心、线宽判空态；负值零落 Failed，三项任一缺零落对应空态。 */
    data class Inspect(
        val cellSide: Int,
        val pageWidth: Int,
        val pageHeight: Int,
        val lineW: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空空态结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 齐备；CELL_ZERO 单元为零；PAGE_INVALID 版心非法；LINE_ZERO 线宽为零；INVALID 入参非法。 */
enum class BlankMark {
    READY,
    CELL_ZERO,
    PAGE_INVALID,
    LINE_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 齐备；Degraded 预留；Empty 单元或线宽为空；Failed 版心非法或入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
