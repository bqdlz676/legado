package io.legado.app.core.host.shelfspira

/**
 * 螺旋（spira）纯数据模型（为什么这样做：把圈数、螺距与折算出的张紧度 / 是否松弛收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 螺旋规格（不可变，外部只读）。
 *
 * @property turns 缠绕圈数，钳到 [1, 24]，越界计 clamped（判据①）。
 * @property pitchMm 螺距（毫米），钳到 [4, 40]，越界计 clamped（判据②）。
 */
data class SpiraSpec(
    val turns: Int,
    val pitchMm: Int,
)

/**
 * 螺旋状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property tension 张紧度 = 圈数/24×0.55 + (40−螺距)/36×0.45，取 min(1) 后钳到 [0,1]（判据③）。
 * @property slack 是否松弛；螺距 > 32 时 slack=true，计 slack（判据④）。
 */
data class SpiraState(
    val spec: SpiraSpec,
    val tension: Float,
    val slack: Boolean,
)

/** 事件封闭集合：螺旋侧发动作，钳制、松弛与幂等校验规则收口在 [ShelfspiraHost]。 */
sealed interface SpiraEvent {

    /** 设缠绕圈数；钳到 [1, 24]，越界计 clamped（判据①）。 */
    data class SetTurns(val n: Int) : SpiraEvent

    /** 设螺距（毫米）；钳到 [4, 40]，越界计 clamped（判据②）。 */
    data class SetPitch(val mm: Int) : SpiraEvent

    /** 复位到未设圈数态；累计统计不清零。 */
    data object Reset : SpiraEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 松弛 / 同值幂等 / 被拒 / 非法输入。 */
enum class SpiraMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 圈数或螺距越界被钳回区间。 */
    CLAMPED,

    /** 螺距 > 32，螺旋张力不足判松弛。 */
    SLACK,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设圈数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（Int-only 预留收口，当前不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / slack）/ Empty（未设圈数）/ Failed。 */
enum class SpiraStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
