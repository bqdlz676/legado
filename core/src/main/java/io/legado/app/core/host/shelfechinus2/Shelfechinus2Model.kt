package io.legado.app.core.host.shelfechinus2

/**
 * 柱头垫纯数据模型（为什么这样做：把瓣数、外张量与折算出的垫鼓度 / 是否膨鼓收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 *
 * 说明：shelfechinus 包名已被占用，本包类型名带 2 以避重名。
 */

/**
 * 柱头垫规格（不可变，外部只读）。
 *
 * @property lobes 瓣数，钳到 [4, 20]，越界计 clamped（判据①）。
 * @property flareMm 外张量（毫米），钳到 [5, 90]，越界计 clamped（判据②）。
 */
data class Echinus2Spec(
    val lobes: Int,
    val flareMm: Int,
)

/**
 * 柱头垫状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property cushion 垫鼓度 = min(1, 瓣数/20×0.45 + 外张量/90×0.55)，再钳到 [0,1]（判据③）。
 * @property bulbous 是否膨鼓；外张量 > 70 时 bulbous=true，计 bulbous（判据④，70 不判）。
 */
data class Echinus2State(
    val spec: Echinus2Spec,
    val cushion: Float,
    val bulbous: Boolean,
)

/** 事件封闭集合：柱头垫侧发动作，钳制、膨鼓与幂等校验规则收口在 [Shelfechinus2Host]。 */
sealed interface Shelfechinus2Event {

    /** 设瓣数；钳到 [4, 20]，越界计 clamped（判据①）。 */
    data class SetLobes(val n: Int) : Shelfechinus2Event

    /** 设外张量（毫米）；钳到 [5, 90]，越界计 clamped（判据②）。 */
    data class SetFlare(val mm: Int) : Shelfechinus2Event

    /** 复位到未设瓣数态；累计统计不清零。 */
    data object Reset : Shelfechinus2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 膨鼓 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfechinus2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 瓣数或外张量越界被钳回区间。 */
    CLAMPED,

    /** 外张量 > 70，柱头垫膨鼓。 */
    BULBOUS,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设瓣数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参均为 Int，该分支不可达，仅契约对齐保留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / bulbous）/ Empty（未设瓣数）/ Failed。 */
enum class Shelfechinus2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
