package io.legado.app.core.host.shelfmantel

/**
 * 书架壁炉架纯数据模型（为什么这样做：把书架上方壁炉架的架长与摆设器物数折算的承载余量、
 * 是否压弯收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 壁炉架规格（不可变，外部只读）。
 *
 * @property mantelWidthMm 架长（毫米），钳到 [300, 1800]，越界计 clamped（判据①）。
 * @property objectCount 摆设器物数，钳到 [0, 20]，越界计 clamped（判据②）。
 */
data class MantelSpec(
    val mantelWidthMm: Float,
    val objectCount: Int,
)

/**
 * 壁炉架状态快照（不可变，外部只读）。
 *
 * @property spec 当前壁炉架规格。
 * @property loadRatio 承载比 = min(1, 器物数 × 0.6 / (架长 / 600))，钳到 [0, 1]（判据③）。
 * @property sags 承载比 > 0.75 时为 true，计 sags（判据④）。
 */
data class MantelState(
    val spec: MantelSpec,
    val loadRatio: Float,
    val sags: Boolean,
)

/** 事件封闭集合：排版侧发动作，架长 / 器物数钳制与压弯判定规则收口在 [ShelfmantelHost]。 */
sealed interface ShelfmantelEvent {

    /** 设架长（毫米）；钳到 [300, 1800]，越界计 clamped（判据①）。 */
    data class SetWidth(val mm: Float) : ShelfmantelEvent

    /** 上报摆设器物数；钳到 [0, 20]，越界计 clamped（判据②）。 */
    data class DataReady(val n: Int) : ShelfmantelEvent

    /** 复位到未设架长态；累计统计不清零。 */
    data object Reset : ShelfmantelEvent
}

/** 本包内收口标记：常规接受 / 层级钳制 / 壁炉架压弯 / 空态或 Failed 拒入 / 重复幂等。 */
enum class ShelfmantelMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 架长或器物数越界被钳回区间。 */
    CLAMPED,

    /** 承载比超限，壁炉架压弯。 */
    SAGS,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 连续相同输入，重复事件幂等不改状态。 */
    IDEMPOTENT,
}

/** 宿主四态：Ready / Degraded（有 clamped / sags）/ Empty（未设架长）/ Failed。 */
enum class ShelfmantelStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
