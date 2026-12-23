package io.legado.app.ui.book.read.page.provider

import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AlignmentSpan
import android.text.style.ForegroundColorSpan
import android.text.style.ImageSpan
import android.text.style.LeadingMarginSpan
import android.text.style.RelativeSizeSpan
import android.text.style.ReplacementSpan
import android.text.style.URLSpan
import android.util.Size
import androidx.core.text.HtmlCompat
import androidx.core.text.parseAsHtml
import androidx.core.util.component1
import androidx.core.util.component2
import io.legado.app.core.text.layout.floatbox.FloatAlign
import io.legado.app.core.text.layout.floatbox.FloatRect
import io.legado.app.core.text.layout.justify.Justifier
import io.legado.app.data.entities.Book
import io.legado.app.help.TextViewTagHandler
import io.legado.app.help.TextViewTagHandler.Companion.HR_PLACE_CHAR
import io.legado.app.help.TextViewTagHandler.Companion.HR_PLACE_STR
import io.legado.app.help.TextViewTagHandler.RubySpan
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.model.ImageProvider
import io.legado.app.model.ReadBook
import io.legado.app.model.analyzeRule.AnalyzeUrl.Companion.paramPattern
import io.legado.app.ui.book.read.page.entities.TextLine
import io.legado.app.ui.book.read.page.entities.TextLine.Companion.atLeastApi28
import io.legado.app.ui.book.read.page.entities.column.BaseColumn
import io.legado.app.ui.book.read.page.entities.column.ImageColumn
import io.legado.app.ui.book.read.page.entities.column.TextBaseColumn
import io.legado.app.ui.book.read.page.entities.column.TextHtmlColumn
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject

/**
 * HTML 富文本排版分支：parseAsHtml 装配、引擎几何接管行、原生 StaticLayout 兜底行、
 * 段内对齐 / 绕排矩形收集与 span 字段提取。方法体逐字搬移自原 TextChapterLayout。
 */

/**
 * 排版html样式
 */
