package io.legado.app.core.host.inkbamboo

/**
 * 画中墨竹纯数据模型（为什么这样做：把竹节数与墨色浓淡折算的画面平衡度、是否过满
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 墨竹规格（不可变，外部只读）。
 *
 * @property nodeCount 竹节数，钳到 [0, 120]，越界计 clamped（判据①）。
 * @property inkTone 墨色浓淡 [0, 1]，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class BambooSpec(
    val nodeCount: Int,
    val inkTone: Float,
)

/**
 * 墨竹状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨竹规格。
 * @property balance 画面平衡度 = min(1, 竹节数/80 × 0.7 + 墨色 × 0.3)，钳到 [0, 1]（判据③）。
 * @property tooFull 平衡度 > 0.85 时为 true，计 tooFull（判据④）。
 */
data class BambooState(
    val spec: BambooSpec,
    val balance: Float,
    val tooFull: Boolean,
)

/** 事件封闭集合：排版侧发动作，竹节 / 墨色钳制与过满判定规则收口在 [InkbambooHost]。 */
sealed interface InkbambooEvent {

    /** 上报竹节数；钳到 [0, 120]，越界计 clamped（判据①）。 */
    data class DataReady(val n: Int) : InkbambooEvent

    /** 设墨色浓淡 [0, 1]；钳到 [0, 1]，越界计 clamped（判据②）。 */
    data class SetTone(val v: Float) : InkbambooEvent

    /** 复位到未设竹节态；累计统计不清零。 */
    data object Reset : InkbambooEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 画面过满 / 空态或 Failed 拒入 / 重复幂等。 */
enum class InkbambooMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 竹节或墨色越界被钳回区间。 */
    CLAMPED,

    /** 平衡度超限，画面过满。 */
    TOOFULL,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / tooFull）/ Empty（未设竹节）/ Failed。 */
enum class InkbambooStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
