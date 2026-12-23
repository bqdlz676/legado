package io.legado.app.core.host.inkgrain

/**
 * 墨纹粒纯数据模型（为什么这样做：把墨量与纸纹密度收口成不可变快照，颗粒粗细与
 * 晕散判定由 Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，
 * 本包与 core/host 其他子包互不 import）。
 */

/**
 * 墨纹粒规格（不可变，外部只读）。
 *
 * @property inkLoad 墨量，钳到 [0,1]，越界计 clamped（判据①）。
 * @property paperGrain 纸纹密度，钳到 [0,1]，越界计 clamped（判据②）。
 */
data class GrainSpec(
    val inkLoad: Float,
    val paperGrain: Float,
)

/**
 * 墨纹粒状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨量与纸纹密度；未设墨量时为 Empty（判据⑥）。
 * @property grainSize 颗粒粗细 = 1 + 墨量×2.5 + 纸纹×1.5，钳到 [1,5]（判据③）。
 * @property blooming 是否晕散；墨量 >0.85 且纸纹 >0.6 时为 true（判据④）。
 */
data class GrainState(
    val spec: GrainSpec,
    val grainSize: Float,
    val blooming: Boolean,
)

/** 事件封闭集合：设墨量 / 设纸纹 / 复位；钳制、晕散与幂等规则收口在 [InkgrainHost]。 */
sealed interface InkgrainEvent {

    /** 设墨量；越界钳到 [0,1]，计 clamped（判据①）。 */
    data class SetInk(val v: Float) : InkgrainEvent

    /** 设纸纹密度；越界钳到 [0,1]，计 clamped（判据②）。 */
    data class SetPaper(val v: Float) : InkgrainEvent

    /** 复位到未设墨量态；累计统计不清零。 */
    data object Reset : InkgrainEvent
}

/** 本包内收口标记：常规接受 / 墨量或纸纹钳制 / 晕散触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class InkgrainMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 墨量或纸纹越界被钳回。 */
    CLAMPED,

    /** 触发晕散判定（墨量 >0.85 且纸纹 >0.6）。 */
    BLOOMING,

    /** 连续相同 (inkLoad, paperGrain)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / blooming）/ Empty（未设墨量）/ Failed。 */
enum class InkgrainStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
