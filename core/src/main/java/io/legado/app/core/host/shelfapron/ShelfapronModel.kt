package io.legado.app.core.host.shelfapron

/**
 * 书架裙板纯数据模型（为什么这样做：把裙板高度与离地隙折算成防尘度与是否碍脚的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 裙板规格（不可变，外部只读）。
 *
 * @property apronHeightMm 裙板高（mm），钳到 [0, 200]（判据①）。
 * @property floorClearanceMm 离地隙（mm），钳到 [0, 100]（判据②）。
 */
data class ShelfapronSpec(
    val apronHeightMm: Float,
    val floorClearanceMm: Float,
)

/**
 * 裙板状态快照（不可变，外部只读）。
 *
 * @property spec 当前裙板规格；未设裙板高时裙板高恒 0、离地隙恒 0（判据⑥ Empty 口径）。
 * @property dustGuard 防尘度，按判据③折算并钳到 [0, 1]。
 * @property toeStub 离地隙 < 20mm 判为碍脚（判据④）。
 */
data class ShelfapronState(
    val spec: ShelfapronSpec,
    val dustGuard: Float,
    val toeStub: Boolean,
)

/** 事件封闭集合：书架裙板发动作，裙板高 / 离地隙规则收口在 [ShelfapronHost]。 */
sealed interface ShelfapronEvent {

    /** 设裙板高；越界钳到 [0, 200]，连续同高同隙幂等（判据①⑤）。 */
    data class SetHeight(val h: Float) : ShelfapronEvent

    /** 设离地隙；越界钳到 [0, 100]，连续同隙同高幂等（判据②⑤）。 */
    data class SetClearance(val c: Float) : ShelfapronEvent

    /** 复位到未设裙板高态；累计统计不清零。 */
    data object Reset : ShelfapronEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 碍脚 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfapronMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 裙板高或离地隙越界被钳回区间。 */
    CLAMPED,

    /** 离地隙 < 20mm，判为碍脚。 */
    TOE_STUB,

    /** 连续同高同隙，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / toeStub）/ Empty（未设裙板高）/ Failed。 */
enum class ShelfapronStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
