package io.legado.app.core.text.layout.heading

/**
 * 标题层级：卷 / 章 / 节 / 篇目 / 书名页 / 序 / 凡例 / 其他。
 *
 * 〔为什么层级自带另页与右页标记〕另页是版式硬规则，不是排版时再猜：卷首与书名页
 * 在古籍里必须独占一页且落在右页，把规则钉在层级枚举上，分页器与统计层从同一口径
 * 取数，避免两处各判一遍出现不一致。
 */
enum class HeadingLevel(
    /** 是否强制另起一页；卷与书名页为真，其余为假。 */
    val pageBreakBefore: Boolean,
    /** 是否要求右页起；竖排右起，古籍卷首必在右页。 */
    val startOnRecto: Boolean,
    /** 字号档位：越大题字越大，供排版层按基准字号折算。 */
    val fontSizeRank: Int,
) {
    /** 书名页：卷端门面，另页、右页起、字号最大。 */
    BOOK_TITLE(pageBreakBefore = true, startOnRecto = true, fontSizeRank = 8),

    /** 卷：一部书的大段落，另页、右页起，字号仅次于书名页。 */
    VOLUME(pageBreakBefore = true, startOnRecto = true, fontSizeRank = 7),

    /** 章：不另页，题前留上空行，字号次之。 */
    CHAPTER(pageBreakBefore = false, startOnRecto = false, fontSizeRank = 6),

    /** 篇目：章下所收单篇，不另页。 */
    PIECE(pageBreakBefore = false, startOnRecto = false, fontSizeRank = 5),

    /** 节：章下小节，不另页。 */
    SECTION(pageBreakBefore = false, startOnRecto = false, fontSizeRank = 4),

    /** 序：自序 / 他序，不另页，字号与节相近。 */
    PREFACE(pageBreakBefore = false, startOnRecto = false, fontSizeRank = 3),

    /** 凡例：编纂体例说明，不另页。 */
    COLOPHON(pageBreakBefore = false, startOnRecto = false, fontSizeRank = 3),

    /** 其他：层级无法判定，回落最小字号与普通气口。 */
    OTHER(pageBreakBefore = false, startOnRecto = false, fontSizeRank = 1),
}

/**
 * 一条标题：题、副题、题下注、层级、另页标记。纯数据，不绑排版结果。
 *
 * @property title 正题；空白串视为空标题，不产出版式（见 [HeadingBox]）。
 * @property subtitle 副题；可空，小一号另起、右对齐。
 * @property note 题下注；可空，更小字号、缩进。
 * @property level 层级；另页与右页口径默认取自层级，调用方可显式覆盖 [pageBreakBefore]。
 * @property pageBreakBefore 是否另起一页；默认随层级（卷与书名页为真）。
 */
data class Heading(
    val title: String,
    val subtitle: String? = null,
    val note: String? = null,
    val level: HeadingLevel,
    val pageBreakBefore: Boolean = level.pageBreakBefore,
) {
    /** 正题是否为空：空白串同样不产出版式，避免排出一个空题块。 */
    val isBlank: Boolean get() = title.isBlank()

    /** 副题是否有效：空串与 null 同视为无副题。 */
    val hasSubtitle: Boolean get() = !subtitle.isNullOrBlank()

    /** 题下注是否有效。 */
    val hasNote: Boolean get() = !note.isNullOrBlank()
}
