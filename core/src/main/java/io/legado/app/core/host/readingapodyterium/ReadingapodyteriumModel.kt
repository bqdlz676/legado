package io.legado.app.core.host.readingapodyterium

/**
 * 更衣室（apodyterium）纯数据模型（为什么这样做：把柜数、凳长与折算出的秩序感 / 是否杂乱
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 更衣室规格（不可变，外部只读）。
 *
 * @property lockers 柜数，钳到 [1, 12]，越界计 clamped（判据①）。
 * @property benchMm 凳长（毫米），钳到 [400, 2400]，越界计 clamped（判据②）。
 */
data class ApodyteriumSpec(
    val lockers: Int,
    val benchMm: Int,
)

/**
 * 更衣室状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property order 秩序感 = (12−柜数)/11×0.5 + 凳长/2400×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property cluttered 是否杂乱；柜数 > 9 时 cluttered=true，计 cluttered（判据④）。
 */
data class ApodyteriumState(
    val spec: ApodyteriumSpec,
    val order: Float,
    val cluttered: Boolean,
)

/** 事件封闭集合：更衣室侧发动作，钳制、杂乱与幂等校验规则收口在 [ReadingapodyteriumHost]。 */
sealed interface ApodyteriumEvent {

    /** 设柜数；钳到 [1, 12]，越界计 clamped（判据①）。 */
    data class SetLockers(val n: Int) : ApodyteriumEvent

    /** 设凳长（毫米）；钳到 [400, 2400]，越界计 clamped（判据②）。 */
    data class SetBench(val mm: Int) : ApodyteriumEvent

    /** 复位到未设柜数态；累计统计不清零。 */
    data object Reset : ApodyteriumEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 杂乱 / 同值幂等 / 被拒 / 非法输入。 */
enum class ApodyteriumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柜数或凳长越界被钳回区间。 */
    CLAMPED,

    /** 柜数 > 9，更衣拥挤判杂乱。 */
    CLUTTERED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设柜数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（Int-only 预留收口，当前不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cluttered）/ Empty（未设柜数）/ Failed。 */
enum class ApodyteriumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
