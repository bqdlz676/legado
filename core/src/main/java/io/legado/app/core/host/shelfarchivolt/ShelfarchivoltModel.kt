package io.legado.app.core.host.shelfarchivolt

/**
 * 拱缘线（archivolt）纯数据模型（为什么这样做：把线脚道数与拱心角折算成拱缘层次感与是否
 * 塌陷的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 拱缘线规格（不可变，外部只读）。
 *
 * @property bandCount 线脚道数，钳到 [1, 8]（判据①）。
 * @property springAngleDeg 拱心角（度），钳到 [0, 180]（判据②）。
 */
data class ArchivoltSpec(
    val bandCount: Int,
    val springAngleDeg: Int,
)

/**
 * 拱缘线状态快照（不可变，外部只读）。
 *
 * @property spec 当前拱缘线规格；未设道数时道数恒 1、拱心角恒 0（判据⑥ Empty 口径）。
 * @property layering 拱缘层次归一值，钳到 [0, 1]（判据③）。
 * @property sunken 拱心角严格小于 20 度时判塌陷（判据④）。
 */
data class ArchivoltState(
    val spec: ArchivoltSpec,
    val layering: Float,
    val sunken: Boolean,
)

/** 事件封闭集合：拱缘线发动作，层次规则收口在 [ShelfarchivoltHost]。 */
sealed interface ShelfarchivoltEvent {

    /** 设线脚道数；越界钳到 [1, 8]，连续同道同角幂等（判据①⑤）。 */
    data class SetBands(val n: Int) : ShelfarchivoltEvent

    /** 设拱心角；越界钳到 [0, 180]，连续同角同道幂等（判据②⑤）。 */
    data class SetAngle(val n: Int) : ShelfarchivoltEvent

    /** 复位到未设道数态；累计统计不清零。 */
    data object Reset : ShelfarchivoltEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 塌陷 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfarchivoltMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 道数或拱心角越界被钳回。 */
    CLAMPED,

    /** 拱心角落塌陷闸门以下，拱缘判塌陷。 */
    SUNKEN,

    /** 连续同道同角，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sunken）/ Empty（未设道数）/ Failed。 */
enum class ShelfarchivoltStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
