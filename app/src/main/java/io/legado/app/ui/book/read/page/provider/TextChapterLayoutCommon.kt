package io.legado.app.ui.book.read.page.provider

import io.legado.app.ui.book.read.page.entities.TextLine
import io.legado.app.ui.book.read.page.entities.TextPage
import io.legado.app.ui.book.read.page.entities.column.BaseColumn
import io.legado.app.ui.book.read.page.entities.column.ImageColumn
import io.legado.app.ui.book.read.page.entities.column.TextBaseColumn
import kotlin.math.ceil

/**
 * HTML / 纯文本两个排版分支共用的行高与列映射辅助：高亮段边距、高亮间距回注、行落位
 * 章坐标、段落条目回收，以及段首标点悬挂规则。方法体逐字搬移自原 TextChapterLayout。
 */

internal fun TextChapterLayout.highlightLineInsets(start: Int, end: Int): Pair<Int, Int> {
    val padding = ceil(highlightSpacing.edgePadding(start, end)).toInt()
    // Existing page margins already provide space for the cap. Reserve only the deficit,
    // on every soft-wrapped line, so a different break cannot consume it again.
    return (padding - paddingLeft).coerceAtLeast(0) to
        (padding - paddingRight).coerceAtLeast(0)
}

internal fun TextChapterLayout.applyHighlightSpacing(column: BaseColumn, line: TextLine, position: Int,
    isFirst: Boolean = line.columns.isEmpty()) {
    val inset = highlightSpacing[position]
    line.highlightTrailingSpace = inset?.after ?: 0f
    if (inset == null) return
    line.hasHighlightSpacing = true
    if (isFirst) line.highlightLeadingSpace = inset.before
    column.start += inset.before
    column.end = inset.contentWidth?.takeIf { column !is TextBaseColumn || inset.metricStyle != null || line.isHtml }
        ?.let { column.start + it } ?: (column.end - inset.after)
    inset.reviewGap?.let {
        line.highlightReviewGap = it
        line.highlightReviewWidth = inset.reviewWidth
    }
}

internal fun TextChapterLayout.calcTextLinePosition(
    textPages: MutableList<TextPage>,
    textLine: TextLine,
    sbLength: Int
) {
    val lastLine = pendingTextPage.lines.lastOrNull { it.paragraphNum > 0 }
        ?: textPages.lastOrNull()?.lines?.lastOrNull { it.paragraphNum > 0 }
    val paragraphNum = when {
        lastLine == null -> 1
        lastLine.isParagraphEnd -> lastLine.paragraphNum + 1
        else -> lastLine.paragraphNum
    }
    textLine.paragraphNum = paragraphNum
    textLine.chapterPosition =
        (textPages.lastOrNull()?.lines?.lastOrNull()?.run {
            chapterPosition + charSize + if (isParagraphEnd) 1 else 0
        } ?: 0) + sbLength
    textLine.pagePosition = sbLength
}

internal fun TextChapterLayout.recordParagraphLine(line: TextLine) {
    var position = line.chapterPosition
    var textStart = position
    val text = StringBuilder()
    fun flushText() {
        paragraphItems.appendText(text.toString(), textStart)
        text.setLength(0)
    }
    for (column in line.columns) {
        when (column) {
            is TextBaseColumn -> {
                text.append(column.charData)
                position += column.charData.length
            }
            is ImageColumn -> {
                flushText()
                paragraphItems.appendImage(column.src, column.click, position)
                position++
                textStart = position
            }
        }
    }
    flushText()
}

internal fun TextChapterLayout.isZeroWidthChar(char: Char): Boolean {
    val code = char.code
    // ZWJ stays in its glyph cluster; drawing the following emoji separately creates overlap.
    return code == 8203 || code == 8204 || code == 8288
}

/**
 * 段首标点悬挂规则
 * 段落以缩进+起始引号开头时,引号悬挂于缩进内,使正文首字与其他段落对齐
 */
internal object HangingPunctuationRule {

    private const val hangingChars = "“‘「『﹁﹃\"'"

    fun isHangingChar(char: Char): Boolean {
        return hangingChars.indexOf(char) >= 0
    }

    fun shouldHang(text: String, indent: String): Boolean {
        if (indent.isEmpty()) return false
        if (text.length <= indent.length) return false
        if (!text.startsWith(indent)) return false
        if (!isHangingChar(text[indent.length])) return false
        //排版逐字从左往右累加坐标,右向段落的段首在右侧,悬挂会落在错误的一边
        return !isRightToLeft(text, indent.length + 1)
    }

    /**
     * 段落的首个强方向字符是否为右向,中性字符(数字/标点/空白)继续往后找
     */
    fun isRightToLeft(text: String, start: Int): Boolean {
        var index = start
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            when (Character.getDirectionality(codePoint)) {
                Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false
                Character.DIRECTIONALITY_RIGHT_TO_LEFT,
                Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true
            }
            index += Character.charCount(codePoint)
        }
        return false
    }
}
