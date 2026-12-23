package io.legado.app.core.host.shelfprothyrum2

/**
 * 门廊（prothyrum）纯数据模型（为什么这样做：把柱数、雨棚宽与折算出的门庭感 / 是否光秃收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 门廊规格（不可变，外部只读）。
 *
 * @property posts 柱数，钳到 [2, 10]，越界计 clamped（判据①）。
 * @property canopyMm 雨棚宽毫米，钳到 [300, 1600]，越界计 clamped（判据②）。
 */
data class Prothyrum2Spec(
    val posts: Int,
    val canopyMm: Int,
)

/**
 * 门廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property portal 门庭感 = 柱数/10×0.45 + 雨棚宽/1600×0.55，取 min(1) 后钳到 [0,1]（判据③）。
 * @property bare 是否光秃；雨棚宽 < 500 时 bare=true，计 bare（判据④，500 不判）。
 */
data class Prothyrum2State(
    val spec: Prothyrum2Spec,
    val portal: Float,
    val bare: Boolean,
)

/** 事件封闭集合：门廊侧发动作，钳制、光秃与幂等校验规则收口在 [ShelfProthyrum2Host]。 */
sealed interface Shelfprothyrum2Event {

    /** 设柱数；钳到 [2, 10]，越界计 clamped（判据①）。 */
    data class SetPosts(val n: Int) : Shelfprothyrum2Event

    /** 设雨棚宽毫米；钳到 [300, 1600]，越界计 clamped；未设柱数时拒入（判据②）。 */
    data class SetCanopy(val mm: Int) : Shelfprothyrum2Event

    /** 复位到未设柱数态；累计统计不清零。 */
    data object Reset : Shelfprothyrum2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 光秃 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfprothyrum2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柱数或雨棚宽越界被钳回区间。 */
    CLAMPED,

    /** 雨棚宽 < 500，门庭敞露光秃。 */
    BARE,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设柱数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包 Int 入参，分支保留不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / bare）/ Empty（未设柱数）/ Failed。 */
enum class Shelfprothyrum2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
