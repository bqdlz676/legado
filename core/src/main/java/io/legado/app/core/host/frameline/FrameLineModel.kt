package io.legado.app.core.host.frameline

/**
 * 版心压线位模型（为什么这样做：把版心宽高、框内距与内框宽高收口成不可变整数快照；
 * 适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：内框宽 = 版心宽 − 2×内距；内框高 = 版心高 − 2×内距；
 * 左右边距与上下边距均取内距；内距小于阈值即判定需缩版心。
 */

/**
 * 线位结果快照（不可变，外部只读）。
 *
 * @property pageW 版心宽；@property pageH 版心高；@property inset 框内距。
 * @property innerW 内框宽；@property innerH 内框高。
 * @property marginSide 左右边距；@property marginTop 上下边距。
 * @property shrink 是否需缩版心（边距小于阈值）。
 */
data class LineResult(
    val pageW: Int,
    val pageH: Int,
    val inset: Int,
    val innerW: Int,
    val innerH: Int,
    val marginSide: Int,
    val marginTop: Int,
    val shrink: Boolean,
)

/** 事件封闭集合：携入版心尺寸与内距 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface FrameLineEvent {

    /** 携入版心宽 pageW、版心高 pageH 与内距 inset；nowMs 为接线侧时间戳，仅打点不参与判定。 */
    data class SetPage(val pageW: Int, val pageH: Int, val inset: Int, val nowMs: Long) : FrameLineEvent

    /** 复位到无版心态；累计统计不清零。 */
    data object Reset : FrameLineEvent
}

/** 本包内收口标记：常规 / 需缩版心 / 空态拒入 / 幂等 / 非法输入 / 复位。 */
enum class FrameLineMark {

    /** 常规接受，边距达标。 */
    PLAIN,

    /** 内距过窄，转降级建议缩版心。 */
    SHRINK,

    /** 尚无版心信息，动作落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同尺寸，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready（边距达标）/ Degraded（需缩版心）/ Empty（尚无版心）/ Failed（非法输入）。 */
enum class FrameLineStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
