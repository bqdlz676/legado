package io.legado.app.core.host.inkburntsienna

/**
 * 焦赭（burnt sienna）纯数据模型（为什么这样做：把土红焙烧度、含油量与折算出的暖赭沉稳度 /
 * 是否发黑收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 焦赭规格（不可变，外部只读）。
 *
 * @property roastLevel 土红焙烧度，钳到 [0, 1]，越界计 clamped（判据①）。
 * @property oilRatio 含油量，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class BurntsiennaSpec(
    val roastLevel: Float,
    val oilRatio: Float,
)

/**
 * 焦赭状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property warmth 暖赭沉稳度 = 焙烧度×0.6 + (1 − 含油量)×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property blackened 是否发黑；焙烧度 > 0.85f 时 blackened=true，计 blackened（判据④）。
 */
data class BurntsiennaState(
    val spec: BurntsiennaSpec,
    val warmth: Float,
    val blackened: Boolean,
)

/** 事件封闭集合：赭料侧发动作，钳制、发黑与幂等校验规则收口在 [InkburntsiennaHost]。 */
sealed interface InkburntsiennaEvent {

    /** 设土红焙烧度；钳到 [0, 1]，越界计 clamped（判据①）。 */
    data class SetRoast(val v: Float) : InkburntsiennaEvent

    /** 设含油量；钳到 [0, 1]，越界计 clamped（判据②）。 */
    data class SetOil(val v: Float) : InkburntsiennaEvent

    /** 复位到未设焙烧态；累计统计不清零。 */
    data object Reset : InkburntsiennaEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 发黑 / 同值幂等 / 被拒 / 非法输入。 */
enum class InkburntsiennaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 焙烧度或含油量越界被钳回区间。 */
    CLAMPED,

    /** 焙烧度 > 0.85f，赭料烧黑。 */
    BLACKENED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设焙烧 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / blackened）/ Empty（未设焙烧）/ Failed。 */
enum class InkburntsiennaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
