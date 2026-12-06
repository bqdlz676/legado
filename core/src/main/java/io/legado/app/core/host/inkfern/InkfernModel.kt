package io.legado.app.core.host.inkfern

/**
 * 墨蕨纯数据模型（为什么这样做：把羽叶片数与墨绿浓淡折算的蕨姿舒展度、是否团蹙
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 墨蕨规格（不可变，外部只读）。
 *
 * @property frondCount 羽叶片数，钳到 [3, 15]，越界计 clamped（判据①）。
 * @property inkDepth 墨绿浓淡 [0, 1]，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class FernSpec(
    val frondCount: Int,
    val inkDepth: Float,
)

/**
 * 墨蕨状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨蕨规格。
 * @property spread 舒展度 = min(1, 羽片数/15 × 0.6 + (1 − 墨绿浓淡) × 0.4)，钳到 [0, 1]（判据③）。
 * @property curled 舒展度 < 0.3 时为 true，计 curled（判据④）。
 */
data class FernState(
    val spec: FernSpec,
    val spread: Float,
    val curled: Boolean,
)

/** 事件封闭集合：排版侧发动作，羽片数 / 墨绿钳制与团蹙判定规则收口在 [InkfernHost]。 */
sealed interface InkfernEvent {

    /** 上报羽叶片数；钳到 [3, 15]，越界计 clamped（判据①）。 */
    data class SetFronds(val n: Int) : InkfernEvent

    /** 上报墨绿浓淡 [0, 1]；钳到 [0, 1]，越界计 clamped（判据②）。 */
    data class SetDepth(val d: Float) : InkfernEvent

    /** 复位到未设羽片态；累计统计不清零。 */
    data object Reset : InkfernEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 团蹙 / 空态或 Failed 拒入 / 重复幂等。 */
enum class InkfernMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 羽片数或墨绿浓淡越界被钳回区间。 */
    CLAMPED,

    /** 舒展度过低，蕨姿团蹙。 */
    CURLED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / curled）/ Empty（未设羽片）/ Failed。 */
enum class InkfernStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