internal suspend fun TextChapterLayout.setTypeHtml(
    imageStyle: String?,
    book: Book,
    htmlContent: String,
) {
    val textViewTagHandler = TextViewTagHandler()
    val spanned = htmlContent.parseAsHtml(HtmlCompat.FROM_HTML_MODE_COMPACT, tagHandler = textViewTagHandler)
    recordHtmlSource(spanned)
    val chapterStart = chapterPosition()
    val layoutWidth = visibleWidth.coerceAtLeast(1)
    var measuredSpanned = highlightSpacing.withSpans(spanned, chapterStart)
    if (highlightSpacing.paragraphEdges.isNotEmpty()) {
        val padded = SpannableString(measuredSpanned)
        var start = 0
        while (start < spanned.length) {
            val end = spanned.indexOf('\n', start).let { if (it < 0) spanned.length else it + 1 }
            val (left, right) = highlightLineInsets(chapterStart + start, chapterStart + end)
            val inset = (left + right).coerceAtMost(layoutWidth - 1)
            if (inset > 0) padded.setSpan(LeadingMarginSpan.Standard(inset), start, end, Spanned.SPAN_PARAGRAPH)
            start = end
        }
        measuredSpanned = padded
    }
    val textPaint = contentPaint
    val textColor = ReadBookConfig.textColor
    if (textPaint.color != textColor) {
        textPaint.color = textColor
    }
    // HTML 段内对齐：旧 `AlignmentSpan` 逐段裁决 CENTER / RIGHT，随引擎请求下传；
    // 段内模式只改行内槽落点，不影响断行边界。
    val fallbackAlign = if (textFullJustify) Justifier.AlignMode.JUSTIFY else Justifier.AlignMode.LEFT
    val alignByParagraph = collectHtmlParagraphAlign(spanned, fallbackAlign)
    // 图文绕排规格：非 TEXT 内嵌图片先折成占位矩形送引擎落版；行宽 / 避让段由引擎
    // 落版结果回注，适配层不另算绕排。TEXT 内联图与整宽独占图仍走下方装配旧口径。
    val floatRects = collectFloatRects(spanned, layoutWidth)
    // HTML 富文本主线：先交引擎段落级断行 + 对齐 + 实测行内几何；逐字 span 与内嵌图片
    // 仍按槽回注的原文下标回查原 Spanned 保住映射。引擎掉线 / 校验失败记痕后返回 null，
    // 走下方旧 StaticLayout 兜底分支，旧路径不删除、不把富文本降级成纯文本。
    val coreHtmlBreaks = CoreEngineBridge.tryComposeHtml(
        spanned = spanned,
        paint = textPaint,
        textSizePx = textPaint.textSize,
        availableWidthPx = layoutWidth,
        pageHeightPx = visibleHeight,
        alignMode = fallbackAlign,
        chapterIndex = bookChapter.index,
        reviewCharWidth = reviewCharWidth,
        notes = chapterNotes,
        floats = floatRects,
        lineGapPx = (lineSpacingExtra - 1f).coerceAtLeast(0f) * textPaint.textSize,
        alignByParagraph = alignByParagraph,
    )
    if (coreHtmlBreaks != null) {
        layoutCoreHtmlLines(spanned, coreHtmlBreaks, layoutWidth, imageStyle)
        return
    }
    val staticLayout = if (atLeastApi28) {
        StaticLayout.Builder.obtain(measuredSpanned, 0, measuredSpanned.length, textPaint, layoutWidth)
            .setIncludePad(true)
            .setUseLineSpacingFromFallbacks(true)
            .build()
    } else {
        @Suppress("DEPRECATION")
        StaticLayout(
            measuredSpanned,
            textPaint,
            layoutWidth,
            Layout.Alignment.ALIGN_NORMAL,
            1f,
            0f,
            true
        )
    }
    val tempPaint = TextPaint(textPaint)
    val clusterWidths = FloatArray(spanned.length)
    textPaint.getTextWidths(spanned, 0, spanned.length, clusterWidths)
    for (lineIndex in 0 until staticLayout.lineCount) {
        val lineStart = staticLayout.getLineStart(lineIndex)
        val lineEnd = staticLayout.getLineEnd(lineIndex)
        val visibleLineEnd = staticLayout.getLineVisibleEnd(lineIndex)
        if (lineStart == lineEnd) { //这一行没有内容，跳过
            continue
        }
        val (leftInset, rightInset) = highlightLineInsets(chapterStart + lineStart, chapterStart + lineEnd)
        val width = (layoutWidth - leftInset - rightInset).coerceAtLeast(1)
        // The span reserves both edges; remove only its logical leading offset before placing the physical left edge.
        val leadingInset = if (staticLayout.getParagraphDirection(lineIndex) > 0) layoutWidth - width else 0
        val textLine = TextLine(
            isHtml = true,
            reviewTitleOffset = reviewTitleOffset,
        )
        val lineText = StringBuilder()
        val lineLeft = staticLayout.getLineLeft(lineIndex) -
            if (staticLayout.getParagraphAlignment(lineIndex) == Layout.Alignment.ALIGN_CENTER) leadingInset else 0
        val mLineTop = staticLayout.getLineTop(lineIndex).toFloat()
        val mLineBottom = staticLayout.getLineBottom(lineIndex).toFloat()
        // 含注音的行在正文上方预留注音层高度；无注音行高与原口径一致。
        val rubyExtra = if (RubyLayout.lineHasRuby(spanned, lineStart, lineEnd)) {
            RubyLayout.layerHeightPx(textPaint.textSize)
        } else {
            0f
        }
        val lineHeight = mLineBottom - mLineTop + rubyExtra
        prepareNextPageIfNeed(durY + lineHeight)
        textLine.startX = absStartX + leftInset + lineLeft //x坐标
        if (doublePage) {
            textLine.isLeftLine = DualColumnBridge.isLeftColumn(absStartX.toFloat(), columnBoundaryX())
        }
        textLine.upTopBottom(durY, lineHeight, textPaint.fontMetrics) //y坐标
        if ((lineStart until lineEnd).any { highlightSpacing[chapterStart + it]?.textAscent != null }) {
            textLine.lineBase = textLine.lineTop + staticLayout.getLineBaseline(lineIndex) - mLineTop
        }

        val columns = mutableListOf<BaseColumn>()
        val inlineImages = arrayListOf<Pair<Int, ImageColumn>>()
        var charIndex = lineStart
        var nativeAdvanceShift = 0f
        while (charIndex < lineEnd) {
            var nextChar = charIndex + 1
            if (spanned.getSpans(charIndex, nextChar, ReplacementSpan::class.java).isEmpty()) {
                // Keep the same shaped clusters as plain text, including on Android 6–9.
                while (nextChar < lineEnd && clusterWidths[nextChar] == 0f &&
                    !isZeroWidthChar(spanned[nextChar]) && spanned[nextChar] != '\n' &&
                    spanned.getSpans(nextChar, nextChar + 1, ReplacementSpan::class.java).isEmpty()) nextChar++
            }
            val char = spanned.subSequence(charIndex, nextChar).toString()
            lineText.append(char)
            if (char == "\n") {
                textLine.isParagraphEnd = true
                durY += lineHeight * paragraphSpacing / 10f //段距
                charIndex = nextChar
                continue
            }
            val charX = staticLayout.getPrimaryHorizontal(charIndex) - leadingInset + nativeAdvanceShift
            val textSize = extractTextSize(spanned, charIndex, textPaint.textSize)
            val textColor = extractTextColor(spanned, charIndex)
            val linkUrl = extractLinkUrl(spanned, charIndex)
            val rubySpan = spanned.getSpans(charIndex, charIndex + 1, RubySpan::class.java).firstOrNull()
            val rubyText = rubySpan?.rubyText?.takeIf { it.isNotBlank() }
            val rubyHead = rubySpan != null && rubyText != null &&
                charIndex == spanned.getSpanStart(rubySpan)
            val charRight = if (nextChar < lineEnd) {
                staticLayout.getPrimaryHorizontal(nextChar) - leadingInset + nativeAdvanceShift
            } else if (char.isNotEmpty() && char.all(Char::isWhitespace)) {
                val visibleRight = staticLayout.getPrimaryHorizontal(visibleLineEnd) -
                    leadingInset + nativeAdvanceShift
                if (charIndex >= visibleLineEnd) charX else visibleRight
            } else {
                tempPaint.textSize = textSize
                val inset = highlightSpacing[chapterStart + charIndex]
                val charWidth = (inset?.contentWidth ?: tempPaint.measureText(char)) +
                    (inset?.before ?: 0f) + (inset?.after ?: 0f)
                charX + charWidth
            }
            val columnCount = columns.size
            var needAddText = true
            spanned.getSpans(charIndex, charIndex + 1, ImageSpan::class.java).firstOrNull()?.let { span -> //处理图片
                val source = span.source ?: return@let
                val urlMatcher = paramPattern.matcher(source)
                if (urlMatcher.find()) {
                    val urlOptionStr = source.substring(urlMatcher.end())
                    val urlOption = GSON.fromJsonObject<Map<String, String>>(urlOptionStr).getOrNull() ?: return@let
                    var iStyle = urlOption["style"]
                    val width = urlOption["width"]
                    val click = urlOption["click"]
                    var imgSize = ImageProvider.getImageSize(book, source, ReadBook.bookSource)
                    width?.let {
                        if (width.endsWith("%")) {
                            width.dropLast(1).toIntOrNull()?.let { percentage ->
                                val imgWidth = visibleWidth * percentage / 100
                                val (sizeHeight, sizeWidth) = imgSize
                                imgSize = Size(imgWidth, sizeHeight * imgWidth / sizeWidth)
                            }
                        } else {
                            width.toIntOrNull()?.let { width ->
                                val (sizeHeight, sizeWidth) = imgSize
                                imgSize = Size(width, sizeHeight * width / sizeWidth)
                            }
                        }
                    }
                    if (iStyle == null) {
                        iStyle = if (imgSize.width < 80 && imgSize.height < 80) {
                            "text"
                        } else {
                            imageStyle
                        }
                    }
                    when (iStyle?.uppercase()) {
                        "TEXT" -> {
                            ImageProvider.cacheImage(book, source, ReadBook.bookSource)
                            val imageColumn = ImageColumn(
                                start = absStartX + leftInset + charX,
                                end = absStartX + leftInset + charRight,
                                src = source,
                                click = click
                            )
                            columns.add(imageColumn)
                            inlineImages.add(charIndex to imageColumn)
                        }
                        else -> {
                            setTypeImage(
                                book,
                                source,
                                contentPaintTextHeight,
                                iStyle,
                                imgSize,
                                click,
                                htmlSourcePosition = charIndex,
                            )
                        }
                    }
                } else {
                    val imgSize = ImageProvider.getImageSize(book, source, ReadBook.bookSource)
                    setTypeImage(
                        book,
                        source,
                        contentPaintTextHeight,
                        imageStyle,
                        imgSize,
                        null,
                        htmlSourcePosition = charIndex,
                    )
                }
                needAddText = false
            }
            spanned.getSpans(charIndex, charIndex + 1, ReplacementSpan::class.java).firstOrNull()?.let { _ -> //自定义标签
                if (char == HR_PLACE_CHAR) {
                    columns.add(
                        TextHtmlColumn(
                            (absStartX + leftInset).toFloat(),
                            (absStartX + leftInset + width - paddingRight).toFloat(),
                            HR_PLACE_STR,
                            textSize,
                            textColor,
                            linkUrl
                        )
                    )
                    needAddText = false
                }
            }
            if (needAddText) {
                columns.add(
                    TextHtmlColumn(
                        absStartX + leftInset + charX,
                        absStartX + leftInset + charRight,
                        char,
                        textSize,
                        textColor,
                        linkUrl,
                        rubyText,
                        rubyHead,
                        0f
                    )
                )
            }
            for (index in columnCount until columns.size) {
                applyHighlightSpacing(columns[index], textLine, chapterStart + charIndex,
                    isFirst = index == 0)
                val column = columns[index]
                val inset = highlightSpacing[chapterStart + charIndex]
                if ((column is TextHtmlColumn || column is ImageColumn) && inset?.metricStyle == null) {
                    highlightSpacing.nativeHtmlWidths[chapterStart + charIndex]?.let { nativeWidth ->
                        column.end = column.start + nativeWidth
                    }
                }
                if (highlightSpacing.nativeHtmlWidths.isNotEmpty()) {
                    nativeAdvanceShift += column.end + (inset?.after ?: 0f) -
                        (absStartX + leftInset + charRight)
                }
            }
            charIndex = nextChar
            if (charIndex == lineEnd && lineIndex == staticLayout.lineCount - 1) {
                textLine.isParagraphEnd = true
                durY += lineHeight * paragraphSpacing / 10f //段距
            }
        }
        textLine.text = lineText.toString()
        if (textFullJustify && !textLine.isParagraphEnd) {
            justifyHtmlLine(columns, textLine, width)
        } else {
            textLine.addColumns(columns)
        }
        calcTextLinePosition(textPages, textLine, stringBuilder.length)
        paragraphItems.mapSourceLine(lineStart, lineEnd, textLine.chapterPosition)
        inlineImages.forEach { (sourcePosition, imageColumn) ->
            paragraphItems.mapSourceImage(
                sourcePosition,
                textLine.chapterPosition + sourcePosition - lineStart,
                imageColumn.click,
            )
        }
        stringBuilder.append(lineText)
        val textPage = pendingTextPage
        textPage.addLine(textLine)
        durY += lineHeight * lineSpacingExtra //行距
        if (textPage.height < durY) {
            textPage.height = durY
        }
    }
}

    /**
     * 引擎几何接管的 HTML 富文本行装配。
     *
     * 〔映射保住方式〕引擎只吃纯文本串；逐字 span（字号 / 颜色 / 链接）与内嵌图片替换槽
     * 不下沉引擎，装配时按槽回注的原文下标（`CoreCharGeom.start / end`）回查原 [Spanned]，
     * 与旧 StaticLayout 路径同一套 `extractTextSize / extractTextColor / extractLinkUrl` 与
     * ImageSpan / ReplacementSpan 分支；x / width 取引擎实测槽几何，不再读原生 `getPrimaryHorizontal`。
     * 行内两端对齐余量已由引擎 Justifier 折进槽间隙，本路径不再二次摊算（旧 `justifyHtmlLine`
     * 只服务原生兜底行）。
     */
    internal suspend fun TextChapterLayout.layoutCoreHtmlLines(
        spanned: Spanned,
        coreBreaks: CoreParagraphGeometry,
        layoutWidth: Int,
        imageStyle: String?,
    ) {
        val chapterStart = chapterPosition()
        for (lineIndex in 0 until coreBreaks.lineCount) {
            val lineStart = coreBreaks.starts[lineIndex]
            val lineEnd = coreBreaks.ends[lineIndex]
            if (lineStart == lineEnd) {
                continue
            }
            val geom = coreBreaks.lines[lineIndex]
            val (leftInset, rightInset) = highlightLineInsets(chapterStart + lineStart, chapterStart + lineEnd)
            val width = (layoutWidth - leftInset - rightInset).coerceAtLeast(1)
            // 绕排避让段：引擎落版矩形切出的本行可用区间；未受限左右沿归零按满宽处理。
            val wrapLeft = geom.wrapLeft
            val wrapRight = geom.wrapRight.takeIf { it > wrapLeft } ?: layoutWidth.toFloat()
            val textLine = TextLine(
                isHtml = true,
                reviewTitleOffset = reviewTitleOffset,
            )
            val lineText = StringBuilder()
            // 行高按 paint 真实 fontMetrics + 高亮段 ascent/descent 极值度量，不再用整段常量。
            var lineHeight = coreHtmlLineHeight(chapterStart, lineStart, lineEnd)
            // 含注音的行在正文上方预留注音层高度；无注音行高保持原口径。
            if (RubyLayout.lineHasRuby(spanned, lineStart, lineEnd)) {
                lineHeight += RubyLayout.layerHeightPx(contentPaint.textSize)
            }
            prepareNextPageIfNeed(durY + lineHeight)
            textLine.startX = absStartX + leftInset + (geom.slots.firstOrNull()?.x ?: 0f)
            if (doublePage) {
                textLine.isLeftLine = DualColumnBridge.isLeftColumn(absStartX.toFloat(), columnBoundaryX())
            }
            textLine.upTopBottom(durY, lineHeight, contentPaintFontMetrics)
            if ((lineStart until lineEnd).any { highlightSpacing[chapterStart + it]?.textAscent != null }) {
                textLine.lineBase = textLine.lineTop + contentPaintFontMetrics.ascent
            }

            val columns = mutableListOf<BaseColumn>()
            val inlineImages = arrayListOf<Pair<Int, ImageColumn>>()
            geom.slots.forEachIndexed { _, slot ->
                val offset = slot.start
                val char = slot.char
                lineText.append(char)
                if (char == "\n") {
                    textLine.isParagraphEnd = true
                    durY += lineHeight * paragraphSpacing / 10f //段距
                    return@forEachIndexed
                }
                val textSize = extractTextSize(spanned, offset, contentPaint.textSize)
                val textColor = extractTextColor(spanned, offset)
                val linkUrl = extractLinkUrl(spanned, offset)
                val rubySpan = spanned.getSpans(offset, offset + 1, RubySpan::class.java).firstOrNull()
                val rubyText = rubySpan?.rubyText?.takeIf { it.isNotBlank() }
                val rubyHead = rubySpan != null && rubyText != null &&
                    offset == spanned.getSpanStart(rubySpan)
                // 组右沿：首字列按注音区间末槽实测右沿落位；取不到回落本列右沿。
                var rubyGroupEnd = 0f
                if (rubyHead) {
                    rubySpan?.let { span ->
                        val spanEnd = spanned.getSpanEnd(span)
                        rubyGroupEnd = geom.slots.lastOrNull { it.start in offset until spanEnd }
                            ?.let { absStartX + leftInset + it.x + it.width } ?: 0f
                    }
                }
                val slotLeft = leftInset + slot.x
                val slotRight = slot.x + slot.width
                val columnCount = columns.size
                var needAddText = true

                spanned.getSpans(offset, offset + 1, ImageSpan::class.java).firstOrNull()?.let { span ->
                    val source = span.source ?: return@let
                    val urlMatcher = paramPattern.matcher(source)
                    if (urlMatcher.find()) {
                        val urlOptionStr = source.substring(urlMatcher.end())
                        val urlOption = GSON.fromJsonObject<Map<String, String>>(urlOptionStr).getOrNull()
                            ?: return@let
                        var iStyle = urlOption["style"]
                        val widthOpt = urlOption["width"]
                        val click = urlOption["click"]
                        var imgSize = ImageProvider.getImageSize(book, source, ReadBook.bookSource)
                        widthOpt?.let { widthValue ->
                            if (widthValue.endsWith("%")) {
                                widthValue.dropLast(1).toIntOrNull()?.let { percentage ->
                                    val imgWidth = layoutWidth * percentage / 100
                                    val (sizeHeight, sizeWidth) = imgSize
                                    imgSize = Size(imgWidth, sizeHeight * imgWidth / sizeWidth)
                                }
                            } else {
                                widthValue.toIntOrNull()?.let { widthValueInt ->
                                    val (sizeHeight, sizeWidth) = imgSize
                                    imgSize = Size(widthValueInt, sizeHeight * widthValueInt / sizeWidth)
                                }
                            }
                        }
                        if (iStyle == null) {
                            iStyle = if (imgSize.width < 80 && imgSize.height < 80) {
                                "text"
                            } else {
                                imageStyle
                            }
                        }
                        when (iStyle?.uppercase()) {
                            "TEXT" -> {
                                ImageProvider.cacheImage(book, source, ReadBook.bookSource)
                                val imageColumn = ImageColumn(
                                    start = absStartX + slotLeft,
                                    end = absStartX + slotRight,
                                    src = source,
                                    click = click,
                                )
                                columns.add(imageColumn)
                                inlineImages.add(offset to imageColumn)
                            }
                            else -> setTypeImage(
                                book, source, contentPaintTextHeight, iStyle, imgSize, click,
                                htmlSourcePosition = offset,
                            )
                        }
                    } else {
                        val imgSize = ImageProvider.getImageSize(book, source, ReadBook.bookSource)
                        setTypeImage(
                            book, source, contentPaintTextHeight, imageStyle, imgSize, null,
                            htmlSourcePosition = offset,
                        )
                    }
                    needAddText = false
                }

                spanned.getSpans(offset, offset + 1, ReplacementSpan::class.java).firstOrNull()?.let { _ ->
                    if (char == HR_PLACE_CHAR) {
                        columns.add(
                            TextHtmlColumn(
                                (absStartX + leftInset).toFloat(),
                                (absStartX + wrapRight - paddingRight),
                                HR_PLACE_STR,
                                textSize,
                                textColor,
                                linkUrl,
                            )
                        )
                        needAddText = false
                    }
                }

                if (needAddText) {
                    columns.add(
                        TextHtmlColumn(
                            absStartX + slotLeft,
                            absStartX + slotRight,
                            char,
                            textSize,
                            textColor,
                            linkUrl,
                            rubyText,
                            rubyHead,
                            rubyGroupEnd,
                        )
                    )
                }
                for (index in columnCount until columns.size) {
                    applyHighlightSpacing(columns[index], textLine, chapterStart + offset,
                        isFirst = index == 0)
                    val column = columns[index]
                    val inset = highlightSpacing[chapterStart + offset]
                    if ((column is TextHtmlColumn || column is ImageColumn) && inset?.metricStyle == null) {
                        highlightSpacing.nativeHtmlWidths[chapterStart + offset]?.let { nativeWidth ->
                            column.end = column.start + nativeWidth
                        }
                    }
                }
            }

            textLine.addColumns(columns)
            calcTextLinePosition(textPages, textLine, stringBuilder.length)
            paragraphItems.mapSourceLine(lineStart, lineEnd, textLine.chapterPosition)
            inlineImages.forEach { (sourcePosition, imageColumn) ->
                paragraphItems.mapSourceImage(
                    sourcePosition,
                    textLine.chapterPosition + sourcePosition - lineStart,
                    imageColumn.click,
                )
            }
            stringBuilder.append(lineText)
            pendingTextPage.addLine(textLine)
            durY += lineHeight * lineSpacingExtra //行距
            if (pendingTextPage.height < durY) {
                pendingTextPage.height = durY
            }
        }
    }

    /**
     * 对HTML行进行两端对齐
     */
    internal fun TextChapterLayout.justifyHtmlLine(
        columns: MutableList<BaseColumn>,
        textLine: TextLine,
        lineWidth: Int
    ) {
        if (columns.isEmpty()) return
        // 计算当前行的总宽度
        val firstCol = columns.first()
        val lastCol = columns.last()
        val currentWidth = lastCol.end - firstCol.start +
            textLine.highlightLeadingSpace + textLine.highlightTrailingSpace
        // 计算剩余空间
        val residualWidth = lineWidth - currentWidth

        if (residualWidth <= 0) {
            textLine.addColumns(columns)
            return
        }

        // 统计空格数量
        val spaceCount = columns.count {
            (it as? TextBaseColumn)?.charData == " "
        }

        if (textLine.hasHighlightSpacing) {
            // Preserve the measured image/review slots while distributing only spare line width.
            val spaces = columns.dropLast(1).count { (it as? TextBaseColumn)?.charData == " " }
            val gapCount = if (spaceCount > 1) spaces else columns.lastIndex
            val increment = if (gapCount > 0) residualWidth / gapCount else 0f
            var shift = 0f
            columns.forEachIndexed { index, column ->
                column.start += shift
                column.end += shift
                if (index != columns.lastIndex &&
                    (spaceCount <= 1 || (column as? TextBaseColumn)?.charData == " ")) {
                    shift += increment
                }
                textLine.addColumn(column)
            }
            return
        }

        if (spaceCount > 1) {
            // 多个空格：调整空格间距
            val spaceIncrement = residualWidth / spaceCount
            textLine.wordSpacing = spaceIncrement

            // 重新计算字符位置
            var currentX = firstCol.start
            for (i in columns.indices) {
                val col = columns[i]
                val width = col.end - col.start

                if ((col as? TextBaseColumn)?.charData == " " && i != columns.lastIndex) {
                    // 空格，增加额外的间距
                    col.start = currentX
                    col.end = currentX + width + spaceIncrement
                    currentX = col.end
                } else {
                    // 非空格或最后一个字符
                    col.start = currentX
                    col.end = currentX + width
                    currentX = col.end
                }

                textLine.addColumn(col)
            }
        } else {
            // 没有或只有一个空格：调整字符间距
            val gapCount = columns.lastIndex
            if (gapCount > 0) {
                val charIncrement = residualWidth / gapCount
                var currentX = firstCol.start
                for (i in columns.indices) {
                    val col = columns[i]
                    val width = col.end - col.start

                    if (i != columns.lastIndex) {
                        // 非最后一个字符，增加额外的间距
                        col.start = currentX
                        // Keep image geometry intact; justification belongs after its slot.
                        col.end = currentX + width + if (col is ImageColumn) 0f else charIncrement
                        currentX += width + charIncrement
                    } else {
                        // 最后一个字符，不增加额外间距
                        col.start = currentX
                        col.end = currentX + width
                    }

                    textLine.addColumn(col)
                }
            } else {
                // 只有一个字符，不需要调整
                textLine.addColumns(columns)
            }
        }
    }

    internal fun TextChapterLayout.extractTextSize(spanned: Spanned, index: Int, defaultSize: Float): Float {
        val relativeSpans = spanned.getSpans(index, index + 1, RelativeSizeSpan::class.java)
        // 如果有 RelativeSizeSpan，基于基准大小计算
        relativeSpans.firstOrNull()?.let { span ->
            return defaultSize * span.sizeChange
        }
        return defaultSize
    }

    internal fun TextChapterLayout.extractTextColor(spanned: Spanned, index: Int): Int? {
        val foregroundSpans = spanned.getSpans(index, index + 1, ForegroundColorSpan::class.java)
        return foregroundSpans.firstOrNull()?.foregroundColor
    }

    internal fun TextChapterLayout.extractLinkUrl(spanned: Spanned, index: Int): String? {
        // 检查URLSpan（超链接）
        val urlSpans = spanned.getSpans(index, index + 1, URLSpan::class.java)
        urlSpans.firstOrNull()?.let { span ->
            return span.url
        }
        return null
    }

    /**
     * HTML 段内对齐映射：按 `\n` 切段，逐段读旧 [AlignmentSpan]，CENTER →
     * [Justifier.AlignMode.CENTER]，OPPOSITE → [Justifier.AlignMode.RIGHT]，
     * 其余回落段默认模式。段内对齐只交引擎 Justifier 改行内槽落点，不动断行边界。
     */
    internal fun TextChapterLayout.collectHtmlParagraphAlign(
        spanned: Spanned,
        fallback: Justifier.AlignMode,
    ): List<Justifier.AlignMode> {
        val modes = ArrayList<Justifier.AlignMode>()
        var start = 0
        while (start < spanned.length) {
            val end = spanned.indexOf('\n', start).let { if (it < 0) spanned.length else it + 1 }
            val span = spanned.getSpans(start, end, AlignmentSpan::class.java).firstOrNull()
            modes.add(
                when (span?.alignment) {
                    Layout.Alignment.ALIGN_CENTER -> Justifier.AlignMode.CENTER
                    Layout.Alignment.ALIGN_OPPOSITE -> Justifier.AlignMode.RIGHT
                    else -> fallback
                },
            )
            start = end
        }
        return modes
    }

    /**
     * 图文绕排规格收集：非 TEXT 内嵌图片折成 core [FloatRect] 占位，尺寸口径与旧
     * HTML 图片分支一致（自然尺寸 → 宽百分比 / 固定宽缩放）；TEXT 内联图不进绕排表，
     * 仍在装配路径按槽回注。占位落点由引擎 floatbox 裁决，本函数只供几何输入。
     */
    internal suspend fun TextChapterLayout.collectFloatRects(spanned: Spanned, layoutWidth: Int): List<FloatRect> {
        val boxes = ArrayList<FloatRect>()
        var position = 0
        while (position < spanned.length) {
            val span = spanned.getSpans(position, position + 1, ImageSpan::class.java).firstOrNull()
            val source = span?.source
            if (source != null) {
                val urlMatcher = paramPattern.matcher(source)
                var align = FloatAlign.LEFT
                var imgSize = ImageProvider.getImageSize(book, source, ReadBook.bookSource)
                if (urlMatcher.find()) {
                    val optionStr = source.substring(urlMatcher.end())
                    val option = GSON.fromJsonObject<Map<String, String>>(optionStr).getOrNull()
                    val widthOpt = option?.get("width")
                    widthOpt?.let { widthValue ->
                        if (widthValue.endsWith("%")) {
                            widthValue.dropLast(1).toIntOrNull()?.let { percentage ->
                                val imgWidth = layoutWidth * percentage / 100
                                imgSize = Size(imgWidth, imgSize.height * imgWidth / imgSize.width)
                            }
                        } else {
                            widthValue.toIntOrNull()?.let { widthValueInt ->
                                imgSize = Size(widthValueInt, imgSize.height * widthValueInt / imgSize.width)
                            }
                        }
                    }
                    when (option?.get("style")?.uppercase()) {
                        "RIGHT" -> align = FloatAlign.RIGHT
                        "CENTER" -> align = FloatAlign.CENTER
                        "FULL_BLEED" -> align = FloatAlign.FULL_BLEED
                        else -> Unit
                    }
                }
                val isInlineText = imgSize.width < 80 && imgSize.height < 80
                if (!isInlineText && imgSize.width > 0 && imgSize.height > 0) {
                    boxes.add(
                        FloatRect.of(
                            0f, 0f, imgSize.width.toFloat(), imgSize.height.toFloat(),
                            align, layoutWidth.toFloat(), visibleHeight.toFloat(),
                        ),
                    )
                }
            }
            position++
        }
        return boxes
    }

    /**
     * HTML 引擎行高度量：基准取 paint 真实 fontMetrics（descent − ascent + leading），
     * 高亮覆盖段逐字 ascent / descent 取极值；不再用整段常量 `contentPaintTextHeight`
     * 估算。高亮无覆盖时回落基准行高，与旧 `lineHeights` 链同一口径。
     */
    internal fun TextChapterLayout.coreHtmlLineHeight(chapterStart: Int, lineStart: Int, lineEnd: Int): Float {
        var minAscent = contentPaintFontMetrics.ascent
        var maxDescent = contentPaintFontMetrics.descent
        for (index in lineStart until lineEnd) {
            highlightSpacing[chapterStart + index]?.let { inset ->
                minAscent = minOf(minAscent, inset.textAscent ?: minAscent)
                maxDescent = maxOf(maxDescent, inset.textDescent ?: maxDescent)
            }
        }
        return contentPaintTextHeight + contentPaintFontMetrics.ascent - minAscent +
            maxDescent - contentPaintFontMetrics.descent
    }

    private fun TextChapterLayout.recordHtmlSource(spanned: Spanned) {
        var textStart = 0
        var position = 0
        while (position < spanned.length) {
            val image = spanned.getSpans(position, position + 1, ImageSpan::class.java)
                .firstOrNull { it.source != null }
            if (image != null) {
                paragraphItems.addSourceText(textStart, position, spanned.subSequence(textStart, position))
                val imageEnd = spanned.getSpanEnd(image).coerceAtLeast(position + 1)
                    .coerceAtMost(spanned.length)
                paragraphItems.addSourceImage(position, imageEnd, image.source!!)
                position = imageEnd
                textStart = position
            } else if (spanned[position] == '\n') {
                paragraphItems.addSourceText(textStart, position, spanned.subSequence(textStart, position))
                position++
                textStart = position
            } else {
                position++
            }
        }
        paragraphItems.addSourceText(textStart, position, spanned.subSequence(textStart, position))
    }
