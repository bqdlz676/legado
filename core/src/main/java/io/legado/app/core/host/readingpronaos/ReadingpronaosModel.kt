package io.legado.app.core.host.readingpronaos

/**
 * 前殿纯数据模型（为什么这样做：把门数与前庭进深折算成入殿通行力与是否拥堵的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 前殿规格（不可变，外部只读）。
 *
 * @property doorways 门数，钳到 [1, 12]（判据①）。
 * @property forecourtDepthM 前庭进深（米），钳到 [1, 20]（判据②）。
 */
data class PronaosSpec(
    val doorways: Int,
    val forecourtDepthM: Float,
)

/**
 * 前殿状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设门数时门数恒 1、进深恒 1（判据⑥ Empty 口径）。
 * @property throughput 入殿通行力归一值，按判据③折算并钳到 [0, 1]。
 * @property congested 门数严格小于 2 时判为拥堵（判据④）。
 */
data class PronaosState(
    val spec: PronaosSpec,
    val throughput: Float,
    val congested: Boolean,
)

/** 事件封闭集合：前殿发动作，门数 / 进深规则收口在 [ReadingpronaosHost]。 */
sealed interface PronaosEvent {

    /** 设门数；越界钳到 [1, 12]，连续同门同进深幂等（判据①⑤）。 */
    data class SetDoors(val n: Int) : PronaosEvent

    /** 设前庭进深（米）；越界钳到 [1, 20]，连续同进深同门幂等（判据②⑤）。 */
    data class SetDepth(val v: Float) : PronaosEvent

    /** 复位到未设门数态；累计统计不清零。 */
    data object Reset : PronaosEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 拥堵 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class PronaosMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 门数或进深越界被钳回区间。 */
    CLAMPED,

    /** 门数 < 2，判为拥堵。 */
    CONGESTED,

    /** 连续同门同进深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / congested）/ Empty（未设门数）/ Failed。 */
enum class PronaosStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
