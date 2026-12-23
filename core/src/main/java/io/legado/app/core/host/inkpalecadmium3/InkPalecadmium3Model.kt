package io.legado.app.core.host.inkpalecadmium3

/**
 * 淡镉黄（pale cadmium）纯数据模型（为什么这样做：把装料份数、镉比与折算出的柠黄调 / 是否浮粉收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 淡镉黄规格（不可变，外部只读）。
 *
 * @property charge 装料份数，钳到 [0, 14]，越界计 clamped（判据①）。
 * @property cadmiumRatio 镉占比，钳到 [0, 1]，非有限浮点值落 Failed（判据②）。
 */
data class Palecadmium3Spec(
    val charge: Int,
    val cadmiumRatio: Float,
)

/**
 * 淡镉黄状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property lemon 柠黄调 = 装料/14×0.65 + 镉比×0.35，取 min(1) 后钳到 [0,1]（判据③）。
 * @property powdery 是否浮粉；镉比 < 0.22 时 powdery=true，计 powdery（判据④）。
 */
data class Palecadmium3State(
    val spec: Palecadmium3Spec,
    val lemon: Float,
    val powdery: Boolean,
)

/** 事件封闭集合：淡镉黄侧发动作，钳制、浮粉与幂等校验规则收口在 [InkPalecadmium3Host]。 */
sealed interface Inkpalecadmium3Event {

    /** 设装料份数；钳到 [0, 14]，越界计 clamped（判据①）。 */
    data class SetCharge(val n: Int) : Inkpalecadmium3Event

    /** 设镉占比；钳到 [0, 1]，非有限浮点值（NaN / Inf）落 Failed（判据②）。 */
    data class SetCadmium(val v: Float) : Inkpalecadmium3Event

    /** 复位到未设装料态；累计统计不清零。 */
    data object Reset : Inkpalecadmium3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 浮粉 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkpalecadmium3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 装料份数或镉比越界被钳回区间。 */
    CLAMPED,

    /** 镉比 < 0.22，粉质上浮浮粉。 */
    POWDERY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设装料 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / powdery）/ Empty（未设装料）/ Failed。 */
enum class Inkpalecadmium3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
