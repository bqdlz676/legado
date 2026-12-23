package io.legado.app.core.host.readingcist

/**
 * 阅读石箱（cist）纯数据模型（为什么这样做：把箱格数与封存层数归一后的取阅可达度、
 * 深埋判定收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 石箱规格（不可变，外部只读）。
 *
 * @property boxSlots 箱格数，钳到 [1, 120]（判据①）。
 * @property sealLayers 封存层数，钳到 [0, 8]（判据②）。
 */
data class CistSpec(
    val boxSlots: Int,
    val sealLayers: Int,
)

/**
 * 石箱状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设箱格时箱格取下限、层数取下限（判据⑥ Empty）。
 * @property access 取阅可达度归一值，钳到 [0, 1]（判据③）。
 * @property buried 是否深埋；封存层数 >= 6 为 true（判据④）。
 */
data class CistState(
    val spec: CistSpec,
    val access: Float,
    val buried: Boolean,
)

/** 事件封闭集合：排版侧发动作，石箱规则收口在 [ReadingcistHost]。 */
sealed interface ReadingcistEvent {

    /** 设箱格数；越界钳到 [1, 120]，同箱格同层数幂等（判据①⑤）。 */
    data class SetSlots(val n: Int) : ReadingcistEvent

    /** 设封存层数；越界钳到 [0, 8]，同箱格同层数幂等（判据②⑤）。 */
    data class SetSeals(val l: Int) : ReadingcistEvent

    /** 复位到无箱格态；累计统计不清零。 */
    data object Reset : ReadingcistEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 深埋 / 同参幂等 / 拒入 / 非法输入进 Failed。 */
enum class ReadingcistMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 箱格或层数越界被钳回。 */
    CLAMPED,

    /** 封存层数达到深埋闸门。 */
    BURIED,

    /** 连续同箱格同层数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / buried）/ Empty（未设箱格）/ Failed。 */
enum class ReadingcistStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
