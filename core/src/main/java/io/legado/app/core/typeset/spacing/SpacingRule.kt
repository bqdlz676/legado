package io.legado.app.core.typeset.spacing

/**
 * 中西文空挡两档：四分一字 [Tier.QUARTER]、八分一字 [Tier.EIGHTH]。
 */
enum class Tier { QUARTER, EIGHTH }

/**
 * 相邻字符间距规则：汉字 ↔ 西文加 N 分之一字空格（档位可调）；
 * 汉字 ↔ 数字加八分一字；标点两侧不加；空格相邻不加；同类相邻不加。
 *
 * 单位口径：返回值与 [fontSize] 同口径（字号基准量纲），本层不做 px / sp 换算；
 * 字号非正返回 0，不抛异常。
 */
object SpacingRule {

    /** 四分一字比例。 */
    const val QUARTER_RATIO: Float = 0.25f

    /** 八分一字比例。 */
    const val EIGHTH_RATIO: Float = 0.125f

    fun tierRatio(tier: Tier): Float = when (tier) {
        Tier.QUARTER -> QUARTER_RATIO
        Tier.EIGHTH -> EIGHTH_RATIO
    }

    /**
     * 取相邻两侧类别应加的间距值；[left] / [right] 为相邻字符类别，方向不影响结果。
     */
    fun spacing(left: Kind, right: Kind, fontSize: Float, tier: Tier = Tier.QUARTER): Float {
        if (fontSize <= 0f) return 0f
        if (left == Kind.SPACE || right == Kind.SPACE) return 0f
        if (left == Kind.PUNCT || right == Kind.PUNCT) return 0f

        val cjkSide = left == Kind.CJK || right == Kind.CJK
        val latinSide = left == Kind.LATIN || right == Kind.LATIN
        val digitSide = left == Kind.DIGIT || right == Kind.DIGIT

        return when {
            cjkSide && latinSide -> fontSize * tierRatio(tier)
            cjkSide && digitSide -> fontSize * EIGHTH_RATIO
            else -> 0f
        }
    }
}
