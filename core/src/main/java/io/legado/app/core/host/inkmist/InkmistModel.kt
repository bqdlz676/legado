package io.legado.app.core.host.inkmist

/**
 * 墨雾残留纯数据模型（为什么这样做：把雾层出生时间、密度钳制与消退移除收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型与系统时钟，本包与其他 host 子包互不 import）。
 */

/**
 * 单层墨雾（不可变，外部只读）。
 *
 * @property bornMs 出生时间戳（由事件入参传入，Host 不取系统时钟）。
 * @property density 本层密度，钳到 [0, 0.35]（判据①）。
 */
data class MistLayer(
    val bornMs: Long,
    val density: Float,
)

/**
 * 墨雾状态快照（不可变，外部只读）。
 *
 * @property layers 当前留存的雾层序列。
 * @property opacity 各层密度之和，钳到 [0, 1]（判据⑤）。
 */
data class InkmistState(
    val layers: List<MistLayer>,
    val opacity: Float,
)

/** 事件封闭集合：翻页侧发动作，密度钳制 / 挤出 / 消退规则收口在 [InkmistHost]。 */
sealed interface InkmistEvent {

    /** 生一层雾；密度钳制，层满挤出最早层（判据①②）。 */
    data class Spawn(val density: Float, val atMs: Long) : InkmistEvent

    /** 按当前时间消退；超龄层移除，时间倒流被拒（判据③④）。 */
    data class Fade(val nowMs: Long) : InkmistEvent

    /** 复位到无雾态；累计统计不清零。 */
    data object Reset : InkmistEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 挤出最早层 / 超龄消退 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkmistMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 密度越界被钳回。 */
    CLAMPED,

    /** 层满挤出最早层。 */
    DISPLACED,

    /** 超龄层被消退移除。 */
    EXPIRED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / displaced / expired）/ Empty（无雾）/ Failed。 */
enum class InkmistStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
