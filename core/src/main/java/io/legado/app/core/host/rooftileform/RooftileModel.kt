package io.legado.app.core.host.rooftileform

import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ceil
import kotlin.math.toRadians

/**
 * 屋面形制（瓦作—铺瓦阶—覆瓦量）的数据模型。
 *
 * 为什么单独建模型层：Host 只负责校验与计算，Stats 只负责汇总，
 * 输入输出全部用不可变 data class 承载，便于幂等复测与日后序列化扩展。
 */

/** 覆瓦量估算用到的工艺常量，集中在此一处调整。 */
object RooftileConst {

    /**
     * 单片瓦沿坡向的有效步距（米）。
     * 为什么取 0.22：小青瓦“压七露三”，单片外露约 0.15 m，计入搭接后沿坡
     * 有效步距约 0.22 m；此值只做工程量估算，正式下料以瓦厂样本为准。
     */
    const val TILE_EFFECTIVE_LENGTH_M: Double = 0.22

    /** 屋面长宽的工程上限（米），超过视为录入错误，而不是真有这么大的屋面。 */
    const val MAX_DIM_M: Double = 1000.0

    /** 瓦垄距下限（米），小于此值说明垄距单位被误填成了厘米或毫米。 */
    const val MIN_PITCH_M: Double = 0.01

    /** 坡角上限（度）；再陡则余弦趋零、斜长爆炸，且施工上已不属常规坡屋面。 */
    const val MAX_ANGLE_DEG: Double = 89.5

    /** 瓦片下料损耗率：运输破损与施工备损合计上浮三成口径内的 3%。 */
    const val TILE_WASTE_RATE: Double = 0.03

    /** 檐头出挑（米）：垄位沿长向放出挑，防止檐口第一垄露缝倒泛水。 */
    const val RIDGE_OVERHANG_M: Double = 0.05

    /** 平坡分界（度）：低于此角按平屋面口径复核排水坡度，不按陡坡排程。 */
    const val FLAT_LIMIT_DEG: Double = 5.0
}

/**
 * 计算错误码。
 * 为什么用枚举而不是抛异常：口径要求越界返回错误码，调用方按码分流，
 * 计算链路不被异常打断，空态与坏数据也能落到确定对象上。
 */
enum class RooftileErr {
    /** 入参全部有效。 */
    OK,

    /** 屋面长缺失或非正数。 */
    ERR_LENGTH,

    /** 屋面宽（水平投影）缺失或非正数。 */
    ERR_WIDTH,

    /** 坡角缺失、为负或超出常规坡屋面范围。 */
    ERR_ANGLE,

    /** 瓦垄距为负、为零或小于工程下限。 */
    ERR_PITCH,

    /** 任一入参为 NaN（未填数值常以 NaN 进入）。 */
    ERR_NAN,

    /** 任一尺寸超出工程上限，按极巨入参拦截。 */
    ERR_OVERFLOW
}

/**
 * 屋面形制输入。
 * @param lengthM 屋面沿脊方向的长度（米，水平方向）
 * @param widthM 屋面沿坡方向的水平投影宽度（米）
 * @param angleDeg 屋面坡角（度），0 表示平屋面
 * @param pitchM 相邻两道瓦垄的中心间距（米）
 */
data class RooftileFormInput(
    val lengthM: Double,
    val widthM: Double,
    val angleDeg: Double,
    val pitchM: Double
)

/**
 * 覆瓦量计算结果。
 * @param ridgeCount 需瓦垄数（道）
 * @param tilesPerRidge 单垄瓦片数（片，沿坡向）
 * @param totalTiles 净瓦片数（片）
 * @param tilesWithWaste 含损耗下料片数（片）
 * @param slopeLengthM 坡面斜长（米），由水平投影宽与坡角展开得到
 * @param coverAreaM2 覆瓦面积（平方米，坡面展开面积）
 * @param areaPerRidgeM2 单垄平均覆瓦面积（平方米）
 * @param flatRoof 是否落入平坡口径，供排程复核排水
 * @param err 错误码，OK 表示结果可信
 * @param message 人话说明，便于在界面上直接标注问题出处
 */
