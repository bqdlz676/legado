package io.legado.app.core.host.readingperistyle

/**
 * 阅读列柱廊纯数据模型（为什么这样做：把柱数均分与柱粗比折算成环廊节奏与是否遮景的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 列柱廊规格（不可变，外部只读）。
 *
 * @property columnCount 柱数，钳到 [6, 40]（判据①）。
 * @property columnSlenderness 柱粗比（细长比），钳到 [0, 1]（判据②）。
 */
data class PeristyleSpec(
    val columnCount: Int,
    val columnSlenderness: Float,
)

/**
 * 列柱廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前列柱廊规格；未设柱数时柱数恒 6、柱粗比恒 1（判据⑥ Empty 口径）。
 * @property rhythm 环廊节奏，按判据③折算并钳到 [0, 1]。
 * @property blocksView 柱粗比 < 0.2 判为遮景（判据④）。
 */
data class PeristyleState(
    val spec: PeristyleSpec,
    val rhythm: Float,
    val blocksView: Boolean,
)

/** 事件封闭集合：阅读列柱廊发动作，柱数 / 柱粗比规则收口在 [ReadingperistyleHost]。 */
sealed interface ReadingperistyleEvent {

    /** 设柱数；越界钳到 [6, 40]，连续同柱数同柱粗比幂等（判据①⑤）。 */
    data class SetColumns(val n: Int) : ReadingperistyleEvent

    /** 设柱粗比；越界钳到 [0, 1]，连续同柱粗比同柱数幂等（判据②⑤）。 */
    data class SetSlenderness(val s: Float) : ReadingperistyleEvent

    /** 复位到未设柱数态；累计统计不清零。 */
    data object Reset : ReadingperistyleEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 遮景 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingperistyleMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柱数或柱粗比越界被钳回区间。 */
    CLAMPED,

    /** 柱粗比 < 0.2，判为遮景。 */
    BLOCKS_VIEW,

    /** 连续同柱数同柱粗比，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / blocksView）/ Empty（未设柱数）/ Failed。 */
enum class ReadingperistyleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
