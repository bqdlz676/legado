package io.legado.app.core.host.inkzaffre

/**
 * 钴蓝纯数据模型（为什么这样做：把钴矿纯度与煅烧次数折算成深蓝沉稳度与是否发灰的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 钴矿规格（不可变，外部只读）。
 *
 * @property cobaltPurity 钴矿纯度，钳到 [0, 1]（判据①）。
 * @property calcineRounds 煅烧次数，钳到 [0, 8]（判据②）。
 */
data class ZaffreSpec(
    val cobaltPurity: Float,
    val calcineRounds: Int,
)

/**
 * 钴蓝状态快照（不可变，外部只读）。
 *
 * @property spec 当前钴矿规格；未设纯度时纯度恒 0、煅烧次数恒 0（判据⑥ Empty 口径）。
 * @property deepBlue 深蓝沉稳归一值，钳到 [0, 1]（判据③）。
 * @property ashen 纯度严格小于 0.25 时判为发灰（判据④）。
 */
data class ZaffreState(
    val spec: ZaffreSpec,
    val deepBlue: Float,
    val ashen: Boolean,
)

/** 事件封闭集合：钴蓝侧发动作，煅烧规则收口在 [InkzaffreHost]。 */
sealed interface InkzaffreEvent {

    /** 设钴矿纯度；越界钳到 [0, 1]，连续同纯度同次数幂等（判据①⑤）。 */
    data class SetPurity(val v: Float) : InkzaffreEvent

    /** 设煅烧次数；越界钳到 [0, 8]，连续同次数同纯度幂等（判据②⑤）。 */
    data class SetCalcine(val n: Int) : InkzaffreEvent

    /** 复位到未设钴矿态；累计统计不清零。 */
    data object Reset : InkzaffreEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发灰 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkzaffreMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 纯度或煅烧次数越界被钳回。 */
    CLAMPED,

    /** 纯度落发灰闸门以内，钴料判发灰。 */
    ASHEN,

    /** 连续同纯度同次数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / ashen）/ Empty（未设钴矿）/ Failed。 */
enum class InkzaffreStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
