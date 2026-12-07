package io.legado.app.core.host.lodestoneblank

/**
 * 六种兜底模型：空盘面、零盘径、负圈数、参数全 NaN、极巨（超上限）、
 * 极微（低于下限）六类异常输入，各自返回确定的兜底对象。
 *
 * 口径：兜底路径禁止返回 null、禁止抛异常；每类输入折算到一组安全缺省值，
 * 注记层拿到的对象字段齐全、可直接落档。
 */

/** 兜底入参：三个量都用 Double 承载，圈数与刻度数也允许 NaN，
 *  以便“参数全 NaN”一类在同一模型内识别。
 *  @param diameterMm 盘径（毫米）；
 *  @param ringCount 圈数；
 *  @param tickCount 刻度数。
 */
data class LodestoneBlankInput(
    val diameterMm: Double,
    val ringCount: Double,
    val tickCount: Double
)

/** 兜底情形：
 *  @param key 情形标识，稳定字符串，供统计与回源分组；
 *  @param label 人读情形名；
 *  @param isFallback 是否属于需要兜底的异常输入。
 */
enum class LodestoneBlankCase(
    val key: String,
    val label: String,
    val isFallback: Boolean
) {
    /** 形制正常：有限且在上下限内，无需兜底。 */
    NORMAL("normal", "形制正常", false),

    /** 空盘面：三个量均为零占位，等同于未录盘面。 */
    EMPTY_DIAL("empty_dial", "空盘面", true),

    /** 零盘径：直径为零，构不成圆面。 */
    ZERO_DIAMETER("zero_diameter", "零盘径", true),

    /** 负圈数：圈数或刻度数为负，均分方向无意义。 */
    NEGATIVE_RINGS("negative_rings", "负圈数", true),

    /** 参数全 NaN：三个量均为非数值，无法进入几何运算。 */
    ALL_NAN("all_nan", "参数全 NaN", true),

    /** 极巨：盘径超过加工上限。 */
    OVERSIZE("oversize", "极巨超上限", true),

    /** 极微：盘径低于可加工下限。 */
    UNDERSIZE("undersize", "极微低于下限", true);

    companion object {
        /** 按标识取情形；未知名回落正常件，避免调用方拿到 null。 */
        fun byKey(key: String): LodestoneBlankCase {
            return values().firstOrNull { it.key == key } ?: NORMAL
        }
    }
}

/** 兜底结果：
 *  @param case 命中情形；
 *  @param code 错误码；
 *  @param message 人读说明；
 *  @param handled 是否已被兜底处置（异常件为 true，正常件为 false）；
 *  @param safeDiameterMm 折算后的安全盘径；
 *  @param safeRingCount 折算后的安全圈数；
 *  @param safeTickCount 折算后的安全刻度数；
 *  @param rawDiameter 原始盘径；
 *  @param rawRingCount 原始圈数；
 *  @param rawTickCount 原始刻度数。
 */
data class LodestoneBlankFallback(
    val case: LodestoneBlankCase,
    val code: Int,
    val message: String,
    val handled: Boolean,
    val safeDiameterMm: Double,
    val safeRingCount: Double,
    val safeTickCount: Double,
    val rawDiameter: Double,
    val rawRingCount: Double,
    val rawTickCount: Double
) {
    /** 安全值是否齐全：安全盘径为正、两项计数为正，供测试层兜底校验。 */
    fun safeValuesValid(): Boolean {
        return safeDiameterMm > 0.0 && safeRingCount > 0.0 && safeTickCount > 0.0
    }
}

/** 错误码：0 为正常，其余对应一类兜底情形。 */
enum class LodestoneBlankCode(val code: Int, val reason: String) {
    /** 形制正常，未触发兜底。 */
    OK(0, "形制正常"),

    /** 空盘面兜底。 */
    ERR_EMPTY_DIAL(1, "空盘面"),

    /** 零盘径兜底。 */
    ERR_ZERO_DIAMETER(2, "零盘径"),

    /** 负圈数兜底。 */
    ERR_NEGATIVE_RINGS(3, "负圈数"),

    /** 参数全 NaN 兜底。 */
    ERR_ALL_NAN(4, "参数全 NaN"),

    /** 极巨件兜底。 */
    ERR_OVERSIZE(5, "极巨超上限"),

    /** 极微件兜底。 */
    ERR_UNDERSIZE(6, "极微低于下限"),

    /** 内部兜底：理论上不应到达。 */
    ERR_INTERNAL(7, "内部兜底，不应到达");

    companion object {
        fun fromCode(code: Int): LodestoneBlankCode {
            return values().firstOrNull { it.code == code } ?: ERR_INTERNAL
        }
    }
}

/** 兜底常量：安全缺省值与上下限写死在此处。 */
object LodestoneBlankConstants {
    /** 缺省安全盘径（毫米）：常规手持罗盘量级。 */
    const val SAFE_DIAMETER_MM: Double = 30.0

    /** 缺省安全圈数。 */
    const val SAFE_RING_COUNT: Double = 4.0

    /** 缺省安全刻度数。 */
    const val SAFE_TICK_COUNT: Double = 72.0

    /** 盘径加工下限（毫米）。 */
    const val MIN_DIAMETER_MM: Double = 1.0e-6

    /** 盘径加工上限（毫米）。 */
    const val MAX_DIAMETER_MM: Double = 10000.0
}
