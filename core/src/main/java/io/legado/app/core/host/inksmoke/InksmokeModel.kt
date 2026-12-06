package io.legado.app.core.host.inksmoke

/**
 * 墨烟纯数据模型（为什么这样做：把烟缕数与墨散度折算成袅绕度与是否浊塞的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨烟规格（不可变，外部只读）。
 *
 * @property wispCount 烟缕数，钳到 [1, 12]（判据①）。
 * @property inkDispersion 墨散度，钳到 [0, 1]（判据②）。
 */
data class SmokeSpec(
    val wispCount: Int,
    val inkDispersion: Float,
)

/**
 * 墨烟状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨烟规格；未设烟缕时缕数恒 0、散度恒 0（判据⑥ Empty 口径）。
 * @property curling 袅绕度，钳到 [0, 1]（判据③）。
 * @property turbid 墨散度 > 0.9 判为浊塞（判据④）。
 */
data class SmokeState(
    val spec: SmokeSpec,
    val curling: Float,
    val turbid: Boolean,
)

/** 事件封闭集合：墨烟发动作，烟缕 / 散度规则收口在 [InksmokeHost]。 */
sealed interface InksmokeEvent {

    /** 设烟缕数；越界钳到 [1, 12]，连续同缕同散幂等（判据①⑤）。 */
    data class SetWisps(val n: Int) : InksmokeEvent

    /** 设墨散度；越界钳到 [0, 1]，连续同散同缕幂等（判据②⑤）。 */
    data class SetDispersion(val d: Float) : InksmokeEvent

    /** 复位到未设烟缕态；累计统计不清零。 */
    data object Reset : InksmokeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 浊塞 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InksmokeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 烟缕数或散度越界被钳回区间。 */
    CLAMPED,

    /** 墨散度 > 0.9，判为浊塞。 */
    TURBID,

    /** 连续同缕同散，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / turbid）/ Empty（未设烟缕）/ Failed。 */
enum class InksmokeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