data class RooftileFormResult(
    val ridgeCount: Int,
    val tilesPerRidge: Int,
    val totalTiles: Int,
    val tilesWithWaste: Int,
    val slopeLengthM: Double,
    val coverAreaM2: Double,
    val areaPerRidgeM2: Double,
    val flatRoof: Boolean,
    val err: RooftileErr,
    val message: String
) {
    /** 结果是否有效，供 Stats 分层汇总时直接判断。 */
    val isValid: Boolean
        get() = err == RooftileErr.OK
}

/** 校验工具函数，Host 与测试共用，避免两套口径漂移。 */
object RooftileGuard {

    /** 任一入参为 NaN 即判缺失；NaN 与任何数比较都为 false，必须先单独拦。 */
    fun hasNaN(input: RooftileFormInput): Boolean =
        input.lengthM.isNaN() || input.widthM.isNaN() ||
            input.angleDeg.isNaN() || input.pitchM.isNaN()

    /** 坡角是否落在常规坡屋面区间：[0, 上限)。 */
    fun angleInRange(angleDeg: Double): Boolean =
        angleDeg >= 0.0 && angleDeg < RooftileConst.MAX_ANGLE_DEG

    /** 由水平投影宽与坡角求坡面斜长；调用方须已保证坡角在区间内，避免除零。 */
    fun slopeLength(widthM: Double, angleDeg: Double): Double {
        val rad = angleDeg.toRadians()
        // 坡角在区间内时余弦恒为正，斜长不会除零或变负
        return widthM / cos(rad)
    }

    /**
     * 瓦垄数：起垄先立一道，之后每过一个垄距再添一道。
     * 为什么用 floor + 1：两端出檐各留半垄缝，垄位按“起点 + 间距”布，
     * 恰为整数倍时两端不再重复加垄，故取整后加一，而不是直接四舍五入。
     */
    fun ridgeCount(widthM: Double, pitchM: Double): Int {
        if (pitchM <= 0.0) return 0
        return floor(widthM / pitchM).toInt() + 1
    }

    /** 单垄瓦片数：沿坡长除以单片有效步距，向上取整，不足一片按一片计。 */
    fun tilesPerRidge(slopeLengthM: Double): Int {
        if (slopeLengthM <= 0.0) return 0
        return ceil(slopeLengthM / RooftileConst.TILE_EFFECTIVE_LENGTH_M).toInt()
    }

    /** 含损耗下料：净用量乘 (1 + 损耗率) 后向上取整，损耗片数只进不出。 */
    fun tilesWithWaste(netTiles: Int): Int {
        if (netTiles <= 0) return 0
        return ceil(netTiles * (1.0 + RooftileConst.TILE_WASTE_RATE)).toInt()
    }

    /** 单垄均摊面积：垄数为 0 时返回 0，避免除零。 */
    fun areaPerRidge(areaM2: Double, ridgeCount: Int): Double {
        if (ridgeCount <= 0 || areaM2 <= 0.0) return 0.0
        return areaM2 / ridgeCount
    }

    /** 平坡判定：低于分界角即按平屋面口径复核，不套用陡坡加固清单。 */
    fun isFlatRoof(angleDeg: Double): Boolean = angleDeg < RooftileConst.FLAT_LIMIT_DEG

    /**
     * 坡角口语标签：供结果消息与列表标注，不参与公式。
     * 分档与铺瓦分阶包口径对齐，避免两处对同一坡角叫出不同难度名。
     */
    fun roofLabel(angleDeg: Double): String = when {
        angleDeg < RooftileConst.FLAT_LIMIT_DEG -> "平坡"
        angleDeg < 15.0 -> "缓坡"
        angleDeg < 30.0 -> "中坡"
        angleDeg < 45.0 -> "陡坡"
        else -> "极陡坡"
    }

    /** 常用垄距区间（米）：低于偏密、高于偏宽，只做录入提示，不改变垄数公式。 */
    const val COMMON_PITCH_MIN: Double = 0.15
    const val COMMON_PITCH_MAX: Double = 0.45

    /** 垄距是否落在常用区间内。 */
    fun pitchIsCommon(pitchM: Double): Boolean =
        pitchM in COMMON_PITCH_MIN..COMMON_PITCH_MAX
}
