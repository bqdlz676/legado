package io.legado.app.core.host.inkcharcoal

/**
 * 墨炭纯数据模型（为什么这样做：把炭块数与墨黑度折算成沉厚度与是否焦死的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨炭规格（不可变，外部只读）。
 *
 * @property carbonBlockCount 炭块数，钳到 [1, 20]（判据①）。
 * @property inkBlackness 墨黑度，钳到 [0, 1]（判据②）。
 */
data class CharcoalSpec(
    val carbonBlockCount: Int,
    val inkBlackness: Float,
)

/**
 * 墨炭状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨炭规格；未设炭块时块数恒下限 1、黑度恒 0（判据⑥ Empty 口径）。
 * @property density 沉厚度，按判据③折算并钳到 [0, 1]。
 * @property scorched 黑度 > 0.95 判为焦死（判据④）。
 */
data class CharcoalState(
    val spec: CharcoalSpec,
    val density: Float,
    val scorched: Boolean,
)

/** 事件封闭集合：墨炭发动作，炭块数 / 墨黑度规则收口在 [InkcharcoalHost]。 */
sealed interface InkcharcoalEvent {

    /** 设炭块数；越界钳到 [1, 20]，连续同块同黑幂等（判据①⑤）。 */
    data class SetBlocks(val n: Int) : InkcharcoalEvent

    /** 设墨黑度；越界钳到 [0, 1]，连续同黑同块幂等（判据②⑤）。 */
    data class SetBlackness(val b: Float) : InkcharcoalEvent

    /** 复位到未设炭块态；累计统计不清零。 */
    data object Reset : InkcharcoalEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 焦死 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkcharcoalMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 炭块数或墨黑度越界被钳回区间。 */
    CLAMPED,

    /** 黑度 > 0.95，判为焦死。 */
    SCORCHED,

    /** 连续同块同黑，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / scorched）/ Empty（未设炭块）/ Failed。 */
enum class InkcharcoalStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
