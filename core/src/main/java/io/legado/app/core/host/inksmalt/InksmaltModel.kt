package io.legado.app.core.host.inksmalt

/**
 * 雪青墨纯数据模型（为什么这样做：把钴料量与烧成温折算的幽蓝明净、发紫判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 雪青墨规格（不可变，外部只读）。
 *
 * @property cobaltG 钴料量（g），钳到 [0, 50]（判据①）。
 * @property firingTempC 烧成温（℃），钳到 [600, 1200]（判据②）。
 */
data class SmaltSpec(
    val cobaltG: Float,
    val firingTempC: Float,
)

/**
 * 雪青墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前雪青墨规格；未设钴料时钴料取下限、烧成温取下限（判据⑥ Empty）。
 * @property clarity 幽蓝明净归一值，钳到 [0, 1]（判据③）。
 * @property purpling 是否发紫；烧成温 > 1100 为 true（判据④）。
 */
data class SmaltState(
    val spec: SmaltSpec,
    val clarity: Float,
    val purpling: Boolean,
)

/** 事件封闭集合：排版侧发动作，钴料量 / 烧成温钳制与发紫判定收口在 [InksmaltHost]。 */
sealed interface InksmaltEvent {

    /** 设钴料量（g）；钳到 [0, 50]，同钴同温幂等（判据①⑤）。 */
    data class SetCobalt(val c: Float) : InksmaltEvent

    /** 设烧成温（℃）；钳到 [600, 1200]，同钴同温幂等（判据②⑤）。 */
    data class SetTemp(val t: Float) : InksmaltEvent

    /** 复位到未设钴料态；累计统计不清零。 */
    data object Reset : InksmaltEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发紫 / 同参幂等 / 拒入 / 非法输入进 Failed。 */
enum class InksmaltMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 钴料量或烧成温越界被钳回。 */
    CLAMPED,

    /** 烧成温越过发紫闸门。 */
    PURPLING,

    /** 连续同钴同温，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / purpling）/ Empty（未设钴料）/ Failed。 */
enum class InksmaltStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
