package io.legado.app.core.host.readingvestibulum

/**
 * 阅读前厅（vestibulum）纯数据模型。
 * 为什么这样做：把门洞宽度与影壁数收口成不可变快照，过渡缓冲与穿堂风判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 前厅规格（不可变，外部只读）。
 *
 * @property doorWidthMm 门洞宽度（毫米），钳到 [600, 3600]，越界计 clamped（判据①）。
 * @property screenCount 影壁数，钳到 [0, 3]，越界计 clamped（判据②）。
 */
data class VestibulumSpec(
    val doorWidthMm: Int,
    val screenCount: Int,
)

/**
 * 前厅状态快照（不可变，外部只读）。
 *
 * @property spec 当前门洞宽度与影壁数；未设门洞时为 Empty（判据⑥）。
 * @property buffer 过渡缓冲 = min(1, 门洞/3600×0.4 + 影壁/3×0.6)，钳到 [0,1]（判据③）。
 * @property draft 是否穿堂风；影壁数 == 0 时为 true（判据④）。
 */
data class VestibulumState(
    val spec: VestibulumSpec,
    val buffer: Float,
    val draft: Boolean,
)

/** 事件封闭集合：设门洞宽度 / 设影壁数 / 复位；钳制、穿堂风与幂等规则收口在 [ReadingvestibulumHost]。 */
sealed interface ReadingvestibulumEvent {

    /** 设门洞宽度（毫米）；越界钳到 [600, 3600]，计 clamped（判据①）。 */
    data class SetDoor(val n: Int) : ReadingvestibulumEvent

    /** 设影壁数；越界钳到 [0, 3]，计 clamped（判据②）。 */
    data class SetScreens(val n: Int) : ReadingvestibulumEvent

    /** 复位到未设门洞态；累计统计不清零。 */
    data object Reset : ReadingvestibulumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 穿堂风 / 同参幂等 / 空态拒入 / 预留非有限输入进 Failed。 */
enum class ReadingvestibulumMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 门洞宽度或影壁数越界被钳回区间。 */
    CLAMPED,

    /** 影壁数 == 0，判为穿堂风。 */
    DRAFT,

    /** 连续相同 (门洞, 影壁)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（本包输入恒为 Int，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / draft）/ Empty（未设门洞）/ Failed。 */
enum class ReadingvestibulumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
