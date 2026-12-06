package io.legado.app.core.host.readingcubiculum

/**
 * 阅读卧房纯数据模型（为什么这样做：把榻位数与窗洞数折算成静读私密与是否闷气的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 阅读卧房规格（不可变，外部只读）。
 *
 * @property couchCount 榻位数，钳到 [1, 4]（判据①）。
 * @property windowCount 窗洞数，钳到 [0, 4]（判据②）。
 */
data class CubiculumSpec(
    val couchCount: Int,
    val windowCount: Int,
)

/**
 * 阅读卧房状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设榻位时榻位数恒下限 1、窗洞数恒下限 0（判据⑥ Empty 口径）。
 * @property privacy 静读私密归一值，按判据③折算并钳到 [0, 1]。
 * @property stuffy 窗洞数 == 0 时判为闷气（判据④）。
 */
data class CubiculumState(
    val spec: CubiculumSpec,
    val privacy: Float,
    val stuffy: Boolean,
)

/** 事件封闭集合：阅读卧房发动作，榻位 / 窗洞规则收口在 [ReadingcubiculumHost]。 */
sealed interface ReadingcubiculumEvent {

    /** 设榻位数；越界钳到 [1, 4]，连续同榻同窗幂等（判据①⑤）。 */
    data class SetCouches(val n: Int) : ReadingcubiculumEvent

    /** 设窗洞数；越界钳到 [0, 4]，连续同窗同榻幂等（判据②⑤）。 */
    data class SetWindows(val n: Int) : ReadingcubiculumEvent

    /** 复位到未设榻位态；累计统计不清零。 */
    data object Reset : ReadingcubiculumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 闷气 / 同参幂等 / 空态拒入 / 预留非有限输入进 Failed。 */
enum class ReadingcubiculumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 榻位数或窗洞数越界被钳回区间。 */
    CLAMPED,

    /** 窗洞数 == 0，判为闷气。 */
    STUFFY,

    /** 连续同榻同窗，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（本包输入恒为 Int，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / stuffy）/ Empty（未设榻位）/ Failed。 */
enum class ReadingcubiculumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
