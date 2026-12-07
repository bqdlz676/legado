package io.legado.app.core.host.selvedgeblank

/**
 * 六种兜底注记（selvedgeblank）。
 *
 * 覆盖六类边界输入：空锦幅、零纬密、负经线数、参数全 NaN、极巨（超上限）、
 * 极微（低于下限）。每一类都返回确定对象：安全值回落零值或钳到边界，
 * 禁止 null、禁止抛异常。本模块只做入参兜底注记，不驱动织机与提花四包。
 */

/** 兜底类别码 */
object BlankCode {
    /** 入参正常 */
    const val OK = 0

    /** 空锦幅：门幅为 0 */
    const val EMPTY_CANVAS = 1

    /** 零纬密：纬密为 0 */
    const val ZERO_DENSITY = 2

    /** 负经线数：经线数为负 */
    const val NEGATIVE_WARPS = 3

    /** 参数全 NaN：三个入参都是 NaN */
    const val ALL_NAN = 4

    /** 极巨：任一参数超过上限 */
    const val OVERSIZE = 5

    /** 极微：任一正参数低于下限 */
    const val UNDERFLOW = 6

    /** 单字段脏值：仅某一个字段为 NaN / 无穷，未达到全 NaN */
    const val DIRTY_FIELD = 7
}

/** 门幅上限（cm），与形制模块同一口径 */
const val BLANK_MAX_WIDTH = 1000.0

/** 纬密上限（根/cm） */
const val BLANK_MAX_DENSITY = 500.0

/** 经线数上限 */
const val BLANK_MAX_WARPS = 1_000_000L

/** 极微下限：正参数小于此值视为有效精度下的零，避免亚浮点噪声参与折算 */
const val BLANK_MIN_EPS = 1e-9

/**
 * 兜底结果。
 *
 * @param code 兜底类别，见 [BlankCode]
 * @param message 类别说明
 * @param safeWidth 安全门幅；非法输入回落 0
 * @param safeDensity 安全纬密；非法输入回落 0
 * @param safeWarps 安全经线数；非法输入回落 0
 * @param recovered 是否经过钳制/回落处理；正常入参为 false
 */
data class BlankResult(
    val code: Int,
    val message: String,
    val safeWidth: Double,
    val safeDensity: Double,
    val safeWarps: Long,
    val recovered: Boolean
) {
    /** 安全值是否全部有限非负，供上层断言兜底没有留下脏浮点 */
    fun safeValuesFinite(): Boolean =
        safeWidth.isFinite() && safeDensity.isFinite() &&
            safeWidth >= 0.0 && safeDensity >= 0.0 && safeWarps >= 0L
}

/** 空态结果：全部回落到零值的安全占位 */
val BLANK_EMPTY_RESULT = BlankResult(
    code = BlankCode.OK,
    message = "empty",
    safeWidth = 0.0,
    safeDensity = 0.0,
    safeWarps = 0L,
    recovered = true
)

/** 类别码到中文名的对照，供上层注记展示；未登记码回落未知类别 */
fun blankLabelOf(code: Int): String = when (code) {
    BlankCode.OK -> "正常"
    BlankCode.EMPTY_CANVAS -> "空锦幅"
    BlankCode.ZERO_DENSITY -> "零纬密"
    BlankCode.NEGATIVE_WARPS -> "负经线数"
    BlankCode.ALL_NAN -> "参数全 NaN"
    BlankCode.OVERSIZE -> "极巨"
    BlankCode.UNDERFLOW -> "极微"
    BlankCode.DIRTY_FIELD -> "单字段脏值"
    else -> "未知类别"
}

/** 门幅钳到 [0, 上限]；脏值先回落 0 再钳，保证输出有限非负 */
fun clampWidth(width: Double): Double =
    if (width.isNaN() || width.isInfinite() || width < 0.0) 0.0 else width.coerceAtMost(BLANK_MAX_WIDTH)

/** 纬密钳到 [0, 上限]；脏值先回落 0 */
fun clampDensity(density: Double): Double =
    if (density.isNaN() || density.isInfinite() || density < 0.0) 0.0 else density.coerceAtMost(BLANK_MAX_DENSITY)

/** 经线数钳到 [0, 上限]；负值回落 0 */
fun clampWarps(warps: Long): Long = warps.coerceIn(0L, BLANK_MAX_WARPS)

/** 精度下限说明：低于 1e-9 的正参数视为浮点噪声，按零处理 */
const val BLANK_EPS_NOTE = "低于 1e-9 的正参数视为浮点噪声，按零处理"

/** 六类主兜底固定为六种，供覆盖度断言 */
const val BLANK_SIX_KIND_COUNT = 6

/** 含正常与单脏字段在内的类别码总数，供遍历对照 */
const val BLANK_CODE_COUNT = 8

/** 六类主兜底码列表，供覆盖度遍历与断言 */
val BLANK_SIX_KINDS: List<Int> = listOf(
    BlankCode.EMPTY_CANVAS,
    BlankCode.ZERO_DENSITY,
    BlankCode.NEGATIVE_WARPS,
    BlankCode.ALL_NAN,
    BlankCode.OVERSIZE,
    BlankCode.UNDERFLOW
)
