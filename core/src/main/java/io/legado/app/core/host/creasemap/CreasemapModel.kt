package io.legado.app.core.host.creasemap

/** 折痕画布包：纯 JVM 纯数据，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/**
 * 画布尺寸。
 *
 * @property width 画布宽（像素位，纯整数）。
 * @property height 画布高（像素位，纯整数）。
 */
data class MapCanvas(
    val width: Int,
    val height: Int,
)

/**
 * 单条折痕起止坐标与走向。
 *
 * @property horizontal true 为横向折痕，false 为纵向折痕。
 */
data class CreaseLine(
    val x1: Int,
    val y1: Int,
    val x2: Int,
    val y2: Int,
    val horizontal: Boolean,
)

/**
 * 画布装配结果（全部整数，禁 null）。
 *
 * @property count 实际布下的折痕条数（夹紧后）。
 * @property lines 折痕序列，按序号交替横/竖。
 * @property intersections 横纵折痕交点数 = 横向条数 × 纵向条数。
 */
data class MapResult(
    val width: Int,
    val height: Int,
    val count: Int,
    val lines: List<CreaseLine>,
    val intersections: Int,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [CreasemapHost]。 */
sealed interface MapEvent {
    /** 给定画布宽高与折痕数量布痕；非法入参落 Failed。 */
    data class Layout(
        val width: Int,
        val height: Int,
        val count: Int,
    ) : MapEvent

    /** 复位：清空布痕结果（累计统计不清零）。 */
    data object Reset : MapEvent
}

/** 本包内收口标记：PLAIN 无折痕；HORIZONTAL 末条横向；VERTICAL 末条纵向；SMALL 画布过小；COUNT_CLAMP 条数被夹紧；INVALID 参数非法。 */
enum class MapMark {
    PLAIN,
    HORIZONTAL,
    VERTICAL,
    SMALL,
    COUNT_CLAMP,
    INVALID,
}

/**
 * 宿主显式四态：[Ready] 常规布痕；[Degraded] 发生过夹紧或画布过小；[Empty] 尚未布痕；[Failed] 入参非法。
 */
sealed interface MapStage {

    data object Ready : MapStage

    data object Degraded : MapStage

    data object Empty : MapStage

    data object Failed : MapStage
}
