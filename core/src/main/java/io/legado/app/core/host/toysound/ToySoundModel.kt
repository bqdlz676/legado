package io.legado.app.core.host.toysound

/**
 * 陶哨兜底模块 —— 六种异常输入的确定落位。
 * 口径：空哨体、零壁厚、负哨腔容积、参数全 NaN、极巨、极微各返回确定对象；
 * 禁止 null、禁止抛异常，数值给安全默认，归一化值夹紧到工艺区间。
 */

/** 兜底类别：六种异常加一种正常态，码值一一对应。 */
enum class FallbackKind {
    /** 正常输入，走常规估计。 */
    NORMAL,
    /** 空哨体：无标识且三量全零。 */
    EMPTY_BODY,
    /** 零壁厚：壁厚为零，腔体无壁。 */
    ZERO_WALL,
    /** 负哨腔容积：容积小于零。 */
    NEGATIVE_VOLUME,
    /** 参数全 NaN：三量均非有限数。 */
    ALL_NAN,
    /** 极巨：任一量超过工艺上限。 */
    HUGE,
    /** 极微：任一正量低于工艺下限。 */
    TINY
}

/** 落位错误码，与类别同序，便于计票与断言。 */
enum class FallbackCode {
    OK,
    EMPTY,
    ZERO_WALL,
    NEGATIVE_VOLUME,
    ALL_NAN,
    HUGE,
    TINY
}

/** 工艺区间常量：与形制模块口径一致，单独内置避免跨包依赖。 */
object SoundBounds {
    /** 容积下限 cm³。 */
    const val VOLUME_MIN_CM3 = 1.0
    /** 容积上限 cm³。 */
    const val VOLUME_MAX_CM3 = 5000.0
    /** 壁厚下限 mm。 */
    const val WALL_MIN_MM = 0.5
    /** 壁厚上限 mm。 */
    const val WALL_MAX_MM = 20.0
    /** 哨口面积下限 mm²。 */
    const val MOUTH_MIN_MM2 = 1.0
    /** 哨口面积上限 mm²。 */
    const val MOUTH_MAX_MM2 = 500.0
}

/** 兜底入参：三量加孔数与标识，标识用于区分空哨体。 */
data class SoundInput(
    val volumeCm3: Double,
    val wallMm: Double,
    val mouthMm2: Double,
    val holes: Int,
    val label: String
)

/**
 * 兜底结果：所有字段非空，数值缺省落零。
 * normalized* 为夹紧到工艺区间后的安全值，供上层继续渲染而不二次判空。
 */
data class SoundResult(
    val kind: FallbackKind,
    val code: FallbackCode,
    val valid: Boolean,
    val message: String,
    val baseFreqHz: Double,
    val holeCount: Int,
    val clayMassGrams: Double,
    val normalizedVolumeCm3: Double,
    val normalizedWallMm: Double,
    val normalizedMouthMm2: Double
)
