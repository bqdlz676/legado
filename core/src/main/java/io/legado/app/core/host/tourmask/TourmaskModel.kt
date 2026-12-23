package io.legado.app.core.host.tourmask

/**
 * 挖孔目标矩形（纯整数像素坐标，左上原点，y 向下）。
 *
 * 为什么坐标与尺寸全用 Int：遮罩几何只参与布局计算，不做渲染；整数口径
 * 避免浮点在四舍五入处产生半像素缝，边界断言也可逐字比对。
 */
data class TourmaskRect(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

/**
 * 一块遮罩带矩形；宽或高为 0 表示该方向不需要遮罩（贴边或整屏挖孔）。
 *
 * @param x 带左上 x 坐标
 * @param y 带左上 y 坐标
 * @param width 带宽度；0 表示竖方向无遮罩
 * @param height 带高度；0 表示横方向无遮罩
 */
data class TourmaskBand(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

/**
 * 遮罩挖孔只读快照：钳位后的目标、上下左右四块遮罩带与挖孔圆角半径。
 *
 * @param screenW 屏宽（像素）
 * @param screenH 屏高（像素）
 * @param target 钳位后的挖孔目标；尚未收到帧为 null
 * @param top 目标上方横带
 * @param bottom 目标下方横带
 * @param left 目标左侧竖带
 * @param right 目标右侧竖带
 * @param cornerRadius 挖孔圆角半径（像素，整数）
 * @param clamped 目标是否被屏边界钳位过
 */
data class TourmaskState(
    val screenW: Int,
    val screenH: Int,
    val target: TourmaskRect?,
    val top: TourmaskBand,
    val bottom: TourmaskBand,
    val left: TourmaskBand,
    val right: TourmaskBand,
    val cornerRadius: Int,
    val clamped: Boolean,
)

/**
 * 遮罩状态机输入事件封闭集合。
 *
 * 视觉层只把帧信息翻译成这些事件；钳位与分带口径全部收口在
 * [TourmaskHost]，外部不得就地改快照。
 */
sealed interface TourmaskEvent {

    /** 新一帧：目标矩形与屏尺寸；越界字段由 Host 钳制或驳回。 */
    data class Frame(
        val target: TourmaskRect,
        val screenW: Int,
        val screenH: Int,
    ) : TourmaskEvent

    /** 复位：回到尚未收到帧的初始态；累计统计不清零。 */
    data object Reset : TourmaskEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class TourmaskMark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class TourmaskStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
