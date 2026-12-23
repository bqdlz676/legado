package io.legado.app.core.host.shelfmensa3

/**
 * 案桌纯数据模型（为什么这样做：把桌数与台面厚折算成台面感 / 是否晃荡收口成不可变快照；
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 案桌规格（不可变，外部只读）。
 *
 * @property tables 桌数，钳到 [1, 8]，越界计 clamped（判据①）。
 * @property topMm 台面厚（毫米），钳到 [18, 96]，越界计 clamped（判据②）。
 */
data class Mensa3Spec(
    val tables: Int,
    val topMm: Int,
)

/**
 * 案桌状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property surface 台面感 = 桌数/8×0.45 + 台面厚/96×0.55，取 min(1) 后钳到 [0,1]（判据③）。
 * @property rickety 是否晃荡；台面厚 < 28 时 rickety=true，计 rickety（判据④）。
 */
data class Mensa3State(
    val spec: Mensa3Spec,
    val surface: Float,
    val rickety: Boolean,
)

/** 事件封闭集合：案桌发动作，钳制、晃荡与幂等校验规则收口在 [ShelfMensa3Host]。 */
sealed interface Shelfmensa3Event {

    /** 设桌数；钳到 [1, 8]，越界计 clamped（判据①）。 */
    data class SetTables(val n: Int) : Shelfmensa3Event

    /** 设台面厚（毫米）；钳到 [18, 96]，须先设桌数，否则拒入（判据②⑤）。 */
    data class SetTop(val mm: Int) : Shelfmensa3Event

    /** 复位到未设桌数态；累计统计不清零。 */
    data object Reset : Shelfmensa3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 晃荡 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfmensa3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 桌数或台面厚越界被钳回区间。 */
    CLAMPED,

    /** 台面厚 < 28，桌身晃荡。 */
    RICKETY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设桌数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入落 Failed（本包入参均为 Int，分支保留给契约对称）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / rickety）/ Empty（未设桌数）/ Failed。 */
enum class Shelfmensa3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
