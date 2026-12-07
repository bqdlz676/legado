package io.legado.app.core.host.tilebreakblank

import kotlin.math.floor

/**
 * 六种兜底工况（瓦作—坏输入兜底）的数据模型。
 *
 * 设计前提：界面与排程链路不允许遇到空态或坏数据就崩。本层把六类典型坏输入
 * 各自归到确定工况，钳制到安全区间后出量；结果对象字段永不为 null，全程不抛异常。
 */

/** 六类兜底工况加一条正常工况。 */
enum class BlankCase {
    /** 空屋面：长或宽缺失、为零或为负。 */
    EMPTY_ROOF,

    /** 零坡角：平屋面，坡面斜长等于水平宽。 */
    ZERO_ANGLE,

    /** 负瓦垄距：垄距方向填反或符号录错。 */
    NEGATIVE_PITCH,

    /** 参数全 NaN：四个入参都没填成数值。 */
    ALL_NAN,

    /** 极巨：尺寸或坡角超工程上限。 */
    OVERSIZE,

    /** 极微：正数但低于工程下限，接近录入单位错误。 */
    TINY,

    /** 正常输入，未触发兜底。 */
    NORMAL
}

/** 兜底结果错误码：NORMAL 对应 OK，其余按工况给码，便于统计与回显。 */
enum class TilebreakErr {
    OK,
    ERR_EMPTY,
    ERR_ZERO_ANGLE,
    ERR_NEGATIVE_PITCH,
    ERR_NAN,
    ERR_OVERSIZE,
    ERR_TINY
}

/** 兜底入参，口径与屋面形制一致。 */
data class TilebreakInput(
    val lengthM: Double,
    val widthM: Double,
    val angleDeg: Double,
    val pitchM: Double
)

/**
 * 兜底结果。
 * @param case 命中的工况
 * @param err 错误码
 * @param lengthM 钳制后的屋面长（米）
 * @param widthM 钳制后的屋面宽（米）
 * @param angleDeg 钳制后的坡角（度）
 * @param pitchM 钳制后的瓦垄距（米）
 * @param ridgeCount 兜底垄数（道）
 * @param coverAreaM2 兜底覆瓦面积（平方米）
 * @param recovered 是否经过钳制恢复出量；false 表示按空态/原样出量
 * @param message 工况说明与钳制动作
 */
data class TilebreakResult(
    val case: BlankCase,
    val err: TilebreakErr,
    val lengthM: Double,
    val widthM: Double,
    val angleDeg: Double,
    val pitchM: Double,
    val ridgeCount: Int,
    val coverAreaM2: Double,
    val recovered: Boolean,
    val message: String
) {
    val isValid: Boolean
        get() = case == BlankCase.NORMAL
}

/** 兜底工艺常量，与屋面形制包取同一组工程边界。 */
object TilebreakConst {
    const val MAX_DIM_M: Double = 1000.0
    const val MIN_DIM_M: Double = 0.01
    const val MIN_PITCH_M: Double = 0.01
    const val MAX_ANGLE_DEG: Double = 89.5

    /** NaN 兜底默认值：空长、空宽、平坡、最小垄距，保证出量链路有确定基数。 */
    const val FALLBACK_LENGTH: Double = 0.0
    const val FALLBACK_WIDTH: Double = 0.0
    const val FALLBACK_ANGLE: Double = 0.0
}

/** 归类与钳制纯函数，Host 与测试共用。 */
object TilebreakGuard {

    /** 四个入参是否全部为 NaN。 */
    fun allNaN(input: TilebreakInput): Boolean =
        input.lengthM.isNaN() && input.widthM.isNaN() &&
            input.angleDeg.isNaN() && input.pitchM.isNaN()

    /** 是否存在任一 NaN；非全 NaN 的缺值也按兜底处理，避免公式拿到 NaN。 */
    fun anyNaN(input: TilebreakInput): Boolean =
        input.lengthM.isNaN() || input.widthM.isNaN() ||
            input.angleDeg.isNaN() || input.pitchM.isNaN()

    /** 垄距为负。 */
    fun negativePitch(input: TilebreakInput): Boolean = input.pitchM < 0.0

    /** 长或宽为空（零或负）。 */
    fun emptyRoof(input: TilebreakInput): Boolean =
        input.lengthM <= 0.0 || input.widthM <= 0.0

    /** 极巨：尺寸超上限或坡角达到上限。 */
    fun oversize(input: TilebreakInput): Boolean =
        input.lengthM > TilebreakConst.MAX_DIM_M ||
            input.widthM > TilebreakConst.MAX_DIM_M ||
            input.angleDeg >= TilebreakConst.MAX_ANGLE_DEG

    /** 极微：正数但低于下限。 */
    fun tiny(input: TilebreakInput): Boolean =
        (input.lengthM in 0.0..TilebreakConst.MIN_DIM_M) ||
            (input.widthM in 0.0..TilebreakConst.MIN_DIM_M) ||
            (input.pitchM in 0.0..TilebreakConst.MIN_PITCH_M)

    /** 钳制到 [下限, 上限]；NaN 先落到 0，再走区间钳制。 */
    fun clampDim(value: Double): Double {
        if (value.isNaN()) return 0.0
        return value.coerceIn(TilebreakConst.MIN_DIM_M, TilebreakConst.MAX_DIM_M)
    }

    /** 垄距钳制到下限以上；负值由调用方先归类，这里只保下限。 */
    fun clampPitch(value: Double): Double {
        if (value.isNaN()) return TilebreakConst.MIN_PITCH_M
        return value.coerceAtLeast(TilebreakConst.MIN_PITCH_M)
    }

    /** 坡角钳制到 [0, 上限)；NaN 落 0。 */
    fun clampAngle(value: Double): Double {
        if (value.isNaN()) return 0.0
        return value.coerceIn(0.0, TilebreakConst.MAX_ANGLE_DEG - 0.001)
    }

    /** 兜底垄数：坡宽除以垄距取整加一；垄距已钳制，不会除零。 */
    fun ridgeCount(widthM: Double, pitchM: Double): Int {
        if (widthM <= 0.0 || pitchM <= 0.0) return 0
        return floor(widthM / pitchM).toInt() + 1
    }
}
