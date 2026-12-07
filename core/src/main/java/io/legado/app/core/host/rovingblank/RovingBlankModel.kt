package io.legado.app.core.host.rovingblank

/**
 * 六种兜底注记模型（rovingblank）。
 *
 * 口径：空锭杆、零锭径、负转速、参数全 NaN、极巨、极微六类异常输入，
 * 各自返回确定对象；全程不返回 null、不抛异常。安全默认值取工艺中段，
 * 供上游在缺参时先稳住流程，再回查原始记录。
 */

/** 六类兜底成因，外加一条正常态作为对照。 */
enum class BlankCategory(val label: String) {
    EMPTY_SPINDLE("空锭杆"),
    ZERO_DIAMETER("零锭径"),
    NEG_SPEED("负转速"),
    ALL_NAN("参数全 NaN"),
    OVERSIZE("极巨超限"),
    UNDERSIZE("极微不足"),
    NORMAL("参数正常")
}

/**
 * 兜底结果对象。
 *
 * @param category 命中的兜底成因。
 * @param code 状态码，便于日志与统计按码归类。
 * @param safeLengthM 兜底采用的安全锭长（米）。
 * @param safeDiameterMm 兜底采用的安全锭径（毫米）。
 * @param safeRpm 兜底采用的安全转速（转/分）。
 * @param note 中文处置说明，写清本类异常为什么这样兜底。
 */
data class BlankFallback(
    val category: BlankCategory,
    val code: String,
    val safeLengthM: Double,
    val safeDiameterMm: Double,
    val safeRpm: Double,
    val note: String
)

/** 兜底判定复用的边界常量，与锭杆形制包各自独立，避免跨包反向依赖。 */
object BlankConst {

    /** 锭长下限（米）。 */
    const val LENGTH_MIN_M = 0.05

    /** 锭长上限（米）。 */
    const val LENGTH_MAX_M = 2.0

    /** 锭径下限（毫米）。 */
    const val DIAMETER_MIN_MM = 1.0

    /** 锭径上限（毫米）。 */
    const val DIAMETER_MAX_MM = 60.0

    /** 转速下限（转/分）。 */
    const val SPEED_MIN_RPM = 100.0

    /** 转速上限（转/分）。 */
    const val SPEED_MAX_RPM = 12000.0

    /** 安全兜底锭长：取工艺中段，避免偏向任一极端。 */
    const val SAFE_LENGTH_M = 0.8

    /** 安全兜底锭径：取工艺中段。 */
    const val SAFE_DIAMETER_MM = 12.0

    /** 安全兜底转速：取工艺中段。 */
    const val SAFE_RPM = 4000.0
}
