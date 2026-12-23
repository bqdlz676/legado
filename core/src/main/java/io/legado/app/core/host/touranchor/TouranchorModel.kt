package io.legado.app.core.host.touranchor

/**
 * 锚定目标矩形（纯整数像素坐标，左上原点，y 向下）。
 *
 * 为什么坐标与尺寸全用 Int：锚点几何只参与布局计算；整数口径避免
 * 半像素缝，边界断言可逐字比对。
 */
data class TouranchorRect(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

/** 气泡择位方向：上 / 下 / 左 / 右；四向都放不下记 Degraded 居中。 */
enum class TouranchorPlacement {

    Top,
    Bottom,
    Left,
    Right,
    Degraded,
}

/**
 * 气泡锚点只读快照。
 *
 * @param target 钳位后的锚定目标；尚未收到帧为 null
 * @param screenW 屏宽（像素）
 * @param screenH 屏高（像素）
 * @param bubbleW 气泡宽（像素）
 * @param bubbleH 气泡高（像素）
 * @param placement 择位方向
 * @param bubbleX 气泡左上 x 坐标
 * @param bubbleY 气泡左上 y 坐标
 * @param arrowX 箭头相对气泡左上的 x 偏移
 * @param arrowY 箭头相对气泡左上的 y 偏移
 * @param degraded 是否四向放不下而退化为居中
 */
data class TouranchorState(
    val target: TouranchorRect?,
    val screenW: Int,
    val screenH: Int,
    val bubbleW: Int,
    val bubbleH: Int,
    val placement: TouranchorPlacement,
    val bubbleX: Int,
    val bubbleY: Int,
    val arrowX: Int,
    val arrowY: Int,
    val degraded: Boolean,
)

/**
 * 气泡锚点状态机输入事件封闭集合。
 *
 * 视觉层只把帧信息翻译成这些事件；择位与箭头偏移口径全部收口在
 * [TouranchorHost]，外部不得就地改快照。
 */
sealed interface TouranchorEvent {

    /** 新一帧：目标矩形、气泡尺寸与屏尺寸；越界字段由 Host 钳制或驳回。 */
    data class Frame(
        val target: TouranchorRect,
        val bubbleW: Int,
        val bubbleH: Int,
        val screenW: Int,
        val screenH: Int,
    ) : TouranchorEvent

    /** 复位：回到尚未收到帧的初始态；累计统计不清零。 */
    data object Reset : TouranchorEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class TouranchorMark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class TouranchorStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
