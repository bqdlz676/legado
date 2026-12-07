package io.legado.app.core.host.readingaedicula

/**
 * 神龛小室（readingaedicula）纯数据模型（为什么这样做：把龛宽、灯具数与折算出的独读
 * 专注度 / 是否溢光收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，
 * 本包与 core/host 其他子包互不 import）。
 */

/**
 * 神龛小室规格（不可变，外部只读）。
 *
 * @property nicheWidthMm 龛宽（mm），钳到 [600, 3000]，越界计 clamped（判据①）。
 * @property lamps 灯具数，钳到 [0, 6]，越界计 clamped（判据②）。
 */
data class AediculaSpec(
    val nicheWidthMm: Int,
    val lamps: Int,
)

/**
 * 神龛小室状态快照（不可变，外部只读）。
 *
 * @property spec 当前龛宽与灯具数；未设龛宽时为 Empty（判据⑥）。
 * @property focus 独读专注度 = min(1, 每灯龛宽/700)，钳到 [0,1]（判据③）。
 * @property spill 是否溢光；每灯龛宽 < 300 时为 true（判据④）。
 */
data class AediculaState(
    val spec: AediculaSpec,
    val focus: Float,
    val spill: Boolean,
)

/** 事件封闭集合：设龛宽 / 设灯具 / 复位；钳制、溢光与幂等校验规则收口在 [ReadingaediculaHost]。 */
sealed interface ReadingaediculaEvent {

    /** 设龛宽（mm）；越界钳到 [600, 3000]，计 clamped（判据①）。 */
    data class SetWidth(val mm: Int) : ReadingaediculaEvent

    /** 设灯具数；越界钳到 [0, 6]，计 clamped（判据②）。 */
    data class SetLamps(val n: Int) : ReadingaediculaEvent

    /** 复位到未设龛宽态；累计统计不清零。 */
    data object Reset : ReadingaediculaEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 溢光触发 / 同值幂等 / 被拒 / 非法输入。 */
enum class ReadingaediculaMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 龛宽或灯具数越界被钳回区间。 */
    CLAMPED,

    /** 每灯龛宽 < 300，灯光外溢。 */
    SPILL,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed（本包 Int 入口下对称保留，当前事件集不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / spill）/ Empty（未设龛宽）/ Failed。 */
enum class ReadingaediculaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
