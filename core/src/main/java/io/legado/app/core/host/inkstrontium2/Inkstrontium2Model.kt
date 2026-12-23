package io.legado.app.core.host.inkstrontium2

/**
 * 锶黄配色纯数据模型（为什么这样做：把锶黄份数与清漆比折算的亮黄明度 / 是否粉化收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 *
 * 注：旧 `inkstrontium` 包名已被历史契约占用，本包类型名一律带 2 后缀，并存不合并。
 */

/**
 * 锶黄规格（不可变，外部只读）。
 *
 * @property yellowParts 锶黄份数，钳到 [0, 12]，越界计 clamped（判据①）。
 * @property varnishRatio 清漆比例，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Inkstrontium2Spec(
    val yellowParts: Int,
    val varnishRatio: Float,
)

/**
 * 锶黄状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property brightness 亮黄明度 = 锶黄份/12×0.7 + 清漆比×0.3，取 min(1) 后钳到 [0,1]（判据③）。
 * @property chalking 是否粉化；清漆比 < 0.12 时 chalking=true，计 chalking（判据④）。
 */
data class Inkstrontium2State(
    val spec: Inkstrontium2Spec,
    val brightness: Float,
    val chalking: Boolean,
)

/** 事件封闭集合：锶黄侧发动作，钳制、粉化与幂等校验规则收口在 [Inkstrontium2Host]。 */
sealed interface Inkstrontium2Event {

    /** 设锶黄份数；钳到 [0, 12]，越界计 clamped（判据①）。 */
    data class SetYellow(val n: Int) : Inkstrontium2Event

    /** 设清漆比例；钳到 [0, 1]，非有限浮点落 Failed（判据②）。 */
    data class SetVarnish(val v: Float) : Inkstrontium2Event

    /** 复位到未设锶黄份态；累计统计不清零。 */
    data object Reset : Inkstrontium2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 粉化 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkstrontium2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 锶黄份或清漆比越界被钳回区间。 */
    CLAMPED,

    /** 清漆比 < 0.12，色层粉化。 */
    CHALKING,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设锶黄份 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / chalking）/ Empty（未设锶黄份）/ Failed。 */
enum class Inkstrontium2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
