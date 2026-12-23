package io.legado.app.core.host.shelfbeadreel

/**
 * 书架卷草珠饰纯数据模型（为什么这样做：把珠列数与卷须长折算的连续纹样、断卷判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 卷草珠饰规格（不可变，外部只读）。
 *
 * @property beadRowCount 珠列数，钳到 [1, 12]，越界计 clamped（判据①）。
 * @property tendrilLengthMm 卷须长（毫米），钳到 [5, 80]，越界计 clamped（判据②）。
 */
data class BeadreelSpec(
    val beadRowCount: Int,
    val tendrilLengthMm: Float,
)

/**
 * 卷草珠饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前珠列数与卷须长；未设珠列时珠列取下限、卷须长取下限（判据⑥ Empty）。
 * @property continuity 连续纹样归一值，钳到 [0, 1]（判据③）。
 * @property severed 是否断卷；卷须长 < 12mm 为 true（判据④）。
 */
data class BeadreelState(
    val spec: BeadreelSpec,
    val continuity: Float,
    val severed: Boolean,
)

/** 事件封闭集合：排版侧发动作，珠列数 / 卷须长钳制与断卷判定收口在 [ShelfbeadreelHost]。 */
sealed interface ShelfbeadreelEvent {

    /** 设珠列数；钳到 [1, 12]，同珠列同卷须幂等（判据①⑤）。 */
    data class SetRows(val n: Int) : ShelfbeadreelEvent

    /** 设卷须长（毫米）；钳到 [5, 80]，同珠列同卷须幂等（判据②⑤）。 */
    data class SetTendril(val l: Float) : ShelfbeadreelEvent

    /** 复位到未设珠列态；累计统计不清零。 */
    data object Reset : ShelfbeadreelEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 断卷 / 同参幂等 / 拒入 / 非法输入进 Failed。 */
enum class ShelfbeadreelMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 珠列数或卷须长越界被钳回。 */
    CLAMPED,

    /** 卷须长越过断卷闸门。 */
    SEVERED,

    /** 连续同珠列同卷须，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / severed）/ Empty（未设珠列）/ Failed。 */
enum class ShelfbeadreelStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
