package io.legado.app.core.host.inkverdigris3

/**
 * 铜绿配色纯数据模型（为什么这样做：把锈龄、铜占比与折算出的绿调 / 是否结壳收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 *
 * 说明：verdigris 系列包名已被 inkverdigris / inkverdigris2 占用，本包类型名带 3 以避重名。
 */

/**
 * 铜绿规格（不可变，外部只读）。
 *
 * @property tarnish 锈龄（年），钳到 [0, 24]，越界计 clamped（判据①）。
 * @property copperRatio 铜占比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Verdigris3Spec(
    val tarnish: Int,
    val copperRatio: Float,
)

/**
 * 铜绿状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property green 绿调 = min(1, 锈龄/24×0.55 + 铜占比×0.45)，再钳到 [0,1]（判据③）。
 * @property crusty 是否结壳；铜占比 > 0.8 时 crusty=true，计 crusty（判据④，0.8 不判）。
 */
data class Verdigris3State(
    val spec: Verdigris3Spec,
    val green: Float,
    val crusty: Boolean,
)

/** 事件封闭集合：铜绿侧发动作，钳制、结壳与幂等校验规则收口在 [Inkverdigris3Host]。 */
sealed interface Inkverdigris3Event {

    /** 设锈龄（年）；钳到 [0, 24]，越界计 clamped（判据①）。 */
    data class SetTarnish(val n: Int) : Inkverdigris3Event

    /** 设铜占比；钳到 [0, 1]，非有限值（NaN / Inf）落 Failed（判据②）。 */
    data class SetCopper(val v: Float) : Inkverdigris3Event

    /** 复位到未设锈龄态；累计统计不清零。 */
    data object Reset : Inkverdigris3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 结壳 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkverdigris3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 锈龄或铜占比越界被钳回区间。 */
    CLAMPED,

    /** 铜占比 > 0.8，铜绿结壳。 */
    CRUSTY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设锈龄 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / crusty）/ Empty（未设锈龄）/ Failed。 */
enum class Inkverdigris3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
