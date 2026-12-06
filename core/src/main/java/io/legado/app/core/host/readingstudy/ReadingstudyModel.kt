package io.legado.app.core.host.readingstudy

/**
 * 阅读书斋纯数据模型（为什么这样做：把书案数与窗光比折算成静读专注与是否眩光的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 书斋规格（不可变，外部只读）。
 *
 * @property deskCount 书案数，钳到 [1, 6]（判据①）。
 * @property windowLightRatio 窗光比，钳到 [0, 1]（判据②）。
 */
data class StudySpec(
    val deskCount: Int,
    val windowLightRatio: Float,
)

/**
 * 书斋状态快照（不可变，外部只读）。
 *
 * @property spec 当前书斋规格；未设书案时书案数恒下限 1、窗光比恒下限 0（判据⑥ Empty 口径）。
 * @property focus 静读专注度，按判据③折算并钳到 [0, 1]。
 * @property glare 窗光比 > 0.85 判为眩光（判据④）。
 */
data class StudyState(
    val spec: StudySpec,
    val focus: Float,
    val glare: Boolean,
)

/** 事件封闭集合：书斋发动作，书案 / 窗光规则收口在 [ReadingstudyHost]。 */
sealed interface ReadingstudyEvent {

    /** 设书案数；越界钳到 [1, 6]，连续同案同光幂等（判据①⑤）。 */
    data class SetDesks(val n: Int) : ReadingstudyEvent

    /** 设窗光比；越界钳到 [0, 1]，连续同光同案幂等（判据②⑤）。 */
    data class SetLight(val r: Float) : ReadingstudyEvent

    /** 复位到未设书案态；累计统计不清零。 */
    data object Reset : ReadingstudyEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 眩光 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingstudyMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 书案数或窗光比越界被钳回区间。 */
    CLAMPED,

    /** 窗光比 > 0.85，判为眩光。 */
    GLARE,

    /** 连续同案同光，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / glare）/ Empty（未设书案）/ Failed。 */
enum class ReadingstudyStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
