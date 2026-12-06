package io.legado.app.core.host.inkrock

/**
 * 墨石纯数据模型（为什么这样做：把石棱数与墨积归一后的骨力度、糊团判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 墨石规格（不可变，外部只读）。
 *
 * @property edgeCount 石棱数，钳到 [3, 15]（判据①）。
 * @property inkAccumulation 墨积占比，钳到 [0, 1]（判据②）。
 */
data class RockSpec(
    val edgeCount: Int,
    val inkAccumulation: Float,
)

/**
 * 墨石状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨石规格；未设石棱时石棱取下限、墨积取下限（判据⑥ Empty）。
 * @property bone 骨力度归一值，钳到 [0, 1]（判据③）。
 * @property blob 是否糊成团；骨力 < 0.3 为 true（判据④）。
 */
data class RockState(
    val spec: RockSpec,
    val bone: Float,
    val blob: Boolean,
)

/** 事件封闭集合：排版侧发动作，墨石规则收口在 [InkrockHost]。 */
sealed interface InkrockEvent {

    /** 设石棱数；越界钳到 [3, 15]，同棱同积幂等（判据①⑤）。 */
    data class SetEdges(val n: Int) : InkrockEvent

    /** 设墨积；越界钳到 [0, 1]，同棱同积幂等（判据②⑤）。 */
    data class SetAccumulation(val a: Float) : InkrockEvent

    /** 复位到无石棱态；累计统计不清零。 */
    data object Reset : InkrockEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 糊团 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class InkrockMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 石棱数或墨积越界被钳回。 */
    CLAMPED,

    /** 骨力低于阈值，糊成团。 */
    BLOB,

    /** 连续同棱同积，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / blob）/ Empty（未设石棱）/ Failed。 */
enum class InkrockStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
