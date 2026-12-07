package io.legado.app.core.host.ribbonmark

/**
 * 书签丝带规格纯数据模型（为什么这样做：把书签位置、页高与丝带折角收口成不可变整数快照；
 * 适用条件：纯 JVM 几何层，只做整数坐标与钳位，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/** 整数坐标点；不用浮点，几何换算全程整除。 */
data class IntPoint(val x: Int, val y: Int)

/** 丝带矩形（局部坐标：x=0 贴右缘，向右为宽；y 自页顶向下）。 */
data class RibbonRect(val x: Int, val y: Int, val w: Int, val h: Int)

/** 折角三角三顶点，顺序为左底、右底、右尖。 */
data class RibbonTriangle(val a: IntPoint, val b: IntPoint, val c: IntPoint)

/**
 * 书签丝带规格（不可变，外部只读）。
 *
 * @property posY 书签在页上的纵向位置（px），钳到 [0, pageH]（判据②）。
 * @property pageH 页高（px），必须 > 0，否则进 Failed（判据①）。
 * @property ribbonW 丝带宽（px），钳到 [1, 48]。
 * @property ribbonLen 丝带下垂长度（px），钳到 [1, 320]，底端被页底截断（判据③）。
 * @property fold 折角直角边长度（px），钳到 [1, 32]，不超过丝带可见高（判据④）。
 */
data class RibbonmarkSpec(
    val posY: Int,
    val pageH: Int,
    val ribbonW: Int,
    val ribbonLen: Int,
    val fold: Int,
)

/**
 * 丝带几何快照（不可变，外部只读）。
 *
 * @property spec 归一后的规格；未到达书签时为 Empty（判据⑥）。
 * @property rect 丝带矩形；h = min(ribbonLen, pageH - posY)（判据③）。
 * @property triangle 折角三角顶点（判据④）。
 * @property clamped 本次是否发生过位置或尺寸钳位。
 */
data class RibbonmarkState(
    val spec: RibbonmarkSpec,
    val rect: RibbonRect,
    val triangle: RibbonTriangle,
    val clamped: Boolean,
)

/** 事件封闭集合：到达书签 / 调丝带尺寸 / 复位；钳位、回落与幂等规则收口在 [RibbonmarkHost]。 */
sealed interface RibbonmarkEvent {

    /** 书签落到某页：posY 为书签纵向位置，pageH 为页高，nowMs 为注入时间戳（不读系统钟）。 */
    data class Arrive(val posY: Int, val pageH: Int, val nowMs: Long) : RibbonmarkEvent

    /** 调丝带宽 / 下垂长 / 折角边；未到达书签时被挡回。 */
    data class Tune(val ribbonW: Int, val ribbonLen: Int, val fold: Int, val nowMs: Long) : RibbonmarkEvent

    /** 复位到未到达态；累计统计不清零。 */
    data object Reset : RibbonmarkEvent
}

/** 本包内收口标记：常规接受 / 位置或尺寸钳制 / 尺寸非法回落 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class RibbonmarkMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 位置或尺寸越界被钳回。 */
    CLAMPED,

    /** 尺寸为负或为零，回落下限。 */
    INVALID,

    /** 归一后规格完全相同，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 页高非正等非法输入，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / invalid）/ Empty（未到达书签）/ Failed。 */
enum class RibbonmarkStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
