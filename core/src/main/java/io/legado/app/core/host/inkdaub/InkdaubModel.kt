package io.legado.app.core.host.inkdaub

/**
 * 墨皴纯数据模型（为什么这样做：把皴笔层数与墨积折算成山石质感与是否板滞的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨皴规格（不可变，外部只读）。
 *
 * @property strokeLayers 皴笔层数，钳到 [1, 12]（判据①）。
 * @property inkBuildup 墨积 [0, 1]，钳到 [0, 1]（判据②）。
 */
data class DaubSpec(
    val strokeLayers: Int,
    val inkBuildup: Float,
)

/**
 * 墨皴状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨皴规格；未设层数时层数恒 0、墨积恒 0（判据⑥ Empty 口径）。
 * @property texture 山石质感，钳到 [0, 1]（判据③）。
 * @property rigid 质感 < 0.25 判为板滞（判据④）。
 */
data class DaubState(
    val spec: DaubSpec,
    val texture: Float,
    val rigid: Boolean,
)

/** 事件封闭集合：墨皴发动作，层数 / 墨积规则收口在 [InkdaubHost]。 */
sealed interface InkdaubEvent {

    /** 设皴笔层数；越界钳到 [1, 12]，连续同层同墨积幂等（判据①⑤）。 */
    data class SetLayers(val n: Int) : InkdaubEvent

    /** 设墨积；越界钳到 [0, 1]，连续同墨积同层幂等（判据②⑤）。 */
    data class SetBuildup(val b: Float) : InkdaubEvent

    /** 复位到未设层数态；累计统计不清零。 */
    data object Reset : InkdaubEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 板滞 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkdaubMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 层数或墨积越界被钳回区间。 */
    CLAMPED,

    /** 质感 < 0.25，判为板滞。 */
    RIGID,

    /** 连续同层同墨积，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / rigid）/ Empty（未设层数）/ Failed。 */
enum class InkdaubStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
