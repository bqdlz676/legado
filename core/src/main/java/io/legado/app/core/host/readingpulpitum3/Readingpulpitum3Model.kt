package io.legado.app.core.host.readingpulpitum3

/**
 * 台前壁（pulpitum）纯数据模型（为什么这样做：把板数、壁高毫米数与折算出的背景感 /
 * 是否过矮收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 台前壁规格（不可变，外部只读）。
 *
 * @property panels 板数，钳到 [2, 10]，越界计 clamped（判据①）。
 * @property heightMm 壁高毫米数，钳到 [600, 3000]，越界计 clamped（判据②）。
 */
data class Pulpitum3Spec(
    val panels: Int,
    val heightMm: Int,
)

/**
 * 台前壁状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property backdrop 背景感 = 板数/10×0.4 + 壁高/3000×0.6，取 min(1) 后钳到 [0,1]（判据③）。
 * @property dwarfed 是否过矮；壁高严格小于 1000mm 时 dwarfed=true，计 dwarfed（判据④）。
 */
data class Pulpitum3State(
    val spec: Pulpitum3Spec,
    val backdrop: Float,
    val dwarfed: Boolean,
)

/** 事件封闭集合：台前壁侧发动作，钳制、过矮与幂等校验规则收口在 [Readingpulpitum3Host]。 */
sealed interface Readingpulpitum3Event {

    /** 设板数；钳到 [2, 10]，越界计 clamped（判据①）。 */
    data class SetPanels(val n: Int) : Readingpulpitum3Event

    /** 设壁高毫米数；钳到 [600, 3000]，越界计 clamped（判据②）。 */
    data class SetHeight(val mm: Int) : Readingpulpitum3Event

    /** 复位到未设板数态；累计统计不清零。 */
    data object Reset : Readingpulpitum3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 过矮 / 同值幂等 / 被拒 / 非法输入。 */
enum class Readingpulpitum3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 板数或壁高越界被钳回区间。 */
    CLAMPED,

    /** 壁高严格小于 1000mm，台前壁压不住背景。 */
    DWARFED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设板数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参均为 Int，契约对齐保留，运行期不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dwarfed）/ Empty（未设板数）/ Failed。 */
enum class Readingpulpitum3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
