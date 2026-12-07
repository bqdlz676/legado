package io.legado.app.core.host.inkstibnite2

/**
 * 辉锑矿（stibnite）纯数据模型。
 * 为什么这样做：把针数与闪泽比收口成不可变快照，闪泽度与发脆判定由 Host 归一后回填；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import。
 */

/**
 * 辉锑矿规格（不可变，外部只读）。
 *
 * @property needle 针数，钳到 [0, 20]，越界计 clamped（判据①）。
 * @property sheenRatio 闪泽比，钳到 [0, 1]，越界计 clamped；非有限值落 Failed（判据②）。
 */
data class Stibnite2Spec(
    val needle: Int,
    val sheenRatio: Float,
)

/**
 * 辉锑矿状态快照（不可变，外部只读）。
 *
 * @property spec 当前针数与闪泽比；未设针数时为 Empty（判据⑥）。
 * @property glint 闪泽 = min(1, 针数/20×0.6 + 闪泽比×0.4)，钳到 [0,1]（判据③）。
 * @property brittle 是否发脆；闪泽比严格小于 0.2 时为 true（判据④）。
 */
data class Stibnite2State(
    val spec: Stibnite2Spec,
    val glint: Float,
    val brittle: Boolean,
)

/** 事件封闭集合：设针数 / 设闪泽比 / 复位；钳制、发脆与幂等规则收口在 [Inkstibnite2Host]。 */
sealed interface Inkstibnite2Event {

    /** 设针数；钳到 [0, 20]，越界计 clamped（判据①）。 */
    data class SetNeedle(val n: Int) : Inkstibnite2Event

    /** 设闪泽比；钳到 [0, 1]，非有限值落 Failed（判据②）。 */
    data class SetSheen(val v: Float) : Inkstibnite2Event

    /** 复位到未设针数态；累计统计不清零。 */
    data object Reset : Inkstibnite2Event
}

/** 本包内收口标记：常规接受 / 针数或闪泽比钳制 / 发脆触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Inkstibnite2Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 针数或闪泽比越界被钳回区间。 */
    CLAMPED,

    /** 闪泽比严格小于 0.2，矿质发脆。 */
    BRITTLE,

    /** 连续相同 (needle, sheenRatio)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / brittle）/ Empty（未设针数）/ Failed。 */
enum class Inkstibnite2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
