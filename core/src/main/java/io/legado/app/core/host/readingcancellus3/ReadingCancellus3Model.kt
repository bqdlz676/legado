package io.legado.app.core.host.readingcancellus3

/**
 * 格栅隔断纯数据模型（为什么这样做：把开间、屏板厚折算成格律感与是否滞光的不可变快照；
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 格栅规格（不可变，外部只读）。
 *
 * @property bays 开间数，钳到 [3, 15]，越界计 clamped（判据①）。
 * @property screenMm 屏板厚（毫米），钳到 [40, 240]，越界计 clamped（判据②）。
 */
data class Cancellus3Spec(
    val bays: Int,
    val screenMm: Int,
)

/**
 * 格栅状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设开间时开间恒 0、屏板厚 0（判据⑥ Empty 口径）。
 * @property lattice 格律感 = 开间/15×0.45 + 屏板厚/240×0.55，取 min(1) 后钳到 [0,1]（判据③）。
 * @property opaque 屏板厚 > 180 判滞光（判据④）。
 */
data class Cancellus3State(
    val spec: Cancellus3Spec,
    val lattice: Float,
    val opaque: Boolean,
)

/** 事件封闭集合：格栅侧发动作，钳制、滞光与幂等校验规则收口在 [ReadingCancellus3Host]。 */
sealed interface Readingcancellus3Event {

    /** 设开间数；钳到 [3, 15]，越界计 clamped（判据①⑤）。 */
    data class SetBays(val n: Int) : Readingcancellus3Event

    /** 设屏板厚；钳到 [40, 240]，越界计 clamped（判据②⑤）。 */
    data class SetScreen(val mm: Int) : Readingcancellus3Event

    /** 复位到未设开间态；累计统计不清零。 */
    data object Reset : Readingcancellus3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 滞光 / 同值幂等 / 空态拒入 / 非法输入进 Failed。 */
enum class Readingcancellus3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 开间或屏板厚越界被钳回区间。 */
    CLAMPED,

    /** 屏板厚高于滞光阈值，判滞光。 */
    OPAQUE,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（本包入参恒 Int，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / opaque）/ Empty（未设开间）/ Failed。 */
enum class Readingcancellus3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
