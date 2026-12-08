package io.legado.app.core.host.frameweight

/**
 * 框线压重模型（为什么这样做：把框线粗、压深、边距与立体感收口成不可变整数快照；
 * 适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：立体感 = 压深 × 立体系数 / 框线粗；框线粗为除数，取参前先判零；
 * 框线粗大于边距一半即判定压断；建议粗取边距整除 2。
 */

/**
 * 线重结果快照（不可变，外部只读）。
 *
 * @property stroke 框线粗；@property depth 压深；@property margin 边距。
 * @property stereo 立体感整数近似；@property broken 是否压断。
 * @property suggestedStroke 建议框线粗。
 */
data class WeightResult(
    val stroke: Int,
    val depth: Int,
    val margin: Int,
    val stereo: Int,
    val broken: Boolean,
    val suggestedStroke: Int,
)

/** 事件封闭集合：携入框线粗、压深与边距 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface FrameWeightEvent {

    /** 携入框线粗 stroke、压深 depth 与边距 margin；nowMs 为接线侧时间戳，仅打点不参与判定。 */
    data class SetWeight(val stroke: Int, val depth: Int, val margin: Int, val nowMs: Long) : FrameWeightEvent

    /** 复位到无线重态；累计统计不清零。 */
    data object Reset : FrameWeightEvent
}

/** 本包内收口标记：常规 / 压断 / 空态拒入 / 幂等 / 非法输入 / 复位。 */
enum class FrameWeightMark {

    /** 常规接受，线未压断。 */
    PLAIN,

    /** 框线过粗压断边距，转降级建议收细。 */
    BROKEN,

    /** 尚无线重信息，动作落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同线重，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready（线未压断）/ Degraded（压断）/ Empty（尚无线重）/ Failed（非法输入）。 */
enum class FrameWeightStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
