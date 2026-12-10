package io.legado.app.core.host.framejointblank

/**
 * 兜底模块：六种异常输入各返回确定对象，禁止 null、禁止抛异常。
 * 本文件承载兜底情形枚举、限值口径与注记结构；兜底分发在 Host，汇总在 Stats。
 */

/** 六种兜底情形，外加正常态用于区分通过校验的输入。 */
enum class BlankCase {
    /** 空匾面：无任何有效尺寸。 */
    EMPTY_PLAQUE,

    /** 零匾长：长度为零。 */
    ZERO_LENGTH,

    /** 负匾高：高度为负。 */
    NEG_HEIGHT,

    /** 参数全 NaN：尺寸与字数均非有限。 */
    ALL_NAN,

    /** 极巨：尺寸超出上限。 */
    OVERSIZE,

    /** 极微：尺寸低于下限。 */
    UNDERSIZE,

    /** 正常态：输入通过校验，无需兜底。 */
    NORMAL
}

/** 兜底限值与默认值集中声明，钳制口径只改本对象。 */
object FramejointBlankSpec {
    /** 匾长上限（厘米），与形制模块口径一致。 */
    const val MAX_LENGTH = 600.0

    /** 匾长下限（厘米）。 */
    const val MIN_LENGTH = 1.0

    /** 匾高下限（厘米）。 */
    const val MIN_HEIGHT = 1.0

    /** 兜底默认匾长（厘米），供非有限输入回退。 */
    const val DEFAULT_LENGTH = 100.0

    /** 兜底默认匾高（厘米）。 */
    const val DEFAULT_HEIGHT = 35.0

    /** 兜底默认字数。 */
    const val DEFAULT_COUNT = 1

    /** 错误码：正常通过。 */
    const val CODE_OK = 0

    /** 错误码：空匾面兜底。 */
    const val CODE_FALLBACK_EMPTY = 1

    /** 错误码：零匾长兜底。 */
    const val CODE_FALLBACK_ZERO_LENGTH = 2

    /** 错误码：负匾高兜底。 */
    const val CODE_FALLBACK_NEG_HEIGHT = 3

    /** 错误码：全 NaN 兜底。 */
    const val CODE_FALLBACK_NAN = 4

    /** 错误码：极巨兜底。 */
    const val CODE_FALLBACK_OVERSIZE = 5

    /** 错误码：极微兜底。 */
    const val CODE_FALLBACK_UNDERSIZE = 6
}

/**
 * 一条兜底注记：原始值留存备查，安全值供下游继续使用。
 * 任何情形下 safe* 字段都为有限值，错误码标明触发的兜底分支。
 */
data class FramejointBlankModel(
    /** 原始匾长，原样留存。 */
    val rawLength: Double,
    /** 原始匾高，原样留存。 */
    val rawHeight: Double,
    /** 原始字数，原样留存。 */
    val rawCount: Int,
    /** 兜底后安全匾长。 */
    val safeLength: Double,
    /** 兜底后安全匾高。 */
    val safeHeight: Double,
    /** 兜底后安全字数。 */
    val safeCount: Int,
    /** 触发的兜底情形。 */
    val caseTag: BlankCase,
    /** 错误码，0 表示正常态。 */
    val errorCode: Int,
    /** 兜底说明：回退口径与原因。 */
    val note: String
)
