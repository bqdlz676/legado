package io.legado.app.core.host.ringarc

/**
 * 阅读进度圆弧端点模型：纯 JVM 纯数据，本包独立声明记录、快照、事件与四态，
 * 不引用其他 host 包（siblingFree）。角度与坐标一律整数，浮点只允许出现在内部三角表填充。
 */

/**
 * 圆弧输入规格。
 *
 * @property progressMilli 进度千分比，合法域 [0, 1000]；越界由宿主夹紧。
 * @property radius 圆弧半径（整数像素）；<=0 视为退化环，落 Empty。
 * @property centerX 圆心横坐标（整数像素）。
 * @property centerY 圆心纵坐标（整数像素）。
 */
data class ArcSpec(
    val progressMilli: Int,
    val radius: Int,
    val centerX: Int,
    val centerY: Int,
)

/**
 * 圆弧上的一个端点。
 *
 * @property angleDeg 角位（度，归一化到 [0, 359]）。
 * @property x 端点横坐标（整数像素）。
 * @property y 端点纵坐标（整数像素）。
 */
data class ArcPoint(
    val angleDeg: Int,
    val x: Int,
    val y: Int,
)

/**
 * 圆弧快照：起止端点、扫过角度与是否整圆。
 *
 * @property start 起点（环顶 -90° 方位）。
 * @property end 终点。
 * @property sweepDegrees 本次扫过角度（度，整数，钳在 [0, 360]）。
 * @property fullCircle 进度达到满值，终点与起点重合且扫满 360°。
 */
data class ArcState(
    val start: ArcPoint,
    val end: ArcPoint,
    val sweepDegrees: Int,
    val fullCircle: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [RingarcHost]。 */
sealed interface RingarcEvent {

    /** 给出进度千分比、半径与圆心；越界进度夹紧，非正半径落 Empty。 */
    data class SetSpec(
        val progressMilli: Int,
        val radius: Int,
        val centerX: Int,
        val centerY: Int,
    ) : RingarcEvent

    /** 复位：清空当前圆弧（累计统计不清零）。 */
    data object Reset : RingarcEvent

    /** 数据源报缺 / 报错，携带原因；落 Failed。 */
    data class DataMissing(val reason: String) : RingarcEvent
}

/**
 * 本包内收口标记：
 * [PLAIN] 常规；[CLAMPED] 进度越界被夹紧；[INVALID] 非法输入被拒；
 * [EMPTY_RADIUS] 半径非正，环退化。
 */
enum class RingarcMark {
    PLAIN,
    CLAMPED,
    INVALID,
    EMPTY_RADIUS,
}

/**
 * 宿主显式四态：
 * [Ready] 常规可绘；[Degraded] 输入越界已夹紧，仍可绘；
 * [Empty] 半径退化或尚未给规格；[Failed] 数据源报错，携带原因。
 */
sealed interface RingarcStage {

    data object Ready : RingarcStage

    data object Degraded : RingarcStage

    data object Empty : RingarcStage

    data object Failed : RingarcStage
}
