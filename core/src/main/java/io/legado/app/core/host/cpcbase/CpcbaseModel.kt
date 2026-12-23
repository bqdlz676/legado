package io.legado.app.core.host.cpcbase

/**
 * 根据地多边形度量模型（纯 JVM 纯数据，全程整数；不持有 UI / 平台类型，不引用其他 host 包）。
 *
 * 数据回源：base_areas.json 的 areas[] 条目，轮廓取 `polygon`（等价于
 * `geometry.coordinates` 的 Polygon 环），纪年取 `year`，层级取 `tier`；源坐标为
 * 经纬度浮点，本层入参一律是上游栅格化后的整数像素坐标对，不读 JSON、不引 java.time。
 */

/**
 * 多边形度量输入。
 *
 * @property xs 顶点横坐标整数表，与 [ys] 等长成对。
 * @property ys 顶点纵坐标整数表，与 [xs] 等长成对。
 * @property scalePermille 缩放千分比（0..1000）；越界判非法。
 * @property nowMs 调用方下发的时刻戳（毫秒），本包不取系统钟。
 */
data class BasePolygon(
    val xs: List<Int>,
    val ys: List<Int>,
    val scalePermille: Int,
    val nowMs: Long,
)

/**
 * 多边形度量快照（不可变，外部只读）。
 *
 * @property pointCount 顶点个数。
 * @property minX 包围盒左界；@property minY 包围盒上界。
 * @property maxX 包围盒右界；@property maxY 包围盒下界。
 * @property area2 鞋带公式两倍面积（Long 防溢出，未折半）。
 * @property area 近似面积 = area2 / 2（整数除法）。
 * @property scaledArea 缩放后面积 = area · scalePermille / 1000（千分比先判 1000 为常量非零）。
 * @property centerX 重心横坐标（整数均值）；@property centerY 重心纵坐标（整数均值）。
 */
data class BaseMeasure(
    val pointCount: Int,
    val minX: Int,
    val minY: Int,
    val maxX: Int,
    val maxY: Int,
    val area2: Long,
    val area: Long,
    val scaledArea: Long,
    val centerX: Int,
    val centerY: Int,
)

/** 事件封闭集合：壳层发动作，度量规则收口在 [CpcbaseHost]。 */
sealed interface CpcbaseEvent {

    /** 按多边形顶点列与缩放千分比度量。 */
    data class Measure(val polygon: BasePolygon) : CpcbaseEvent

    /** 复位：清空度量快照，累计统计不清零。 */
    data object Reset : CpcbaseEvent
}

/** 处置标记：PLAIN 正常；DEGENERATE 退化多边形；EMPTY 空轮廓；INVALID 入参非法。 */
enum class BaseMark {
    PLAIN,
    DEGENERATE,
    EMPTY,
    INVALID,
}

/**
 * 宿主四态（sealed，禁 null 兜底）：
 * [Ready] 正常多边形；[Degraded] 退化多边形（包围盒零边或面积为零）；
 * [Empty] 顶点表为空；[Failed] 两轴不等长 / 顶点不足 / 千分比越界，携带原因码与时刻戳。
 */
sealed interface BaseStage {

    /** 正常多边形，携带不可变快照。 */
    data class Ready(val measure: BaseMeasure) : BaseStage

    /** 退化多边形，携带不可变快照。 */
    data class Degraded(val measure: BaseMeasure) : BaseStage

    /** 空轮廓，无负载。 */
    data object Empty : BaseStage

    /** 非法入参；reason 为原因码，nowMs 为下发时刻戳。 */
    data class Failed(val reason: String, val nowMs: Long) : BaseStage
}
