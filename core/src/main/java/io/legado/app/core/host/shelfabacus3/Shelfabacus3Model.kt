package io.legado.app.core.host.shelfabacus3

/**
 * 顶板（abacus）轮廓纯数据模型。
 * 为什么这样做：把柱宽毫米数与线脚道数收口成不可变快照，轮廓利落度与崩边判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。类型名带 3 以避让已占用的 shelfabacus / shelfabacus2。
 */

/**
 * 顶板规格（不可变，外部只读）。
 *
 * @property pillarMm 柱宽毫米数，钳到 [8, 60]，越界计 clamped（判据①）。
 * @property mouldings 线脚道数，钳到 [0, 4]，越界计 clamped（判据②）。
 */
data class Abacus3Spec(
    val pillarMm: Int,
    val mouldings: Int,
)

/**
 * 顶板状态快照（不可变，外部只读）。
 *
 * @property spec 当前柱宽与线脚；未设柱宽时为 Empty（判据⑥）。
 * @property crisp 轮廓利落度 = min(1, 线脚/4×0.6 + 柱宽/60×0.4)，钳到 [0,1]（判据③）。
 * @property chipped 是否崩边；柱宽严格小于 14mm 时为 true（判据④）。
 */
data class Abacus3State(
    val spec: Abacus3Spec,
    val crisp: Float,
    val chipped: Boolean,
)

/** 事件封闭集合：设柱宽 / 设线脚 / 复位；钳制、崩边与幂等规则收口在 [Shelfabacus3Host]。 */
sealed interface Shelfabacus3Event {

    /** 设柱宽毫米数；钳到 [8, 60]，越界计 clamped（判据①）。 */
    data class SetPillar(val mm: Int) : Shelfabacus3Event

    /** 设线脚道数；钳到 [0, 4]，越界计 clamped（判据②）。 */
    data class SetMouldings(val n: Int) : Shelfabacus3Event

    /** 复位到未设柱宽态；累计统计不清零。 */
    data object Reset : Shelfabacus3Event
}

/** 本包内收口标记：常规接受 / 柱宽或线脚钳制 / 崩边触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Shelfabacus3Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柱宽或线脚道数越界被钳回区间。 */
    CLAMPED,

    /** 柱宽严格小于 14mm，顶板崩边。 */
    CHIPPED,

    /** 连续相同 (pillarMm, mouldings)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed（本包入参为 Int，此标记不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / chipped）/ Empty（未设柱宽）/ Failed。 */
enum class Shelfabacus3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
