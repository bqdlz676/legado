package io.legado.app.core.host.readingauditorium3

/**
 * 听众席（auditorium）纯数据模型（为什么这样做：把层数、起坡与折算出的声场感 / 是否闷塞收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 听众席规格（不可变，外部只读）。
 *
 * @property tiers 层数，钳到 [2, 14]，越界计 clamped（判据①）。
 * @property riseMm 起坡（毫米），钳到 [300, 1800]，越界计 clamped（判据②）。
 */
data class Auditorium3Spec(
    val tiers: Int,
    val riseMm: Int,
)

/**
 * 听众席状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property acoustics 声场感 = 层数/14×0.45 + 起坡/1800×0.55，取 min(1) 后钳到 [0,1]（判据③）。
 * @property muffled 是否闷塞；起坡 < 500 时 muffled=true，计 muffled（判据④）。
 */
data class Auditorium3State(
    val spec: Auditorium3Spec,
    val acoustics: Float,
    val muffled: Boolean,
)

/** 事件封闭集合：听众席侧发动作，钳制、闷塞与幂等校验规则收口在 [ReadingAuditorium3Host]。 */
sealed interface Readingauditorium3Event {

    /** 设层数；钳到 [2, 14]，越界计 clamped（判据①）。 */
    data class SetTiers(val n: Int) : Readingauditorium3Event

    /** 设起坡（毫米）；钳到 [300, 1800]，越界计 clamped（判据②）。 */
    data class SetRise(val mm: Int) : Readingauditorium3Event

    /** 复位到未设层数态；累计统计不清零。 */
    data object Reset : Readingauditorium3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 闷塞 / 同值幂等 / 被拒 / 非法输入。 */
enum class Readingauditorium3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 层数或起坡越界被钳回区间。 */
    CLAMPED,

    /** 起坡 < 500，声场闷塞。 */
    MUFFLED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设层数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参恒 Int，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / muffled）/ Empty（未设层数）/ Failed。 */
enum class Readingauditorium3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
