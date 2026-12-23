package io.legado.app.core.host.shelfcolumn

/**
 * 书架立柱纯数据模型（为什么这样做：把立柱截面与层高折算成单柱承重与是否需双柱的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 立柱规格（不可变，外部只读）。
 *
 * @property sectionMm 立柱截面边长（mm），钳到 [30, 200]（判据①）。
 * @property tierHeightMm 层高（mm），钳到 [200, 450]（判据②）。
 */
data class ColumnSpec(
    val sectionMm: Float,
    val tierHeightMm: Float,
)

/**
 * 立柱状态快照（不可变，外部只读）。
 *
 * @property spec 当前立柱规格；未设截面时截面恒 0、层高 0（判据⑥ Empty 口径）。
 * @property capacityKg 单柱承重（kg），钳到 [0, 500]，保留 1 位小数（判据③）。
 * @property doubleColumn 承重 < 60kg 判为需双柱（判据④）。
 */
data class ColumnState(
    val spec: ColumnSpec,
    val capacityKg: Float,
    val doubleColumn: Boolean,
)

/** 事件封闭集合：书架立柱发动作，截面 / 层高规则收口在 [ShelfcolumnHost]。 */
sealed interface ShelfcolumnEvent {

    /** 设截面边长；越界钳到 [30, 200]，连续同截面同层高幂等（判据①⑤）。 */
    data class SetSection(val mm: Float) : ShelfcolumnEvent

    /** 设层高；越界钳到 [200, 450]，连续同层高同截面幂等（判据②⑤）。 */
    data class SetTier(val h: Float) : ShelfcolumnEvent

    /** 复位到未设截面态；累计统计不清零。 */
    data object Reset : ShelfcolumnEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 需双柱 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfcolumnMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 截面或层高越界被钳回。 */
    CLAMPED,

    /** 承重低于阈值，需加双柱。 */
    DOUBLE,

    /** 连续同截面同层高，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / doubleColumn）/ Empty（未设截面）/ Failed。 */
enum class ShelfcolumnStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
