package io.legado.app.core.host.readingandron2

/**
 * 男室纯数据模型（为什么这样做：把床数与过道宽折算成私密感 / 是否局促收口成不可变快照；
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 男室规格（不可变，外部只读）。
 *
 * @property beds 床数，钳到 [1, 6]，越界计 clamped（判据①）。
 * @property passageMm 过道宽（毫米），钳到 [700, 2400]，越界计 clamped（判据②）。
 */
data class Andron2Spec(
    val beds: Int,
    val passageMm: Int,
)

/**
 * 男室状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property privacy 私密感 = 床数/6×0.45 + 过道宽/2400×0.55，取 min(1) 后钳到 [0,1]（判据③）。
 * @property cramped 是否局促；过道宽 < 950 时 cramped=true，计 cramped（判据④）。
 */
data class Andron2State(
    val spec: Andron2Spec,
    val privacy: Float,
    val cramped: Boolean,
)

/** 事件封闭集合：男室发动作，钳制、局促与幂等校验规则收口在 [ReadingAndron2Host]。 */
sealed interface Readingandron2Event {

    /** 设床数；钳到 [1, 6]，越界计 clamped（判据①）。 */
    data class SetBeds(val n: Int) : Readingandron2Event

    /** 设过道宽（毫米）；钳到 [700, 2400]，须先设床数，否则拒入（判据②⑤）。 */
    data class SetPassage(val mm: Int) : Readingandron2Event

    /** 复位到未设床数态；累计统计不清零。 */
    data object Reset : Readingandron2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 局促 / 同值幂等 / 被拒 / 非法输入。 */
enum class Readingandron2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 床数或过道宽越界被钳回区间。 */
    CLAMPED,

    /** 过道宽 < 950，室内局促。 */
    CRAMPED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设床数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入落 Failed（本包入参均为 Int，分支保留给契约对称）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cramped）/ Empty（未设床数）/ Failed。 */
enum class Readingandron2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
