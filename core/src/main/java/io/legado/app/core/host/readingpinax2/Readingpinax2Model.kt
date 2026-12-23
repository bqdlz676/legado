package io.legado.app.core.host.readingpinax2

/**
 * 版牍架（pinax）纯数据模型（为什么这样做：把版数、架宽与折算出的取阅顺手度 / 是否局促收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 版牍架规格（不可变，外部只读）。
 *
 * @property tablets 版数，钳到 [1, 10]，越界计 clamped（判据①）。
 * @property railMm 架宽（毫米），钳到 [500, 2000]，越界计 clamped（判据②）。
 */
data class Pinax2Spec(
    val tablets: Int,
    val railMm: Int,
)

/**
 * 版牍架状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property reach 取阅顺手度 = 架宽/2000×0.6 + (10−版数)/9×0.4，取 min(1) 后钳 [0,1]（判据③）。
 * @property cramped 是否局促；架宽 < 700 时 cramped=true，计 cramped（判据④）。
 */
data class Pinax2State(
    val spec: Pinax2Spec,
    val reach: Float,
    val cramped: Boolean,
)

/** 事件封闭集合：版牍架侧发动作，钳制、局促与幂等校验规则收口在 [Readingpinax2Host]。 */
sealed interface Readingpinax2Event {

    /** 设版数；钳到 [1, 10]，越界计 clamped（判据①）。 */
    data class SetTablets(val n: Int) : Readingpinax2Event

    /** 设架宽（毫米）；钳到 [500, 2000]，越界计 clamped（判据②）。 */
    data class SetRail(val mm: Int) : Readingpinax2Event

    /** 复位到未设版数态；累计统计不清零。 */
    data object Reset : Readingpinax2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 局促 / 同值幂等 / 被拒 / 非法输入。 */
enum class Readingpinax2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 版数或架宽越界被钳回区间。 */
    CLAMPED,

    /** 架宽 < 700，架上取阅局促。 */
    CRAMPED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设版数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参全 Int，此枚举仅为收口保留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cramped）/ Empty（未设版数）/ Failed。 */
enum class Readingpinax2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
