package io.legado.app.core.host.shelfbaculus

/**
 * 撑杆（baculus）纯数据模型（为什么这样做：把杆长、插槽数与折算出的夹持度 / 是否松脱收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 撑杆规格（不可变，外部只读）。
 *
 * @property rodMm 杆长（毫米），钳到 [200, 1200]，越界计 clamped（判据①）。
 * @property sockets 插槽数，钳到 [1, 6]，越界计 clamped（判据②）。
 */
data class BaculusSpec(
    val rodMm: Int,
    val sockets: Int,
)

/**
 * 撑杆状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property grip 夹持度 = (1200−杆长)/1000×0.5 + 插槽/6×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property loose 是否松脱；杆长 > 900 时 loose=true，计 loose（判据④）。
 */
data class BaculusState(
    val spec: BaculusSpec,
    val grip: Float,
    val loose: Boolean,
)

/** 事件封闭集合：撑杆侧发动作，钳制、松脱与幂等校验规则收口在 [ShelfbaculusHost]。 */
sealed interface BaculusEvent {

    /** 设杆长（毫米）；钳到 [200, 1200]，越界计 clamped（判据①）。 */
    data class SetRod(val mm: Int) : BaculusEvent

    /** 设插槽数；钳到 [1, 6]，越界计 clamped（判据②）。 */
    data class SetSockets(val n: Int) : BaculusEvent

    /** 复位到未设杆长态；累计统计不清零。 */
    data object Reset : BaculusEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 松脱 / 同值幂等 / 被拒 / 非法输入。 */
enum class BaculusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 杆长或插槽数越界被钳回区间。 */
    CLAMPED,

    /** 杆长 > 900，夹持不足松脱。 */
    LOOSE,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设杆长 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / loose）/ Empty（未设杆长）/ Failed。 */
enum class BaculusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
