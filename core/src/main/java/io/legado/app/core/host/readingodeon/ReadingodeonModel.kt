package io.legado.app.core.host.readingodeon

/**
 * 阅读音乐厅（odeon）纯数据模型（为什么这样做：把包厢层数与舞台开口宽度折算成听感包裹度与
 * 是否混响过长的不可变快照；适用条件：纯 JVM 调度层，不持有厅内 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 音乐厅规格（不可变，外部只读）。
 *
 * @property boxTiers 包厢层数，钳到 [1, 5]（判据①）。
 * @property prosceniumWidthM 舞台开口宽度（米），钳到 [4, 30]（判据②）。
 */
data class OdeonSpec(
    val boxTiers: Int,
    val prosceniumWidthM: Int,
)

/**
 * 音乐厅状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设包厢时层数恒 1、开口宽度恒 4（判据⑥ Empty 口径）。
 * @property wrap 听感包裹归一值，按判据③折算并钳到 [0, 1]。
 * @property reverberant 开口宽度严格大于 18 米判为混响过长（判据④）。
 */
data class OdeonState(
    val spec: OdeonSpec,
    val wrap: Float,
    val reverberant: Boolean,
)

/** 事件封闭集合：观演侧发动作，包厢层数 / 开口宽度规则收口在 [ReadingodeonHost]。 */
sealed interface ReadingodeonEvent {

    /** 设包厢层数；越界钳到 [1, 5]，连续同层同宽幂等（判据①⑤）。 */
    data class SetBoxes(val n: Int) : ReadingodeonEvent

    /** 设舞台开口宽度（米）；越界钳到 [4, 30]，连续同宽同层幂等（判据②⑤）。 */
    data class SetProscenium(val v: Int) : ReadingodeonEvent

    /** 复位到未设包厢态；累计统计不清零。 */
    data object Reset : ReadingodeonEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 混响过长 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingodeonMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 包厢层数或开口宽度越界被钳回区间。 */
    CLAMPED,

    /** 开口宽度 > 18 米，判为混响过长。 */
    REVERBERANT,

    /** 连续同层同宽，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（本包输入恒为 Int，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / reverberant）/ Empty（未设包厢）/ Failed。 */
enum class ReadingodeonStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
