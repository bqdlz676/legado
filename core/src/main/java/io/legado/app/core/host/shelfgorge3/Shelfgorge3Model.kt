package io.legado.app.core.host.shelfgorge3

/**
 * 刻槽饰（gorge）纯数据模型（为什么这样做：把槽数、扫掠深度与折算出的刻塑感 / 是否钝口收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 刻槽规格（不可变，外部只读）。
 *
 * @property flutes 槽数，钳到 [2, 12]，越界计 clamped（判据①）。
 * @property sweepMm 扫掠深度 mm，钳到 [8, 80]，越界计 clamped（判据②）。
 */
data class Gorge3Spec(
    val flutes: Int,
    val sweepMm: Int,
)

/**
 * 刻槽状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property carve 刻塑感 = 槽数/12×0.5 + 扫掠/80×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property blunt 是否钝口；扫掠深度严格小于 20mm 时 blunt=true，计 blunt（判据④）。
 */
data class Gorge3State(
    val spec: Gorge3Spec,
    val carve: Float,
    val blunt: Boolean,
)

/** 事件封闭集合：刻槽侧发动作，钳制、钝口与幂等校验规则收口在 [ShelfGorge3Host]。 */
sealed interface Shelfgorge3Event {

    /** 设槽数；钳到 [2, 12]，越界计 clamped（判据①）。 */
    data class SetFlutes(val n: Int) : Shelfgorge3Event

    /** 设扫掠深度 mm；钳到 [8, 80]，未设槽数前被拒（判据②⑥）。 */
    data class SetSweep(val mm: Int) : Shelfgorge3Event

    /** 复位到未设槽数态；累计统计不清零。 */
    data object Reset : Shelfgorge3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 钝口 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfgorge3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 槽数或扫掠深度越界被钳回区间。 */
    CLAMPED,

    /** 扫掠深度 < 20mm，槽口钝涩。 */
    BLUNT,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设槽数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包 Int 入参，契约保留不可达分支）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / blunt）/ Empty（未设槽数）/ Failed。 */
enum class Shelfgorge3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
