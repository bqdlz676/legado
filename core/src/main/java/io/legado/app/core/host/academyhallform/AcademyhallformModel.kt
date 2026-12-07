// 文件：AcademyhallformModel.kt
// 职责：讲堂形制的原始输入模型与口径常量；只承载尺寸与座席，不做推算、不触平台。
// 为什么单列模型：Host 只负责判定与派生，Stats 只负责结果落盘，三层互不越界，便于逐口径验收。
package io.legado.app.core.host.academyhallform

/**
 * 讲堂形制原始输入。
 * 为什么面阔进深用 Double：古制尺丈换算为米后仍有小数，取整会把小讲堂的单席面积算偏；
 * 适用条件：数值应为本真有限数，越界与 NaN 由 Host 统一判定并回错误码，模型本身不抛异常。
 */
data class AcademyhallformModel(
    val width: Double,        // 面阔：左檐至右檐的水平宽度，单位米
    val depth: Double,         // 进深：前檐讲台至后檐墙的纵深长度，单位米
    val seats: Int,           // 既定座席数：讲堂内已排布的听众席位
    val aisleRatio: Double     // 通道占比：讲台、甬道扣除后用于布席的面积折减系数
) {
    // 便捷构造：调用方不关心通道折减时，直接取书院常制一成五，避免每处都传第四个参数
    constructor(width: Double, depth: Double, seats: Int) : this(
        width, depth, seats, DEFAULT_AISLE_RATIO
    )

    // 座席是否非负：负数属讹录，0 属合法空席情形，除零问题由 Host 另行兜底，不在模型层否决
    val seatNonNegative: Boolean get() = seats >= 0

    // 面阔进深是否为有限数：NaN 与 ±Infinity 一律视为非法几何量，不允许进入面积推算
    val dimensionFinite: Boolean get() = width.isFinite() && depth.isFinite()

    // 通道占比是否落在 0 到 1：小于 0 等于倒加面积，大于 1 等于扣光布席面积，都不成立
    val aisleRatioValid: Boolean get() = aisleRatio in 0.0..1.0

    // 面阔单项校验：有限数且落在最小最大边长之间；单列出来便于 Host 分码位回错误
    fun widthValid(): Boolean =
        width.isFinite() && width >= MIN_DIMENSION && width <= MAX_DIMENSION

    // 进深单项校验：口径同面阔；进深同时决定视线距离，越界时不允许进入开方
    fun depthValid(): Boolean =
        depth.isFinite() && depth >= MIN_DIMENSION && depth <= MAX_DIMENSION

    // 座席单项校验：非负且不超单体上限；与空席判定分开，空席另走除零兜底码
    fun seatsValid(): Boolean = seats in 0..MAX_SEATS

    // 座席是否大于零：单席面积推算的前提，空席场景在 Host 单独兜底
    fun seatsPositive(): Boolean = seats > 0

    companion object {
        // 最小边长：低于此值视为无法成屋的残址；适用地面建筑口径，不含地穴、廊庑与复道
        const val MIN_DIMENSION = 0.5

        // 最大边长：超过此值视为记录讹误；设上限是为防止极巨输入撑爆后续除法与开方
        const val MAX_DIMENSION = 500.0

        // 最大座席数：单体讲堂可容上限，超出按讹录处理，避免把丛书册数误填为席数
        const val MAX_SEATS = 5000

        // 标准单席面积：每人一席的布席定额，单位平方米，参照听讲间距常制，用于容量反推
        const val STANDARD_SEAT_AREA = 1.2

        // 默认通道占比：扣除讲台与纵横甬道后的可用面积折减，一成五为书院讲堂常制
        const val DEFAULT_AISLE_RATIO = 0.15

        // 讲台面积占比：前檐讲台约占讲堂占地一成，用于估排讲台与布席的面积分界
        const val PODIUM_RATIO = 0.10

        // 标准排距：前后两排席之间的纵深，单位米，用于排数估算
        const val STANDARD_ROW_DEPTH = 0.9

        // 标准席宽：同排两席中心间距，单位米，用于每排席数估算
        const val STANDARD_SEAT_WIDTH = 0.8

        // 近听区上限：末排距台不超此值者列近听区，听讲无需借助传声
        const val NEAR_ZONE_LIMIT = 8.0

        // 中听区上限：近听区之外、不超此值者列中听区，再远为远听区
        const val MIDDLE_ZONE_LIMIT = 15.0

        // 宽松阈值：单席面积达到定额一倍以上为宽松，尚有加席余地
        const val LOOSE_RATIO = 1.0

        // 合制阈值：达到定额八成以上为合制，间距不局促
        const val FIT_RATIO = 0.8

        // 拥挤阈值：达到定额六成以上为拥挤，低于此值为逼仄，需减员或扩堂
        const val CROWD_RATIO = 0.6
    }
}

/**
 * 形制判定错误码。
 * 为什么用整型码而不是抛异常：上层需按码分别回注记文案，批量入库时禁止因一条讹录打断整批；
 * 适用条件：所有越界情形都收束到下列码位，Host 不另造散抛异常。
 */
object AcademyhallformIssue {
    const val OK = 0                  // 全部口径通过，结果可直接采用
    const val WIDTH_OUT_OF_RANGE = 1 // 面阔越界：小于最小边长、大于最大边长或非有限数
    const val DEPTH_OUT_OF_RANGE = 2  // 进深越界，口径同面阔
    const val SEATS_OUT_OF_RANGE = 3  // 座席数为负或超最大座席上限
    const val AISLE_RATIO_INVALID = 4  // 通道占比不在 0 到 1 之间
    const val ZERO_SEATS = 5          // 座席为 0：单席面积与容量推算会除零，走兜底不除
}
