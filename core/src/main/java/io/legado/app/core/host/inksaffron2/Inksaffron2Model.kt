package io.legado.app.core.host.inksaffron2

/**
 * 藏红花黄（saffron）纯数据模型。
 * 为什么这样做：把蕊份与日晒时长收口成不可变快照，金黄暖度（warmth）与褪白判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 藏红花黄规格（不可变，外部只读）。
 *
 * @property threadParts 蕊份，钳到 [0, 14]，越界计 clamped（判据①）。
 * @property sunHours 日晒时长（h），钳到 [0, 72]，越界计 clamped（判据②）。
 */
data class Inksaffron2Spec(
    val threadParts: Int,
    val sunHours: Int,
)

/**
 * 藏红花黄状态快照（不可变，外部只读）。
 *
 * @property spec 当前蕊份与日晒时长；未设蕊份时为 Empty（判据⑥）。
 * @property warmth 金黄暖度 = min(1, 蕊份/14×0.75 + (72−日晒)/72×0.25)，钳到 [0,1]（判据③）。
 * @property faded 是否褪白；日晒 > 48 时为 true（判据④）。
 */
data class Inksaffron2State(
    val spec: Inksaffron2Spec,
    val warmth: Float,
    val faded: Boolean,
)

/** 事件封闭集合：设蕊份 / 设日晒 / 复位；钳制、褪白与幂等规则收口在 [Inksaffron2Host]。 */
sealed interface Inksaffron2Event {

    /** 设蕊份；越界钳到 [0, 14]，计 clamped（判据①）。 */
    data class SetThreads(val n: Int) : Inksaffron2Event

    /** 设日晒时长（h）；越界钳到 [0, 72]，计 clamped（判据②）。 */
    data class SetSun(val h: Int) : Inksaffron2Event

    /** 复位到未设蕊份态；累计统计不清零。 */
    data object Reset : Inksaffron2Event
}

/** 本包内收口标记：常规接受 / 蕊份或日晒钳制 / 褪白触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Inksaffron2Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 蕊份或日晒越界被钳回。 */
    CLAMPED,

    /** 触发褪白判定（日晒 > 48）。 */
    FADED,

    /** 连续相同 (蕊份, 日晒)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / faded）/ Empty（未设蕊份）/ Failed。 */
enum class Inksaffron2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
