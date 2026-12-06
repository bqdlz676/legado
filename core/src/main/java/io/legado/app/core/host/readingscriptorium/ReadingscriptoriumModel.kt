package io.legado.app.core.host.readingscriptorium

/**
 * 阅读缮写室纯数据模型（为什么这样做：把抄手数与案台长折算成产能与是否拥挤的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有案台 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 缮写室规格（不可变，外部只读）。
 *
 * @property scribeCount 抄手数，钳到 [1, 24]（判据①）。
 * @property deskLengthMm 案台长（毫米），钳到 [600, 4000]（判据②）。
 */
data class ScriptoriumSpec(
    val scribeCount: Int,
    val deskLengthMm: Float,
)

/**
 * 缮写室状态快照（不可变，外部只读）。
 *
 * @property spec 当前缮写室规格；未设抄手时抄手数恒下限 1、案台长恒下限 600（判据⑥ Empty 口径）。
 * @property throughput 产能，按判据③折算并钳到 [0, 1]。
 * @property crowded 案台长 / 抄手数 < 800 判为拥挤（判据④）。
 */
data class ScriptoriumState(
    val spec: ScriptoriumSpec,
    val throughput: Float,
    val crowded: Boolean,
)

/** 事件封闭集合：缮写室发动作，抄手数 / 案台长规则收口在 [ReadingscriptoriumHost]。 */
sealed interface ReadingscriptoriumEvent {

    /** 设抄手数；越界钳到 [1, 24]，连续同抄同案幂等（判据①⑤）。 */
    data class SetScribes(val n: Int) : ReadingscriptoriumEvent

    /** 设案台长（毫米）；越界钳到 [600, 4000]，连续同案同抄幂等（判据②⑤）。 */
    data class SetDesk(val l: Float) : ReadingscriptoriumEvent

    /** 复位到未设抄手态；累计统计不清零。 */
    data object Reset : ReadingscriptoriumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 拥挤 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingscriptoriumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 抄手数或案台长越界被钳回区间。 */
    CLAMPED,

    /** 案台长 / 抄手数 < 800，判为拥挤。 */
    CROWDED,

    /** 连续同抄同案，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / crowded）/ Empty（未设抄手）/ Failed。 */
enum class ReadingscriptoriumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
