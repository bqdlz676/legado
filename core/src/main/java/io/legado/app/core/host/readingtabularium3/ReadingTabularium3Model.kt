package io.legado.app.core.host.readingtabularium3

/**
 * 档案库（tabularium）秩序纯数据模型。
 * 为什么这样做：把柜数与过道宽毫米数收口成不可变快照，秩序感折算与壅塞判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。类型名带 3 以避让已占用的 readingtabularium 名位。
 */

/**
 * 档案库规格（不可变，外部只读）。
 *
 * @property cabinets 柜数，钳到 [2, 16]，越界计 clamped（判据①）。
 * @property aisleMm 过道宽毫米数，钳到 [600, 2400]，越界计 clamped（判据②）。
 */
data class Tabularium3Spec(
    val cabinets: Int,
    val aisleMm: Int,
)

/**
 * 档案库状态快照（不可变，外部只读）。
 *
 * @property spec 当前柜数与过道宽；未设柜数时为 Empty（判据⑥）。
 * @property order 秩序感 = min(1, 柜数/16×0.5 + 过道/2400×0.5)，钳到 [0,1]（判据③）。
 * @property blocked 是否壅塞；过道宽严格小于 900mm 时为 true（判据④）。
 */
data class Tabularium3State(
    val spec: Tabularium3Spec,
    val order: Float,
    val blocked: Boolean,
)

/** 事件封闭集合：设柜数 / 设过道 / 复位；钳制、壅塞与幂等规则收口在 [ReadingTabularium3Host]。 */
sealed interface Readingtabularium3Event {

    /** 设柜数；钳到 [2, 16]，越界计 clamped（判据①）。 */
    data class SetCabinets(val n: Int) : Readingtabularium3Event

    /** 设过道宽毫米数；钳到 [600, 2400]，越界计 clamped（判据②）。 */
    data class SetAisle(val mm: Int) : Readingtabularium3Event

    /** 复位到未设柜数态；累计统计不清零。 */
    data object Reset : Readingtabularium3Event
}

/** 本包内收口标记：常规接受 / 柜数或过道钳制 / 壅塞触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class Readingtabularium3Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柜数或过道宽越界被钳回区间。 */
    CLAMPED,

    /** 过道宽严格小于 900mm，档案库壅塞。 */
    BLOCKED,

    /** 连续相同 (cabinets, aisleMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed（本包入参为 Int，此标记不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / blocked）/ Empty（未设柜数）/ Failed。 */
enum class Readingtabularium3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
