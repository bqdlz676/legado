package io.legado.app.core.host.shelfvellum

/**
 * 书架犊皮衬纯数据模型（为什么这样做：把年代、受光面与折算出的泛黄度 / 绒面粗糙收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 犊皮衬规格（不可变，外部只读）。
 *
 * @property year 成书年代；≤0 视为未知年代，按 2000 处理并计 invalid（判据①）。
 * @property lit 是否受光面；背光（false）看不出绒面，粗糙减 0.15 计 dulled（判据③）。
 */
data class VellumSpec(
    val year: Int,
    val lit: Boolean,
)

/**
 * 犊皮衬状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property yellowing 泛黄度 = min(1, (2026 - year) / 200)，钳到 [0, 1]（判据②）。
 * @property rough 绒面粗糙；基线 0.45，背光减 0.15，钳到 [0, 0.6]（判据③④）。
 */
data class VellumState(
    val spec: VellumSpec,
    val yellowing: Float,
    val rough: Float,
)

/** 事件封闭集合：书架侧发动作，年代折算、绒面钝化规则收口在 [ShelfvellumHost]。 */
sealed interface ShelfvellumEvent {

    /** 设成书年代；≤0 按未知年代处理计 invalid（判据①）。 */
    data class SetYear(val y: Int) : ShelfvellumEvent

    /** 设受光面；背光时粗糙减 0.15 计 dulled（判据③）。 */
    data class SetLit(val flag: Boolean) : ShelfvellumEvent

    /** 复位到未设年代态；累计统计不清零。 */
    data object Reset : ShelfvellumEvent
}

/** 本包内收口标记：常规接受 / 未知年代 / 绒面钝化 / 重复幂等 / 被拒。 */
enum class ShelfvellumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 年代 ≤0 未知年代，按 2000 折算。 */
    INVALID,

    /** 背光看不出绒面，粗糙被钝化。 */
    DULLED,

    /** 同 year+lit 重复下发，状态未变，幂等不改状态。 */
    IDEMPOTENT,

    /** Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 invalid / dulled）/ Empty（未设年代）/ Failed。 */
enum class ShelfvellumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
