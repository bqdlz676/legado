package io.legado.app.core.host.rimbreakblank

/**
 * 六种兜底注记：异常箕身输入的确定对象模型。
 * 口径：空身/零口宽/负帮高/全 NaN/极巨/极微六类，一律返回非空确定结果，不产 null。
 */
enum class FallbackKind {
    // 正常箕身：未命中任何兜底分支。
    NORMAL,

    // 空箕身：没有任何尺寸记录。
    EMPTY_BODY,

    // 零箕口宽：口宽记 0，底篾无法排条。
    ZERO_MOUTH,

    // 负帮高：帮高为负，几何上不成立。
    NEG_HEIGHT,

    // 参数全 NaN：三项尺寸均非数值。
    ALL_NAN,

    // 极巨：任一项超上限。
    OVERSIZE,

    // 极微：任一项低于下限（非零、非负的过小值）。
    UNDERSIZE
}

object BlankBound {
    // 与形制包同一套手工簸箕尺寸区间（cm），兜底判定按此卡上下限。
    const val MOUTH_MIN = 10.0
    const val MOUTH_MAX = 120.0
    const val DEPTH_MIN = 5.0
    const val DEPTH_MAX = 60.0
    const val HEIGHT_MIN = 2.0
    const val HEIGHT_MAX = 30.0

    // 兜底回填的安全默认值：取各档下限，保证下游拿到有限数而非 NaN。
    const val SAFE_MOUTH = MOUTH_MIN
    const val SAFE_DEPTH = DEPTH_MIN
    const val SAFE_HEIGHT = HEIGHT_MIN
}

// 错误码：0 正常；401–406 对应六种兜底；407 其他未归类非法值。
const val BLANK_OK = 0
const val BLANK_EMPTY = 401
const val BLANK_ZERO_MOUTH = 402
const val BLANK_NEG_HEIGHT = 403
const val BLANK_ALL_NAN = 404
const val BLANK_OVERSIZE = 405
const val BLANK_UNDERSIZE = 406
const val BLANK_OTHER = 407

/** 兜底输入：empty 显式标记空箕身；三项尺寸缺失时由调用方填 NaN。 */
data class RimBreakBlankInput(
    val mouthWidth: Double,
    val depth: Double,
    val sideHeight: Double,
    val empty: Boolean = false
)

/** 兜底结果：尺寸已回填为有限安全值；兜底分支产物三项置 0；kind 与 code 标明命中分支。 */
data class RimBreakBlankResult(
    val mouthWidth: Double,
    val depth: Double,
    val sideHeight: Double,
    val capacityLiter: Double,
    val stripUsageCm: Double,
    val tossAmplitude: Double,
    val kind: FallbackKind,
    val code: Int,
    val note: String
)

/**
 * 回填报告：记录原始三项与被替换的字段名，便于事后追溯是哪一道尺寸出了问题。
 * 正常输入 replacedFields 为空表。
 */
data class RecoveryReport(
    val originalMouth: Double,
    val originalDepth: Double,
    val originalHeight: Double,
    val replacedFields: List<String>,
    val kind: FallbackKind
)

/** 字段名常量：回填报告里写字段标识，不散落到调用方拼字符串。 */
object BlankField {
    const val MOUTH = "mouthWidth"
    const val DEPTH = "depth"
    const val HEIGHT = "sideHeight"
}
