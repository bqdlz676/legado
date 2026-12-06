package io.legado.app.core.host.shelfechinus

/**
 * 卵形垫托（柱头 echinus）纯数据模型（为什么这样做：把瓣数与鼓凸比折算成承压过渡度与
 * 是否开裂的不可变快照；适用条件：纯 JVM 调度层，不持有构件 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 卵形垫托规格（不可变，外部只读）。
 *
 * @property petalCount 瓣数，钳到 [4, 48]（判据①）。
 * @property bulgeRatio 鼓凸比，钳到 [0.05, 1.5]（判据②）。
 */
data class EchinusSpec(
    val petalCount: Int,
    val bulgeRatio: Float,
)

/**
 * 卵形垫托状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设瓣数时瓣数恒 4、鼓凸比恒 0.05（判据⑥ Empty 口径）。
 * @property bearing 承压过渡归一值，按判据③折算并钳到 [0, 1]。
 * @property cracked 瓣数严格大于 24 时判为开裂（判据④）。
 */
data class EchinusState(
    val spec: EchinusSpec,
    val bearing: Float,
    val cracked: Boolean,
)

/** 事件封闭集合：垫托侧发动作，瓣数 / 鼓凸比规则收口在 [ShelfechinusHost]。 */
sealed interface ShelfechinusEvent {

    /** 设瓣数；越界钳到 [4, 48]，连续同瓣同凸幂等（判据①⑤）。 */
    data class SetPetals(val n: Int) : ShelfechinusEvent

    /** 设鼓凸比；越界钳到 [0.05, 1.5]，连续同凸同瓣幂等（判据②⑤）。 */
    data class SetBulge(val v: Float) : ShelfechinusEvent

    /** 复位到未设瓣数态；累计统计不清零。 */
    data object Reset : ShelfechinusEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 开裂 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfechinusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 瓣数或鼓凸比越界被钳回区间。 */
    CLAMPED,

    /** 瓣数 > 24，判为开裂。 */
    CRACKED,

    /** 连续同瓣同凸，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cracked）/ Empty（未设瓣数）/ Failed。 */
enum class ShelfechinusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
