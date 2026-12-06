package io.legado.app.core.host.inkorchid

/**
 * 墨兰纯数据模型（为什么这样做：把叶宽与墨润收口成不可变快照，飘逸度折算与板滞判定
 * 由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import）。
 */

/**
 * 墨兰规格（不可变，外部只读）。
 *
 * @property leafWidthMm 叶宽（毫米），钳到 [2,20]，越界计 clamped（判据①）。
 * @property inkMoisture 墨润 [0,1]，钳到 [0,1]，越界计 clamped（判据②）。
 */
data class OrchidSpec(
    val leafWidthMm: Float,
    val inkMoisture: Float,
)

/**
 * 墨兰状态快照（不可变，外部只读）。
 *
 * @property spec 当前叶宽与墨润；未设叶宽时为 Empty（判据⑥）。
 * @property grace 飘逸度 = min(1, (1 - |叶宽-8|/12) × 0.5 + 墨润 × 0.5)，钳到 [0,1]（判据③）。
 * @property stiff 是否板滞；grace < 0.3 时为 true（判据④）。
 */
data class OrchidState(
    val spec: OrchidSpec,
    val grace: Float,
    val stiff: Boolean,
)

/** 事件封闭集合：设叶宽 / 设墨润 / 复位；钳制、板滞与幂等规则收口在 [InkorchidHost]。 */
sealed interface InkorchidEvent {

    /** 设叶宽（毫米）；越界钳到 [2,20]，计 clamped（判据①）。 */
    data class SetLeaf(val w: Float) : InkorchidEvent

    /** 设墨润 [0,1]；越界钳到 [0,1]，计 clamped（判据②）。 */
    data class SetMoisture(val m: Float) : InkorchidEvent

    /** 复位到未设叶宽态；累计统计不清零。 */
    data object Reset : InkorchidEvent
}

/** 本包内收口标记：常规接受 / 叶宽或墨润钳制 / 板滞触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class InkorchidMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 叶宽或墨润越界被钳回。 */
    CLAMPED,

    /** 触发板滞判定（grace < 0.3）。 */
    STIFF,

    /** 连续相同 (leafWidthMm, inkMoisture)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / stiff）/ Empty（未设叶宽）/ Failed。 */
enum class InkorchidStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
