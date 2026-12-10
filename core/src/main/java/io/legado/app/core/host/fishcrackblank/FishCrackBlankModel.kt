package io.legado.app.core.host.fishcrackblank

/**
 * 木鱼六种兜底情形（fishcrackblank）数据模型。
 *
 * 兜底口径：空鱼身、零膛深、负鱼长、参数全 NaN、极巨、极微六种输入各返回确定对象，
 * 禁止 null、禁止抛异常；安全值在模型内归一到允许区间。
 */

/** 兜底情形分类。 */
enum class BlankCategory(
    val code: Int,
    val label: String,
    val severity: Int
) {
    /** 空鱼身：三参皆空，按零值记录。 */
    EMPTY_BODY(1, "空鱼身", 2),

    /** 零膛深：膛深为零，腔室未形成。 */
    ZERO_DEPTH(2, "零膛深", 1),

    /** 负鱼长：鱼长为负，上游换算异常。 */
    NEG_LENGTH(3, "负鱼长", 2),

    /** 参数全 NaN：三项均非数值。 */
    ALL_NAN(4, "参数全 NaN", 2),

    /** 极巨：任一项超出上限。 */
    HUGE(5, "极巨", 1),

    /** 极微：任一项低于下限（正值偏小）。 */
    TINY(6, "极微", 1),

    /** 正常入参：未触发兜底。 */
    NORMAL(0, "正常", 0)
}

/** 兜底安全区间（毫米），与形制包口径一致，本包内自持一份避免跨包依赖。 */
object FishCrackBounds {
    const val LENGTH_MIN = 60.0
    const val LENGTH_MAX = 600.0
    const val BELLY_MIN = 30.0
    const val BELLY_MAX = 200.0
    const val DEPTH_MIN = 0.0
    const val DEPTH_MAX = 150.0

    /** 兜底默认鱼长：取常规掌心木鱼尺寸。 */
    const val DEFAULT_LENGTH = 120.0

    /** 兜底默认腹径。 */
    const val DEFAULT_BELLY = 60.0

    /** 兜底默认膛深。 */
    const val DEFAULT_DEPTH = 30.0
}

/**
 * 兜底结果对象。
 *
 * @param category 情形分类
 * @param safeLength 归一后的安全鱼长
 * @param safeBelly 归一后的安全腹径
 * @param safeDepth 归一后的安全膛深
 * @param note 情形说明文字
 * @param isFallback 是否触发兜底；正常入参为 false
 */
data class FishCrackBlankModel(
    val category: BlankCategory,
    val safeLength: Double,
    val safeBelly: Double,
    val safeDepth: Double,
    val note: String,
    val isFallback: Boolean
)
