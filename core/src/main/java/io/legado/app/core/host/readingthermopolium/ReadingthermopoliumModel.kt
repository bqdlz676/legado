package io.legado.app.core.host.readingthermopolium

/**
 * 阅读酒食店纯数据模型（为什么这样做：把酒瓮数与吧台长度折算成坐饮热度与是否拥挤的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 酒食店规格（不可变，外部只读）。
 *
 * @property jarCount 酒瓮数，钳到 [2, 60]（判据①）。
 * @property counterLengthMm 吧台长度（毫米），钳到 [600, 6000]（判据②）。
 */
data class ThermopoliumSpec(
    val jarCount: Int,
    val counterLengthMm: Int,
)

/**
 * 酒食店状态快照（不可变，外部只读）。
 *
 * @property spec 当前酒食店规格；未设酒瓮时瓮数恒 2、吧台恒 6000（判据⑥ Empty 口径）。
 * @property warmth 坐饮热度，按判据③折算并钳到 [0, 1]。
 * @property jammed 酒瓮数 > 40 判为拥挤（判据④）。
 */
data class ThermopoliumState(
    val spec: ThermopoliumSpec,
    val warmth: Float,
    val jammed: Boolean,
)

/** 事件封闭集合：酒食店发动作，酒瓮 / 吧台规则收口在 [ReadingthermopoliumHost]。 */
sealed interface ReadingthermopoliumEvent {

    /** 设酒瓮数；越界钳到 [2, 60]，连续同瓮同台幂等（判据①⑤）。 */
    data class SetJars(val n: Int) : ReadingthermopoliumEvent

    /** 设吧台长度（毫米）；越界钳到 [600, 6000]，连续同台同瓮幂等（判据②⑤）。 */
    data class SetCounter(val v: Int) : ReadingthermopoliumEvent

    /** 复位到未设酒瓮态；累计统计不清零。 */
    data object Reset : ReadingthermopoliumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 拥挤 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingthermopoliumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 酒瓮数或吧台长度越界被钳回区间。 */
    CLAMPED,

    /** 酒瓮数 > 40，判为拥挤。 */
    JAMMED,

    /** 连续同瓮同台，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / jammed）/ Empty（未设酒瓮）/ Failed。 */
enum class ReadingthermopoliumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
