package io.legado.app.core.host.foldgeo

/**
 * 纸张一角翻折 · 纯几何模型（为什么这样做：把折角三角形顶点与剩余可见区域收口成不可变整数快照；
 * 适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 */

/** 页面整数坐标点（原点取左上，x 向右，y 向下；单位 px，全整数不取浮点）。 */
data class GeoPoint(val x: Int, val y: Int)

/**
 * 折角直角三角形三顶点。
 * A 为原页角，B 沿上边向右，C 沿左边向下；折起区域即 △ABC。
 */
data class GeoTriangle(val a: GeoPoint, val b: GeoPoint, val c: GeoPoint)

/**
 * 几何结果快照（不可变，外部只读）。
 *
 * @property pageW 页面宽 px；@property pageH 页面高 px；@property side 折角边长 px。
 * @property triangle 折角三角形三顶点；@property visibleW 剩余可见区宽；@property visibleH 剩余可见区高。
 * @property coversText 折面是否遮到首行文字（边长达到遮字阈值且可见区仍非空）。
 */
data class GeoResult(
    val pageW: Int,
    val pageH: Int,
    val side: Int,
    val triangle: GeoTriangle,
    val visibleW: Int,
    val visibleH: Int,
    val coversText: Boolean,
)

/** 事件封闭集合：页面规格 / 折角边长 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface FoldgeoEvent {

    /** 携入页面宽高；nowMs 为接线侧时间戳，仅打点不参与几何判定。 */
    data class SetPage(val w: Int, val h: Int, val nowMs: Long) : FoldgeoEvent

    /** 设折角边长；越界夹紧到 min(pageW, pageH)。 */
    data class SetSide(val side: Int, val nowMs: Long) : FoldgeoEvent

    /** 复位到无页面态；累计统计不清零。 */
    data object Reset : FoldgeoEvent
}

/** 本包内收口标记：常规 / 越界夹紧 / 空态拒入 / 幂等 / 非法输入 / 复位。 */
enum class FoldgeoMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 边长超出页面短边被夹紧。 */
    CLAMPED,

    /** 无页面信息，动作落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同边长，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready / Degraded（夹紧降级）/ Empty（无页面）/ Failed（非法输入）。 */
enum class FoldgeoStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
