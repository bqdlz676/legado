package io.legado.app.core.host.inkcerulean

/**
 * 天青（cerulean）纯数据模型（为什么这样做：把钴蓝份、蜡比与折算出的天空明亮度 / 是否发闷
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 天青规格（不可变，外部只读）。
 *
 * @property cobaltParts 钴蓝份，钳到 [0, 12]，越界计 clamped（判据①）。
 * @property waxRatio 蜡比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class CeruleanSpec(
    val cobaltParts: Int,
    val waxRatio: Float,
)

/**
 * 天青状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property sky 天空明亮度 = 钴蓝份/12×0.7 + (1 − 蜡比)×0.3，取 min(1) 后钳到 [0,1]（判据③）。
 * @property flat 是否发闷；蜡比 > 0.75 时 flat=true，计 flat（判据④）。
 */
data class CeruleanState(
    val spec: CeruleanSpec,
    val sky: Float,
    val flat: Boolean,
)

/** 事件封闭集合：天青侧发动作，钳制、发闷与幂等校验规则收口在 [InkceruleanHost]。 */
sealed interface InkceruleanEvent {

    /** 设钴蓝份；钳到 [0, 12]，越界计 clamped（判据①）。 */
    data class SetCobalt(val n: Int) : InkceruleanEvent

    /** 设蜡比；钳到 [0, 1]，非有限浮点落 Failed（判据②）。 */
    data class SetWax(val v: Float) : InkceruleanEvent

    /** 复位到未设钴蓝态；累计统计不清零。 */
    data object Reset : InkceruleanEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 发闷 / 同值幂等 / 被拒 / 非法输入。 */
enum class InkceruleanMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 钴蓝份或蜡比越界被钳回区间。 */
    CLAMPED,

    /** 蜡比 > 0.75，天青被蜡封发闷。 */
    FLAT,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设钴蓝 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / flat）/ Empty（未设钴蓝份）/ Failed。 */
enum class InkceruleanStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
