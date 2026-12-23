package io.legado.app.core.host.readingthermae2

/**
 * 浴场（thermae）纯数据模型（为什么这样做：把池数、厅宽与折算出的氤氲感 / 是否寒冷收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 浴场规格（不可变，外部只读）。
 *
 * @property pools 池数，钳到 [2, 8]，越界计 clamped（判据①）。
 * @property hallMm 厅宽毫米，钳到 [1500, 7000]，越界计 clamped（判据②）。
 */
data class Thermae2Spec(
    val pools: Int,
    val hallMm: Int,
)

/**
 * 浴场状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property steam 氤氲感 = 池数/8×0.4 + 厅宽/7000×0.6，取 min(1) 后钳到 [0,1]（判据③）。
 * @property chilly 是否寒冷；厅宽 < 2200 时 chilly=true，计 chilly（判据④，2200 不判）。
 */
data class Thermae2State(
    val spec: Thermae2Spec,
    val steam: Float,
    val chilly: Boolean,
)

/** 事件封闭集合：浴场侧发动作，钳制、寒冷与幂等校验规则收口在 [ReadingThermae2Host]。 */
sealed interface Readingthermae2Event {

    /** 设池数；钳到 [2, 8]，越界计 clamped（判据①）。 */
    data class SetPools(val n: Int) : Readingthermae2Event

    /** 设厅宽毫米；钳到 [1500, 7000]，越界计 clamped；未设池数时拒入（判据②）。 */
    data class SetHall(val mm: Int) : Readingthermae2Event

    /** 复位到未设池数态；累计统计不清零。 */
    data object Reset : Readingthermae2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 寒冷 / 同值幂等 / 被拒 / 非法输入。 */
enum class Readingthermae2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 池数或厅宽越界被钳回区间。 */
    CLAMPED,

    /** 厅宽 < 2200，热气不聚寒冷。 */
    CHILLY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设池数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包 Int 入参，分支保留不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / chilly）/ Empty（未设池数）/ Failed。 */
enum class Readingthermae2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
