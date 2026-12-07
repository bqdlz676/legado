package io.legado.app.core.host.gestureedge

/**
 * 边缘手势区判定模型。纯 JVM 纯数据，不持有 MotionEvent / 平台类型；
 * 本包独立声明状态快照与事件封闭集合，不引用其他 host 包。
 *
 * 判定口径：
 * - 左 / 右 / 上 / 下缘各按边缘条带宽度命中；左缘即系统返回区；
 * - 阅读区冲突 = 命中边缘条带，同时落点落在阅读内缩矩形之内；
 * - 坐标越屏不抛异常，记越屏标记；屏宽高 / 边缘宽度非法落非法态。
 */

/**
 * 一次边缘探测的不可变快照（外部只读）。
 *
 * @property inLeftEdge 命中左缘条带。
 * @property inRightEdge 命中右缘条带。
 * @property inTopEdge 命中上缘条带。
 * @property inBottomEdge 命中下缘条带。
 * @property inSystemReturn 命中系统返回区（左缘）。
 * @property readingConflict 与阅读区冲突。
 * @property insideScreen 落点是否在屏内。
 * @property x 探测点横坐标。
 * @property y 探测点纵坐标。
 */
data class EdgeState(
    val inLeftEdge: Boolean,
    val inRightEdge: Boolean,
    val inTopEdge: Boolean,
    val inBottomEdge: Boolean,
    val inSystemReturn: Boolean,
    val readingConflict: Boolean,
    val insideScreen: Boolean,
    val x: Int,
    val y: Int,
)

/** 事件封闭集合：壳层把坐标与屏参换算成事件，迁移规则收口在 [GestureedgeHost]。 */
sealed interface EdgeEvent {
    /** 探测一个落点；坐标 Int 入参。 */
    data class Probe(val x: Int, val y: Int) : EdgeEvent

    /** 配置屏宽高与边缘条带宽度；非法参数落非法态，不抛异常。 */
    data class Configure(
        val screenWidth: Int,
        val screenHeight: Int,
        val edgeWidthPx: Int,
    ) : EdgeEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : EdgeEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class EdgeMark {
    /** 常规接受并改态。 */
    PLAIN,

    /** 命中任一缘条带。 */
    EDGE,

    /** 边缘与阅读区冲突。 */
    CONFLICT,

    /** 落点越出屏范围。 */
    OUT_OF_SCREEN,

    /** 非法入参：屏宽高非正 / 边缘宽度非法。 */
    INVALID,
}

/**
 * 宿主显式状态。
 *
 * - [Ready] 完成过常规探测；
 * - [Degraded] 出现过阅读区冲突；
 * - [Empty] 尚无探测样本；
 * - [Failed] 状态不变量被破坏（非法入参）。
 */
enum class EdgeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
