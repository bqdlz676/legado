package io.legado.app.core.host.readingscrinium

/**
 * 阅读卷轴匣纯数据模型（为什么这样做：把格位宽度与卷轴数折算成抽取顺手度与是否挤压的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有卷轴 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 阅读卷轴匣规格（不可变，外部只读）。
 *
 * @property slotWidthMm 格位宽度（毫米），钳到 [60, 600]（判据①）。
 * @property scrollCount 卷轴数，钳到 [1, 120]（判据②）。
 */
data class ScriniumSpec(
    val slotWidthMm: Int,
    val scrollCount: Int,
)

/**
 * 阅读卷轴匣状态快照（不可变，外部只读）。
 *
 * @property spec 当前卷轴匣规格；未设格宽时宽度恒下限 60、卷轴数恒下限 1（判据⑥ Empty 口径）。
 * @property extraction 抽取顺手度，按判据③折算并钳到 [0, 1]。
 * @property squeezed 卷轴数 > 90 判为挤压（判据④）。
 */
data class ScriniumState(
    val spec: ScriniumSpec,
    val extraction: Float,
    val squeezed: Boolean,
)

/** 事件封闭集合：卷轴匣发动作，格宽 / 卷轴数规则收口在 [ReadingscriniumHost]。 */
sealed interface ReadingscriniumEvent {

    /** 设格位宽度（毫米）；越界钳到 [60, 600]，连续同宽同卷轴数幂等（判据①⑤）。 */
    data class SetWidth(val n: Int) : ReadingscriniumEvent

    /** 设卷轴数；越界钳到 [1, 120]，连续同卷轴数同宽幂等（判据②⑤）。 */
    data class SetScrolls(val n: Int) : ReadingscriniumEvent

    /** 复位到未设格宽态；累计统计不清零。 */
    data object Reset : ReadingscriniumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 挤压 / 同参幂等 / 空态拒入 / 非法输入进 Failed。 */
enum class ReadingscriniumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 格位宽度或卷轴数越界被钳回区间。 */
    CLAMPED,

    /** 卷轴数 > 90，判为挤压。 */
    SQUEEZED,

    /** 连续同宽同卷轴数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / squeezed）/ Empty（未设格宽）/ Failed。 */
enum class ReadingscriniumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
