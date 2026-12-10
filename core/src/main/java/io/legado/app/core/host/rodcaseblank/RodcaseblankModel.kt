package io.legado.app.core.host.rodcaseblank

/**
 * 六种兜底包：空筹、零筹径、负位数、参数全 NaN、极巨（超上限）、极微（低于下限）
 * 六种输入各返回确定对象；禁止 null、禁止抛异常，兜底值全部取自固定常量。
 */

/** 兜底类别：与六种异常输入一一对应，code 用于台账归类。 */
enum class BlankKind(val code: Int, val label: String) {
    EMPTY_RODS(0, "空筹"),
    ZERO_DIAMETER(1, "零筹径"),
    NEG_DIGITS(2, "负位数"),
    ALL_NAN(3, "参数全 NaN"),
    OVERFLOW(4, "极巨超上限"),
    UNDERFLOW(5, "极微低于下限"),
    NORMAL(6, "正常入参");

    companion object {
        /** 按码反查；未知码回正常，保证确定枚举。 */
        fun byCode(code: Int): BlankKind = entries.firstOrNull { it.code == code } ?: NORMAL
    }
}

/** 兜底取值上下限：与形制包同口径，毫米与位数。 */
object BlankLimits {
    const val MIN_LENGTH_MM = 10.0
    const val MAX_LENGTH_MM = 300.0
    const val MIN_DIAMETER_MM = 0.1
    const val MAX_DIAMETER_MM = 10.0
    const val MIN_DIGITS = 1
    const val MAX_DIGITS = 36
}

/** 入参：筹清单、筹径、位数、筹长；任一异常都在主机侧归到对应兜底类别。 */
data class BlankInput(
    val rods: List<Double>,
    val diameterMm: Double,
    val digits: Int,
    val lengthMm: Double
)

/** 兜底默认值快照：下限口径的固定常数，供空态与全 NaN 分支统一取用。 */
data class BlankDefaults(
    val diameterMm: Double,
    val digits: Int,
    val lengthMm: Double
)

/**
 * 出参：类别、折算后的确定数值与兜底注记；deterministic 恒为真，
 * 表示同一输入两次兜底结果逐项相等。
 */
data class BlankResult(
    val kind: BlankKind,
    val code: Int,
    val diameterMm: Double,
    val digits: Int,
    val lengthMm: Double,
    val rodCount: Int,
    val fallbackNote: String,
    val deterministic: Boolean
)
