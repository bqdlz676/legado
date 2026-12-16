package io.legado.app.core.text.layout.heading

/**
 * 当前落位页方位：右页 / 左页 / 未知。
 *
 * 〔为什么要留未知态〕分页器尚未落位时方位推不出来；此时不能凭猜测补空白页，
 * 右页要求留待落位后复核，否则会凭空多出一页、打乱全书页码。
 */
enum class PageSide {
    /** 右页：对翻开后位于右侧，竖排卷首应落此页。 */
    RECTO,

    /** 左页：对翻开后位于左侧。 */
    VERSO,

    /** 方位未知：不补空白页，另页规则照常。 */
    UNKNOWN,
}

/**
 * 另页判定结果：是否新页、是否右页起、是否补了空白页、有效上空行数。
 *
 * @property startNewPage 是否另起一页（卷与书名页强制）。
 * @property startOnRecto 是否要求右页起。
 * @property insertedBlank 因右页要求而在新页之前补的空白页标记。
 * @property leadingBlankLines 题前上空行数；另页标题不再吃上空行（新页天头留白归度量层）。
 */
data class BreakDecision(
    val startNewPage: Boolean,
    val startOnRecto: Boolean,
    val insertedBlank: Boolean,
    val leadingBlankLines: Int,
)

/**
 * 另页规则内核：卷与书名页强制新页；要求右页起且当前落在左页时，先补一空白页；
 * 章题不另页，题前上空行数由调用方注入并原样生效。纯规则判定，不绑分页器状态。
 */
class HeadingBreak {

    /**
     * 判定一条标题的另页口径。
     *
     * @param heading 待判标题。
     * @param currentSide 标题自然落入的当前页方位；未知不补空白。
     * @param leadingBlankLines 章题等不另页标题的题前上空行数；另页标题置 0。
     */
    fun decide(heading: Heading, currentSide: PageSide, leadingBlankLines: Int = 0): BreakDecision {
        val startNewPage = heading.pageBreakBefore
        val startOnRecto = heading.level.startOnRecto
        // 右页起 + 当前为左页：按古籍卷首口径补一空白页，把标题推到下一右页。
        val insertedBlank = startNewPage && startOnRecto && currentSide == PageSide.VERSO
        val effectiveLeading = if (startNewPage) 0 else leadingBlankLines.coerceAtLeast(0)
        return BreakDecision(
            startNewPage = startNewPage,
            startOnRecto = startOnRecto,
            insertedBlank = insertedBlank,
            leadingBlankLines = effectiveLeading,
        )
    }
}
