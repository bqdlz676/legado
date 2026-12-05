package io.legado.app.core.host.mapzoom

/**
 * 地图缩放与视口焦点纯数据模型。
 *
 * 本包解决的问题：把捏合 / 拖拽 / 惯性甩动 / 双击 / 直跳等手势归一成纯 JVM 的缩放状态
 * 快照；档位吸附、焦点钳制、标签显隐规则收口在 Host。不持有 UI / 平台类型，独立声明
 * 自己的事件、标记与状态枚举，不引用其他 host 包（siblingFree）。
 */

/**
 * 缩放视图快照（不可变，外部只读）。
 *
 * @property level 当前缩放级，合法域 [1, 20]。
 * @property focalX 视口焦点横坐标，归一化域 [0, 1]。
 * @property focalY 视口焦点纵坐标，归一化域 [0, 1]。
 * @property dragging 是否处于拖拽中。
 * @property labelVisible 地名标签是否显隐（level >= 5 为显）。
 */
data class ZoomState(
    val level: Float,
    val focalX: Float,
    val focalY: Float,
    val dragging: Boolean,
    val labelVisible: Boolean,
)

/** 事件封闭集合：手势侧发动作，迁移规则收口在 [MapZoomHost]。 */
sealed interface ZoomEvent {
    /** 捏合缩放：scale 为相对当前级的倍率。 */
    data class Pinch(val scale: Float) : ZoomEvent

    /** 拖拽平移：dx / dy 为焦点增量（归一化视口坐标）。 */
    data class Drag(val dx: Float, val dy: Float) : ZoomEvent

    /** 抬手结束：velocity 为甩动速度，决定惯性跨档幅度。 */
    data class End(val velocity: Float) : ZoomEvent

    /** 双击：落到指定视口坐标并向上进一档。 */
    data class DoubleTap(val x: Float, val y: Float) : ZoomEvent

    /** 直跳到指定缩放级。 */
    data class ZoomTo(val level: Float) : ZoomEvent

    /** 复位到未初始化态。 */
    data object Reset : ZoomEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 非法输入 / 结束吸附到档位。 */
enum class ZoomMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 缩放级或焦点越界被钳在合法域内。 */
    CLAMPED,

    /** 非法输入或空态动作，状态不变。 */
    INVALID,

    /** 抬手后吸附到最近档位。 */
    SNAPPED,
}

/** 宿主四态：Ready / Degraded（焦点曾被视口边界钳回）/ Empty（未初始化）/ Failed（携带 reason）。 */
enum class ZoomStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
