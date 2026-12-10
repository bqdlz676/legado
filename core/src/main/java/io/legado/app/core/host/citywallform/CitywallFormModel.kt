package io.legado.app.core.host.citywallform

/**
 * 城垣墙段折线坐标点。
 * 为什么用不可变 data class：折线在总长、转折数、围合度三套口径之间共用同一份坐标，
 * 中途改写会让三套统计口径漂移；Model 只承载数据，合法性校验归 Host 层。
 */
data class CitywallFormPoint(val x: Double, val y: Double)

/**
 * 墙段：起讫两点确定一段直墙。
 * 角度不在 Model 落字段——相邻墙段的夹角由 Host 层按向量推算，
 * 避免角度与坐标两份数据各自维护、出现不一致。
 */
data class CitywallFormSegment(val start: CitywallFormPoint, val end: CitywallFormPoint)

/**
 * 围合度分析结果。
 * @param totalLength 折线总长，各段欧氏距离之和，单位与输入坐标一致
 * @param turnCount 转折数，相邻向量夹角超过阈值的内部节点个数
 * @param closureRatio 围合度，取值 [0,1]：1 为首尾闭合，0 为完全敞开
 * @param segmentCount 有效墙段数，供 Stats 层复核均段长度
 * @param errorCode 错误码：0 成功；1 点数不足；2 坐标含 NaN 或越界；3 全长退化
 */
data class CitywallFormResult(
    val totalLength: Double,
    val turnCount: Int,
    val closureRatio: Double,
    val segmentCount: Int,
    val errorCode: Int
)

/** 坐标合法区间下界：城郭注记只取有限平面坐标，超出即判越界，防止极大值撑爆归一化。 */
const val CITYWALL_FORM_COORD_MIN = -1.0e6

/** 坐标合法区间上界：与下界对称，矩形范围判断在 Host 层一次性完成。 */
const val CITYWALL_FORM_COORD_MAX = 1.0e6

/** 转折角阈值（弧度，约 1 度）：夹角小于该值视为顺势延伸，不计转折。 */
const val CITYWALL_FORM_TURN_EPS = 0.01745

/** 退化长度阈值：总长小于该值视为零长退化线，避免除零与无意义围合度。 */
const val CITYWALL_FORM_DEGEN_EPS = 1.0e-9

/**
 * 折线外接范围。
 * 为什么单独成数据类：城郭形制注记除了总长围合，还需要占地尺度，
 * 四角极值一次取出，避免 Host 层重复遍历点列。
 */
data class CitywallFormExtent(val minX: Double, val maxX: Double, val minY: Double, val maxY: Double)

/** 外接范围东西向跨度：maxX - minX。 */
fun CitywallFormExtent.width(): Double = maxX - minX

/** 外接范围南北向跨度：maxY - minY。 */
fun CitywallFormExtent.height(): Double = maxY - minY
