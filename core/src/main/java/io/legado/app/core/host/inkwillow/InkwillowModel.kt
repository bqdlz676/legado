package io.legado.app.core.host.inkwillow

/**
 * 墨柳纯数据模型（为什么这样做：把柳丝数与墨垂度折算成风摆姿态与是否垂乱的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨柳规格（不可变，外部只读）。
 *
 * @property threadCount 柳丝数，钳到 [5, 30]（判据①）。
 * @property inkDroop 墨垂度 [0, 1]，钳到 [0, 1]（判据②）。
 */
data class WillowSpec(
    val threadCount: Int,
    val inkDroop: Float,
)

/**
 * 墨柳状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨柳规格；未设柳丝时丝数恒 0、垂度恒 0（判据⑥ Empty 口径）。
 * @property sway 风摆姿态，钳到 [0, 1]（判据③）。
 * @property tangled 墨垂度 > 0.85 判为垂乱（判据④）。
 */
data class WillowState(
    val spec: WillowSpec,
    val sway: Float,
    val tangled: Boolean,
)

/** 事件封闭集合：柳侧发动作，丝数 / 垂度规则收口在 [InkwillowHost]。 */
sealed interface InkwillowEvent {

    /** 设柳丝数；越界钳到 [5, 30]，连续同丝同垂幂等（判据①⑤）。 */
    data class SetThreads(val n: Int) : InkwillowEvent

    /** 设墨垂度；越界钳到 [0, 1]，连续同垂同丝幂等（判据②⑤）。 */
    data class SetDroop(val d: Float) : InkwillowEvent

    /** 复位到未设柳丝态；累计统计不清零。 */
    data object Reset : InkwillowEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 垂乱 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkwillowMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 丝数或垂度越界被钳回区间。 */
    CLAMPED,

    /** 墨垂度 > 0.85，判为垂乱。 */
    TANGLED,

    /** 连续同丝数同垂度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / tangled）/ Empty（未设柳丝）/ Failed。 */
enum class InkwillowStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
