package io.legado.app.core.host.shelfabacus2

/**
 * 算盘板（abacus2）纯数据模型（为什么这样做：把盘面宽、格数与折算出的铺展度 / 是否稀疏收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 算盘板规格（不可变，外部只读）。
 *
 * @property panelMm 盘面宽（毫米），钳到 [100, 900]，越界计 clamped（判据①）。
 * @property coffers 格数，钳到 [1, 9]，越界计 clamped（判据②）。
 */
data class Abacus2Spec(
    val panelMm: Int,
    val coffers: Int,
)

/**
 * 算盘板状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property spread 铺展度 = 盘面宽/900×0.5 + 格数/9×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property gappy 是否稀疏；格数 < 3 时 gappy=true，计 gappy（判据④）。
 */
data class Abacus2State(
    val spec: Abacus2Spec,
    val spread: Float,
    val gappy: Boolean,
)

/** 事件封闭集合：算盘板侧发动作，钳制、稀疏与幂等校验规则收口在 [Shelfabacus2Host]。 */
sealed interface Shelfabacus2Event {

    /** 设盘面宽（毫米）；钳到 [100, 900]，越界计 clamped（判据①）。 */
    data class SetPanel(val mm: Int) : Shelfabacus2Event

    /** 设格数；钳到 [1, 9]，越界计 clamped（判据②）。 */
    data class SetCoffers(val n: Int) : Shelfabacus2Event

    /** 复位到未设盘面态；累计统计不清零。 */
    data object Reset : Shelfabacus2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 稀疏 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfabacus2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 盘面宽或格数越界被钳回区间。 */
    CLAMPED,

    /** 格数 < 3，盘面格位不足判稀疏。 */
    GAPPY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设盘面 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（Int-only 预留收口，当前不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / gappy）/ Empty（未设盘面）/ Failed。 */
enum class Shelfabacus2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
