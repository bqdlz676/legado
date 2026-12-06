package io.legado.app.core.host.shelfastragal

/**
 * 书架半圆线脚纯数据模型（为什么这样做：把线脚半径与凹槽数折算成圆润节奏与是否磨圆的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 半圆线脚规格（不可变，外部只读）。
 *
 * @property mouldRadiusMm 线脚半径（mm），钳到 [1, 20]（判据①）。
 * @property grooveCount 凹槽数，钳到 [0, 6]（判据②）。
 */
data class AstragalSpec(
    val mouldRadiusMm: Float,
    val grooveCount: Int,
)

/**
 * 半圆线脚状态快照（不可变，外部只读）。
 *
 * @property spec 当前线脚规格；未设半径时半径恒 0、凹槽 0（判据⑥ Empty 口径）。
 * @property roundness 圆润节奏归一值，钳到 [0, 1]（判据③）。
 * @property blunted 半径严格小于 3mm 时判断圆（判据④）。
 */
data class AstragalState(
    val spec: AstragalSpec,
    val roundness: Float,
    val blunted: Boolean,
)

/** 事件封闭集合：书架线脚发动作，线脚规则收口在 [ShelfastragalHost]。 */
sealed interface ShelfastragalEvent {

    /** 设线脚半径；越界钳到 [1, 20]，连续同半径同凹槽幂等（判据①⑤）。 */
    data class SetRadius(val r: Float) : ShelfastragalEvent

    /** 设凹槽数；越界钳到 [0, 6]，连续同凹槽同半径幂等（判据②⑤）。 */
    data class SetGrooves(val n: Int) : ShelfastragalEvent

    /** 复位到未设半径态；累计统计不清零。 */
    data object Reset : ShelfastragalEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 磨圆 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfastragalMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 半径或凹槽数越界被钳回。 */
    CLAMPED,

    /** 半径落在磨圆闸门以内，线脚判断圆。 */
    BLUNTED,

    /** 连续同半径同凹槽，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / blunted）/ Empty（未设半径）/ Failed。 */
enum class ShelfastragalStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
