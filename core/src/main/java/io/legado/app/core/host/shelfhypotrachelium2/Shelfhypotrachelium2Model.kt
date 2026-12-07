package io.legado.app.core.host.shelfhypotrachelium2

/**
 * 柱颈（hypotrachelium）纯数据模型（为什么这样做：把颈高、凹槽数与折算出的过渡柔顺度 /
 * 是否掐腰收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 柱颈规格（不可变，外部只读）。
 *
 * @property neckMm 颈高（毫米），钳到 [20, 140]，越界计 clamped（判据①）。
 * @property flutes 凹槽数，钳到 [8, 24]，越界计 clamped（判据②）。
 */
data class Hypotrachelium2Spec(
    val neckMm: Int,
    val flutes: Int,
)

/**
 * 柱颈状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property transition 过渡柔顺度 = 颈高/140×0.55 + 凹槽数/24×0.45，取 min(1) 后钳到 [0,1]（判据③）。
 * @property pinched 是否掐腰；颈高 < 40 时 pinched=true，计 pinched（判据④）。
 */
data class Hypotrachelium2State(
    val spec: Hypotrachelium2Spec,
    val transition: Float,
    val pinched: Boolean,
)

/** 事件封闭集合：柱颈侧发动作，钳制、掐腰与幂等校验规则收口在 [Shelfhypotrachelium2Host]。 */
sealed interface Shelfhypotrachelium2Event {

    /** 设颈高（毫米）；钳到 [20, 140]，越界计 clamped（判据①）。 */
    data class SetNeck(val mm: Int) : Shelfhypotrachelium2Event

    /** 设凹槽数；钳到 [8, 24]，越界计 clamped（判据②）。 */
    data class SetFlutes(val n: Int) : Shelfhypotrachelium2Event

    /** 复位到未设颈高态；累计统计不清零。 */
    data object Reset : Shelfhypotrachelium2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 掐腰 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfhypotrachelium2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 颈高或凹槽数越界被钳回区间。 */
    CLAMPED,

    /** 颈高 < 40，柱颈内收掐腰。 */
    PINCHED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设颈高 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参为 Int，枚举留口不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / pinched）/ Empty（未设颈高）/ Failed。 */
enum class Shelfhypotrachelium2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
