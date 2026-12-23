package io.legado.app.core.cardpost.quote

/**
 * 引文裁切 · 规则常量与可调配置（纯 JVM，零平台依赖）。
 * 为什么常量集中一处：省略号字符、句界标点、配对引号表都是裁切规则的口径来源；
 * 散落到实现里会让单测无法钉死规则，本件集中声明并附「为什么」注释。
 */
object QuoteRules {

    /** 尾部省略号：头锚点裁切时缀在保留段末尾；单字符省略号，不与原文标点叠用。 */
    const val TAIL_ELLIPSIS: String = "…"

    /** 首部省略号：尾锚点裁切时缀在保留段开头；与尾省略号同形，位置由锚点决定。 */
    const val HEAD_ELLIPSIS: String = "…"

    /** 句界标点集：句号 / 叹号 / 问号 / 分号及其全半角写法；裁切只在这些标点之后落刀。 */
    val SENTENCE_DELIMITERS: CharArray = charArrayOf('。', '！', '？', '；', '!', '?', ';')

    /** 配对引号表：开引号 → 闭引号；切点落在引号对内时整对回退，不留半开引号。 */
    val QUOTE_PAIRS: Map<Char, Char> = mapOf(
        '“' to '”',
        '「' to '」',
        '『' to '』',
        '"' to '"',
        '\'' to '\'',
    )

    /** 开引号集合：由配对表派生，避免两处清单失同步。 */
    fun openingQuotes(): Set<Char> = QUOTE_PAIRS.keys

    /** 闭引号集合：由配对表派生，同上。 */
    fun closingQuotes(): Set<Char> = QUOTE_PAIRS.values.toSet()
}

/** 裁切保留锚点：保留原文头段（尾裁）或尾段（头裁）；省略号落另一头。 */
enum class QuoteAnchor {
    /** 头锚点：从开头保留整句，超出部分裁尾，尾部出省略号。 */
    HEAD,

    /** 尾锚点：保留结尾整句，超出部分裁头，首部出省略号。 */
    TAIL,
}

/**
 * 裁切配置（不可变；上限可调）。
 * @param maxChars 保留正文字数上限（不含省略号）；须 ≥1，否则走数据不足分支。
 * @param anchor 保留锚点（头 / 尾）。
 * @param headEllipsis 首部省略号文案；默认 [QuoteRules.HEAD_ELLIPSIS]。
 * @param tailEllipsis 尾部省略号文案；默认 [QuoteRules.TAIL_ELLIPSIS]。
 */
data class QuoteCutterConfig(
    val maxChars: Int,
    val anchor: QuoteAnchor = QuoteAnchor.HEAD,
    val headEllipsis: String = QuoteRules.HEAD_ELLIPSIS,
    val tailEllipsis: String = QuoteRules.TAIL_ELLIPSIS,
)
