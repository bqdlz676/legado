package io.legado.app.core.a2.abbr2

/**
 * 缩写归一辅助件：变体折叠、合法字符判定、内建缩写表。
 *
 * 为什么表与折叠单独成件：核心件只编排回执；新增缩写词条、调整折叠字符集
 * 只动本件，不动回执与统计口径。
 */
object AbbrRules2 {

    /** 折叠时剔除的标点 / 空白字符：点号、连字符、撇号、空格。 */
    private val FOLD_DROPPED: Set<Char> = setOf('.', '-', '\'', ' ')

    /** 入参允许的字符：字母加上述标点；其余字符判非法串。 */
    fun isLegalChar(c: Char): Boolean = c.isLetter() || c in FOLD_DROPPED

    /**
     * 变体折叠：去点号 / 连字符 / 撇号 / 空格，转小写，供表内查找。
     * 例："Mr." / "MR" / "m-r" 折叠同为 "mr"。
     */
    fun fold(raw: String): String =
        raw.filterNot { it in FOLD_DROPPED }.lowercase()

    /**
     * 内建缩写表：折叠形 → 展开候选列表。
     * 列表长度 >1 即歧义双解；词条只收通行书面缩写，不收专有名词。
     */
    val TABLE: Map<String, List<String>> = mapOf(
        "mr" to listOf("Mister"),
        "mrs" to listOf("Missus"),
        "dr" to listOf("Doctor", "Drive"),
        "st" to listOf("Street", "Saint"),
        "jr" to listOf("Junior"),
        "sr" to listOf("Senior"),
        "vs" to listOf("versus"),
        "etc" to listOf("et cetera"),
        "eg" to listOf("for example"),
        "ie" to listOf("that is"),
        "vol" to listOf("volume"),
        "fig" to listOf("figure"),
        "prof" to listOf("professor"),
        "dept" to listOf("department"),
        "approx" to listOf("approximately"),
        "no" to listOf("number"),
    )
}
