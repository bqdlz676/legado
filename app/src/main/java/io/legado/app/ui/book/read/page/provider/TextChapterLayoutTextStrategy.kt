package io.legado.app.ui.book.read.page.provider

import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Size
import io.legado.app.constant.AppPattern
import io.legado.app.constant.PageAnim
import io.legado.app.core.text.layout.justify.Justifier
import io.legado.app.data.entities.Book
import io.legado.app.model.ImageProvider
import io.legado.app.model.ReadBook
import io.legado.app.model.localBook.EpubImageRef
import io.legado.app.ui.book.read.page.entities.TextLine
import io.legado.app.ui.book.read.page.entities.column.ImageColumn
import io.legado.app.ui.book.read.page.entities.column.TextColumn
import io.legado.app.ui.book.read.page.provider.ChapterProvider.reviewStr
import io.legado.app.ui.book.read.page.provider.ChapterProvider.srcReplaceStr
import io.legado.app.utils.fastSum
import io.legado.app.utils.getTextWidthsCompat
import java.util.LinkedList
import kotlin.math.roundToInt

/**
 * 纯文本排版分支：正文 / 标题断行与列装配、图片行、两端对齐与自然排版、引擎几何回注、
 * 占位行与索引插图补入。方法体逐字搬移自原 TextChapterLayout。
 */

/**
 * 排版文字
 */
@Suppress("DEPRECATION")
internal suspend fun TextChapterLayout.setTypeText(
    book: Book,
    text: String,
    textPaint: TextPaint,
    textHeight: Float,
    fontMetrics: Paint.FontMetrics,
    imageStyle: String?,
    isTitle: Boolean = false,
    isTitleNumber: Boolean = false,
    isFirstLine: Boolean = true,
    emptyContent: Boolean = false,
    isVolumeTitle: Boolean = false,
    srcList: LinkedList<String>? = null,
    clickList: LinkedList<String?>?
) {
    val lineSpacing = if (isTitle && !isTitleNumber) {
        titleLineSpacingExtra
    } else {
        lineSpacingExtra
    }
    val widthsArray = allocateFloatArray(text.length)
    textPaint.getTextWidthsCompat(text, widthsArray, reviewCharWidth)
    val chapterStart = chapterPosition()
    // Compress the glyph advance before adding the separate capsule/icon space.
    val compressor = if (isTitle) null else punctuationCompressor
    val metricOverrides = if (highlightSpacing.hasTextMetrics) BooleanArray(text.length) {
        highlightSpacing[chapterStart + it]?.metricStyle != null
    } else null
    compressor?.beginParagraph(text, widthsArray, punctuationCompressMode, metricOverrides)
    val (leftInset, rightInset) = highlightLineInsets(chapterStart, chapterStart + text.length)
    val availableLineWidth = (visibleWidth - leftInset - rightInset).coerceAtLeast(1)
    for (index in text.indices) {
        highlightSpacing[chapterStart + index]?.let { inset ->
            widthsArray[index] = inset.contentWidth ?: widthsArray[index]
        }
    }
    // Only the punctuation glyph hangs into the indent; extra edge space stays in the line.
    val hangingWidth = hangingPunctuationWidth(text, widthsArray, isTitle, isFirstLine)
    for (index in text.indices) {
        highlightSpacing[chapterStart + index]?.let { widthsArray[index] += it.before + it.after }
    }
    val measuredText = highlightSpacing.withSpans(text, chapterStart)
    val usesRightTitleReviewInset =
        isTitle && rightTitleMayHaveReview && !emptyContent && !isVolumeTitle &&
            imageStyle?.uppercase() != Book.imgStyleSingle &&
            text.indices.none { highlightSpacing[chapterStart + it]?.reviewGap != null }
    // 章评统计异步返回时先稳定换行，出现图标后只平移标题列。
    val textLayoutWidth = if (usesRightTitleReviewInset) {
        (availableLineWidth - rightTitleReviewInset).toInt().coerceAtLeast(1)
    } else {
        availableLineWidth
    }
    // 标题对齐裁决：居中 / 靠右交引擎 Justifier 的 CENTER / RIGHT 落位；章评留白与
    // 行尾注标仍归旧标题路径，引擎只接管行内对齐几何。
    val titleAlign = when {
        !isTitle && !isTitleNumber -> null
        isMiddleTitle -> Justifier.AlignMode.CENTER
        isRightTitle -> Justifier.AlignMode.RIGHT
        else -> Justifier.AlignMode.LEFT
    }
    // 主线：先交 core.text.layout 引擎排横排正文，取断行边界 + 实测行内几何；引擎掉线 /
    // 版面不合法 / 前置特性不在覆盖范围时返回 null 并在 CoreEngineBridge 留痕，
    // 随后回退下方旧布局分支（ZhLayout / StaticLayout / StaticLayout.Builder），旧路径不删除。
    val coreBreaks = when {
        useZhLayout -> CoreEngineBridge.skip(
            "setTypeText", "useZhLayout: 中文定制断行走 ZhLayout 旧支线", "ZhLayout"
        )
        highlightSpacing.hasTextMetrics -> CoreEngineBridge.skip(
            "setTypeText", "highlight text metrics: 行高度量覆盖由旧高亮路径处置", "StaticLayout"
        )
        else -> CoreEngineBridge.tryComposeHorizontal(
            callSite = "setTypeText",
            text = text,
            paint = textPaint,
            textSizePx = textPaint.textSize,
            availableWidthPx = textLayoutWidth,
            pageHeightPx = visibleHeight,
            indentChars = if (isFirstLine) paragraphIndent.length else 0,
            alignMode = titleAlign ?: if (textFullJustify) {
                Justifier.AlignMode.JUSTIFY
            } else {
                Justifier.AlignMode.LEFT
            },
            // 悬挂方向对齐：旧标点悬挂是「开引号悬入缩进、正文首字与其余行对齐」的列级
            // 行为；引擎悬挂缩进（段首顶格、其余行右移）方向相反，本接线只在 app 侧适配，
            // 故引擎缩进只取首行缩进口径，不把其余行整体右移；标点压叠仍归旧列装配处置。
            hangingIndent = false,
            chapterIndex = bookChapter.index,
            reviewCharWidth = reviewCharWidth,
            notes = chapterNotes,
            floats = emptyList(),
            lineGapPx = (lineSpacing - 1f).coerceAtLeast(0f) * textPaint.textSize,
        )
    }
    val layout: Layout? = if (coreBreaks == null) {
        if (useZhLayout) {
            val (words, widths) = measureTextSplit(text, widthsArray)
            val indentSize = if (isFirstLine) paragraphIndent.length else 0
            ZhLayout(text, textPaint, textLayoutWidth, words, widths, indentSize, hangingWidth)
        } else if (hangingWidth > 0f) {
            //悬挂标点不占行宽,首行放宽后其余行缩回版心
            val layoutWidth = HangingLineWidth.layoutWidth(textLayoutWidth, hangingWidth)
            StaticLayout.Builder
                .obtain(measuredText, 0, measuredText.length, textPaint, layoutWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 0f)
                .setIncludePad(true)
                .setIndents(null, HangingLineWidth.rightIndents(textLayoutWidth, layoutWidth))
                .build()
        } else {
            StaticLayout(measuredText, textPaint, textLayoutWidth, Layout.Alignment.ALIGN_NORMAL, 0f, 0f, true)
        }
    } else null
    // 行边界：引擎产出优先；旧布局兜底时从旧 Layout 取 start/end。
    val lineStarts: IntArray
    val lineEnds: IntArray
    if (coreBreaks != null) {
        lineStarts = coreBreaks.starts
        lineEnds = coreBreaks.ends
    } else {
        val oldLayout = layout!!
        lineStarts = IntArray(oldLayout.lineCount) { oldLayout.getLineStart(it) }
        lineEnds = IntArray(oldLayout.lineCount) { oldLayout.getLineEnd(it) }
    }
    val lineCount = lineStarts.size
    val lineMetrics = if (!highlightSpacing.hasTextMetrics) List(lineCount) { fontMetrics }
    else (0 until lineCount).map { line ->
        var minAscent = fontMetrics.ascent
        var maxDescent = fontMetrics.descent
        for (index in lineStarts[line] until lineEnds[line]) {
            highlightSpacing[chapterStart + index]?.let { inset ->
                minAscent = minOf(minAscent, inset.textAscent ?: minAscent)
                maxDescent = maxOf(maxDescent, inset.textDescent ?: maxDescent)
            }
        }
        if (minAscent == fontMetrics.ascent && maxDescent == fontMetrics.descent) fontMetrics
        else Paint.FontMetrics().apply {
            ascent = minAscent
            descent = maxDescent
            top = minOf(fontMetrics.top, minAscent)
            bottom = maxOf(fontMetrics.bottom, maxDescent)
            leading = fontMetrics.leading
        }
    }
    val lineHeights = lineMetrics.map {
        if (it === fontMetrics) textHeight
        else textHeight + fontMetrics.ascent - it.ascent + it.descent - fontMetrics.descent
    }
    val layoutHeight = if (isTitle && !isTitleNumber) {
        if (lineCount == 0) {
            0f
        } else {
            if (!highlightSpacing.hasTextMetrics) textHeight * (1f + (lineCount - 1) * lineSpacing)
            else lineHeights.sum() * lineSpacing + lineHeights.last() * (1f - lineSpacing)
        }
    } else {
        if (!highlightSpacing.hasTextMetrics) lineCount * textHeight else lineHeights.sum()
    }
    durY = when {
        //标题y轴居中
        emptyContent && textPages.isEmpty() -> {
            val textPage = pendingTextPage
            if (textPage.lineSize == 0) {
                val ty = (visibleHeight - layoutHeight) / 2
                if (ty > titleTopSpacing) ty else titleTopSpacing.toFloat()
            } else {
                var textLayoutHeight = layoutHeight
                val fistLine = textPage.getLine(0)
                if (fistLine.lineTop < textLayoutHeight + titleTopSpacing) {
                    textLayoutHeight = fistLine.lineTop - titleTopSpacing
                }
                textPage.lines.forEach {
                    it.lineTop -= textLayoutHeight
                    it.lineBase -= textLayoutHeight
                    it.lineBottom -= textLayoutHeight
                }
                durY - textLayoutHeight
            }
        }

        isTitle && textPages.isEmpty() && pendingTextPage.lines.isEmpty() -> {
            when (imageStyle?.uppercase()) {
                Book.imgStyleSingle -> {
                    val ty = (visibleHeight - layoutHeight) / 2
                    if (ty > titleTopSpacing) ty else titleTopSpacing.toFloat()
                }

                else -> durY + titleTopSpacing
            }
        }

        else -> durY
    }
    for (lineIndex in 0 until lineCount) {
        val textLine = TextLine(
            isTitle = isTitle,
            isTitleNumber = isTitleNumber,
            reviewTitleOffset = reviewTitleOffset,
            reviewTrailingInset = if (usesRightTitleReviewInset) {
                rightTitleReviewInset
            } else {
                0f
            },
            reviewTrailingPadding = paddingRight.toFloat()
                .takeIf { usesRightTitleReviewInset },
            isReviewTrailingInsetApplied = usesRightTitleReviewInset && rightTitleHasReview,
        )
        val lineHeight = lineHeights[lineIndex]
        val lineStart = lineStarts[lineIndex]
        val lineEnd = lineEnds[lineIndex]
        textLine.chapterPosition = chapterStart + lineStart
        val lineText = text.substring(lineStart, lineEnd)
        // 引擎页序裁决：整章计划页界优先；标题行 keepWithNext 绑定下一行同页，引擎不可用
        // 回落旧高度阈值。
        val slotOrdinal = enginePageBreaker.size
        appendEngineSlot(
            lineText,
            lineHeight,
            lineIndex == 0 && isFirstLine && !isTitle,
            keepWithNext = isTitle,
        )
        val engineBreak = planBreakForLine(chapterStart + lineStart, slotOrdinal)
        if (engineBreak) {
            prepareNextPageIfNeed()
        } else {
            prepareNextPageIfNeed(durY + lineHeight)
        }
        val (words, widths) = measureTextSplit(lineText, widthsArray, lineStart)
        val lineIndentWidth = if (lineIndex == 0 && isFirstLine && !isTitle) {
            if (textFullJustify) {
                paragraphIndent.length * indentCharWidth
            } else {
                widths.take(paragraphIndent.length).fastSum()
            }
        } else {
            0f
        }
        // The indent already protects a first-line pill from the page edge.
        val lineLeftInset = if (lineIndentWidth > 0f) 0 else leftInset
        val lineAvailableWidth = if (lineLeftInset != leftInset) {
            (visibleWidth - lineLeftInset - rightInset).coerceAtLeast(1)
        } else {
            availableLineWidth
        }
        val lineStartX = absStartX + lineLeftInset
        if (
            punctuationCompressMode.compressLineEnd &&
            lineIndex < lineCount - 1
        ) {
            //末行的行尾就是段尾,压了只会让右边界无故缩进
            compressor?.compressLineEnd(words, widths, lineStart)
        }
        //挤压过的列窄于字宽,整行一次性绘制会按原字宽排字,须退回逐列绘制
        val drawOffsets = compressor?.lineDrawOffsets(words, lineStart)
        if (drawOffsets != null) {
            textLine.compressedPunctuation = true
        }
        val desiredWidth = widths.fastSum()
        textLine.text = lineText
        val titleStartX = when {
            !isTitle -> null
            emptyContent || isVolumeTitle ||
                    imageStyle?.uppercase() == Book.imgStyleSingle -> {
                (availableLineWidth - desiredWidth) / 2
            }
            isMiddleTitle -> (availableLineWidth - desiredWidth) / 2
            isRightTitle -> {
                val trailingInset = if (textLine.isReviewTrailingInsetApplied) {
                    textLine.reviewTrailingInset
                } else {
                    0f
                }
                (availableLineWidth - desiredWidth - trailingInset).coerceAtLeast(0f)
            }
            else -> null
        }
        // 引擎实测几何在位时，列落点按 paint 实测 x/width 与引擎 Justifier 拉伸分配回注；
        // 几何缺位（含槽数与旧簇分列不一致）时回落下方旧 LineColumnLayout 排布分支。
        val coreGeom = coreBreaks?.lines?.getOrNull(lineIndex)
            ?.takeIf { it.slots.size == words.size }
        if (coreGeom != null) {
            addCoreGeomLine(
                book, lineStartX, textLine, words, coreGeom, textPaint,
                srcList, clickList, drawOffsets, lineAvailableWidth.toFloat(),
                isFirstLineIndent = lineIndex == 0 && isFirstLine && !isTitle,
            )
        } else when (lineIndex) {
            0 if lineCount > 1 && !isTitle && isFirstLine -> {
                //多行的第一行 非标题
                addCharsToLineFirst(
                    book, lineStartX, textLine, words, textPaint,
                    desiredWidth, widths, srcList, clickList, hangingWidth, drawOffsets,
                    lineAvailableWidth
                )
            }
            lineCount - 1 -> {
                //最后一行、单行
                addCharsToLineNatural(
                    book, lineStartX, textLine, words,
                    titleStartX ?: 0f, !isTitle && lineIndex == 0 && isFirstLine,
                    widths, srcList, clickList,
                    if (lineIndex == 0) hangingWidth else 0f, drawOffsets, lineAvailableWidth
                )
            }
            else -> {
                if (titleStartX != null) {
                    addCharsToLineNatural(
                        book, lineStartX, textLine, words,
                        titleStartX, false, widths, srcList, clickList, lineWidth = lineAvailableWidth
                    )
                } else {
                    //中间行
                    addCharsToLineMiddle(
                        book, lineStartX, textLine, words, textPaint,
                        desiredWidth, 0f, widths, srcList, clickList, drawOffsets, lineAvailableWidth
                    )
                }
            }
        }
        if (doublePage) {
            textLine.isLeftLine = DualColumnBridge.isLeftColumn(absStartX.toFloat(), columnBoundaryX())
        }
        calcTextLinePosition(textPages, textLine, stringBuilder.length)
        recordParagraphLine(textLine)
        stringBuilder.append(lineText)
        textLine.upTopBottom(durY, lineHeight, lineMetrics[lineIndex])
        val textPage = pendingTextPage
        textPage.addLine(textLine)
        durY += lineHeight * lineSpacing
        if (textPage.height < durY) {
            textPage.height = durY
        }
    }
    durY += (lineHeights.lastOrNull() ?: textHeight) * paragraphSpacing / 10f
}

/**
 * 排版图片
 */
internal suspend fun TextChapterLayout.setTypeImage(
    book: Book,
    src: String,
    textHeight: Float,
    imageStyle: String?,
    size: Size,
    click: String?,
    isTitle: Boolean = false,
    htmlSourcePosition: Int? = null,
) {
    if (size.width > 0 && size.height > 0) {
        prepareNextPageIfNeed(durY)
        var height = size.height
        var width = size.width
        when (imageStyle?.uppercase()) {
            Book.imgStyleFull -> {
                width = visibleWidth
                height = size.height * visibleWidth / size.width
                if (pageAnim != PageAnim.scrollPageAnim && height > visibleHeight - durY) {
                    if (height > visibleHeight) {
                        width = width * visibleHeight / height
                        height = visibleHeight
                    }
                    prepareNextPageIfNeed(durY + height)
                }
            }

            Book.imgStyleSingle -> {
                width = visibleWidth
                height = size.height * visibleWidth / size.width
                if (height > visibleHeight) {
                    width = width * visibleHeight / height
                    height = visibleHeight
                }
                if (durY > 0f) {
                    prepareNextPageIfNeed()
                }

                // 图片竖直方向居中：调整 Y 坐标
                if (height < visibleHeight) {
                    val adjustHeight = (visibleHeight - height) / 2f
                    durY = adjustHeight // 将 Y 坐标设置为居中位置
                }
            }

            else -> {
                if (size.width > visibleWidth) {
                    height = size.height * visibleWidth / size.width
                    width = visibleWidth
                }
                if (height > visibleHeight) {
                    width = width * visibleHeight / height
                    height = visibleHeight
                }
                prepareNextPageIfNeed(durY + height)
            }
        }
        val textLine = TextLine(
            isTitle = isTitle,
            isImage = true,
            reviewTitleOffset = reviewTitleOffset,
        )
        if (doublePage) {
            textLine.isLeftLine = DualColumnBridge.isLeftColumn(absStartX.toFloat(), columnBoundaryX())
        }
        textLine.text = " "
        textLine.lineTop = durY + paddingTop
        durY += height
        textLine.lineBottom = durY + paddingTop
        textLine.lineBase = textLine.lineBottom
        val (start, end) = if (visibleWidth > width) {
            when (imageStyle?.uppercase()) {
                "RIGHT" -> Pair(visibleWidth - width, visibleWidth)
                "LEFT" -> Pair(0f, width)
                else -> {
                    val adjustWidth = (visibleWidth - width) / 2f
                    Pair(adjustWidth, adjustWidth + width)
                }
            }
        } else {
            Pair(0f, width)
        }
        textLine.addColumn(
            ImageColumn(start = absStartX + start.toFloat(), end = absStartX + end.toFloat(), src = src, click = click)
        )
        calcTextLinePosition(textPages, textLine, stringBuilder.length)
        if (htmlSourcePosition != null) {
            paragraphItems.mapSourceImage(htmlSourcePosition, textLine.chapterPosition, click)
        } else {
            recordParagraphLine(textLine)
        }
        stringBuilder.append(" ") // 确保翻页时索引计算正确
        pendingTextPage.addLine(textLine)
    }
    durY += textHeight * paragraphSpacing / 10f
}

/**
 * 有缩进,两端对齐
 */
internal suspend fun TextChapterLayout.addCharsToLineFirst(
    book: Book,
    absStartX: Int,
    textLine: TextLine,
    words: List<String>,
    textPaint: TextPaint,
    /**自然排版长度**/
    desiredWidth: Float,
    textWidths: List<Float>,
    srcList: LinkedList<String>?,
    clickList: LinkedList<String?>?,
    hangingWidth: Float,
    /**挤压过的标点在列内的绘制偏移,与 words 同下标*/
    drawOffsets: FloatArray?,
    lineWidth: Int = visibleWidth,
) {
    if (!textFullJustify) {
        addCharsToLineNatural(
            book, absStartX, textLine, words,
            0f, true, textWidths, srcList, clickList, hangingWidth, drawOffsets, lineWidth
        )
        return
    }
    textLine.indentSize = paragraphIndent.length
    val wordStart = LineColumnLayout.justifiedFirst(
        words, textWidths, lineWidth.toFloat(), desiredWidth,
        paragraphIndent.length, indentCharWidth, hangingWidth,
        hangingPadding = highlightSpacing[textLine.chapterPosition + paragraphIndent.length]
            ?.let { it.before + it.after } ?: 0f,
        onIndentWidth = { textLine.indentWidth = it },
        onJustify = { startX, gap, isWordSpacing ->
            applyJustify(textLine, textPaint, absStartX, startX, gap, isWordSpacing)
        }
    ) { index, xStart, xEnd, kind ->
        if (kind == LineColumnLayout.kindIndent) {
            textLine.addColumn(
                TextColumn(
                    charData = ChapterProvider.indentChar,
                    start = absStartX + xStart,
                    end = absStartX + xEnd,
                    isParagraphIndent = true
                )
            )
        } else {
            if (kind == LineColumnLayout.kindHanging) {
                textLine.hangingPunctuation = true
            }
            addCharToLine(
                book, absStartX, textLine, words[index], drawOffsets?.get(index) ?: 0f,
                xStart, xEnd, index + 1 == words.size, srcList, clickList
            )
        }
    }
    if (words.size > wordStart) {
        exceed(absStartX, textLine, words.subList(wordStart, words.size), lineWidth)
    }
}

/**
 * 两端对齐的行内间距
 */
internal fun TextChapterLayout.applyJustify(
    textLine: TextLine,
    textPaint: TextPaint,
    absStartX: Int,
    startX: Float,
    gap: Float,
    isWordSpacing: Boolean
) {
    textLine.startX = absStartX + startX
    if (isWordSpacing) {
        textLine.wordSpacing = gap
    } else {
        textLine.extraLetterSpacingOffsetX = -gap / 2
        textLine.extraLetterSpacing = gap / textPaint.textSize
    }
}

/**
 * 无缩进,两端对齐
 */
internal suspend fun TextChapterLayout.addCharsToLineMiddle(
    book: Book,
    absStartX: Int,
    textLine: TextLine,
    words: List<String>,
    textPaint: TextPaint,
    /**自然排版长度**/
    desiredWidth: Float,
    /**起始x坐标**/
    startX: Float,
    textWidths: List<Float>,
    srcList: LinkedList<String>?,
    clickList: LinkedList<String?>?,
    /**挤压过的标点在列内的绘制偏移,与 words 同下标*/
    drawOffsets: FloatArray?,
    lineWidth: Int = visibleWidth,
) {
    if (!textFullJustify) {
        addCharsToLineNatural(
            book, absStartX, textLine, words,
            startX, false, textWidths, srcList,
            clickList, drawOffsets = drawOffsets, lineWidth = lineWidth
        )
        return
    }
    LineColumnLayout.justified(
        words, textWidths, lineWidth.toFloat(), desiredWidth, startX,
        onJustify = { x, gap, isWordSpacing ->
            applyJustify(textLine, textPaint, absStartX, x, gap, isWordSpacing)
        }
    ) { index, xStart, xEnd, _ ->
        addCharToLine(
            book, absStartX, textLine, words[index], drawOffsets?.get(index) ?: 0f,
            xStart, xEnd, index + 1 == words.size, srcList,
            clickList
        )
    }
    exceed(absStartX, textLine, words, lineWidth)
}

/**
 * 自然排列
 */
internal suspend fun TextChapterLayout.addCharsToLineNatural(
    book: Book,
    absStartX: Int,
    textLine: TextLine,
    words: List<String>,
    startX: Float,
    hasIndent: Boolean,
    textWidths: List<Float>,
    srcList: LinkedList<String>?,
    clickList: LinkedList<String?>?,
    hangingWidth: Float = 0f,
    /**挤压过的标点在列内的绘制偏移,与 words 同下标*/
    drawOffsets: FloatArray? = null,
    lineWidth: Int = visibleWidth,
) {
    textLine.startX = absStartX + startX
    LineColumnLayout.natural(
        textWidths, startX, hasIndent, paragraphIndent.length, hangingWidth,
        hangingPadding = highlightSpacing[textLine.chapterPosition + paragraphIndent.length]
            ?.let { it.before + it.after } ?: 0f,
        onIndentWidth = { textLine.indentWidth = it }
    ) { index, xStart, xEnd, kind ->
        if (kind == LineColumnLayout.kindHanging) {
            //段首标点悬挂到缩进内,正文首字与其他段落对齐
            textLine.hangingPunctuation = true
        }
        addCharToLine(
            book, absStartX, textLine, words[index], drawOffsets?.get(index) ?: 0f,
            xStart, xEnd, index + 1 == words.size, srcList, clickList,
            isParagraphIndent = kind == LineColumnLayout.kindIndent
        )
    }
    exceed(absStartX, textLine, words, lineWidth)
}

/**
 * 引擎实测几何回注：列落点按适配层实测 x/width 落位；图片替换 / 高亮间距 / 列装配
 * 复用 [addCharToLine]；两端对齐余量按引擎 Justifier 分配结果回注到行间距字段。
 */
internal suspend fun TextChapterLayout.addCoreGeomLine(
    book: Book,
    absStartX: Int,
    textLine: TextLine,
    words: List<String>,
    geom: CoreLineGeom,
    textPaint: TextPaint,
    srcList: LinkedList<String>?,
    clickList: LinkedList<String?>?,
    drawOffsets: FloatArray?,
    lineAvailableWidth: Float,
    isFirstLineIndent: Boolean,
) {
    val indentLength = paragraphIndent.length
    val firstSlot = geom.slots.firstOrNull()
    textLine.startX = absStartX + (firstSlot?.x ?: 0f)
    if (isFirstLineIndent) {
        textLine.indentSize = indentLength
        textLine.indentWidth = geom.slots.take(indentLength).map { it.width }.sum()
    }
    if (geom.stretched) {
        applyCoreJustify(textLine, textPaint, geom)
    }
    geom.slots.forEachIndexed { index, slot ->
        addCharToLine(
            book, absStartX, textLine, words[index], drawOffsets?.get(index) ?: 0f,
            slot.x, slot.x + slot.width, index + 1 == words.size,
            srcList, clickList,
            isParagraphIndent = isFirstLineIndent && index < indentLength,
        )
    }
    exceed(absStartX, textLine, words, lineAvailableWidth.toInt())
}

/**
 * 两端对齐间距回注：空格槽余量走 wordSpacing，字间拉伸走 extraLetterSpacing，
 * 二分口径与旧 [applyJustify] 一致；拉伸量取引擎 Justifier 候选位分配结果。
 */
internal fun TextChapterLayout.applyCoreJustify(
    textLine: TextLine,
    textPaint: TextPaint,
    geom: CoreLineGeom,
) {
    val wordSlot = geom.slots.firstOrNull { it.char == " " && it.carriesStretch }
    if (wordSlot != null) {
        textLine.wordSpacing = wordSlot.stretch
    } else {
        val stretchSites = geom.slots.count { it.carriesStretch }
        val perSite = if (stretchSites > 0) geom.stretchAmount / stretchSites else 0f
        textLine.extraLetterSpacingOffsetX = -perSite / 2
        textLine.extraLetterSpacing = perSite / textPaint.textSize.coerceAtLeast(1f)
    }
}

/**
 * 添加字符
 */
internal suspend fun TextChapterLayout.addCharToLine(
    book: Book,
    absStartX: Int,
    textLine: TextLine,
    char: String,
    /**挤压过的标点在列内的绘制偏移*/
    drawOffset: Float,
    xStart: Float,
    xEnd: Float,
    isLineEnd: Boolean,
    srcList: LinkedList<String>?,
    clickList: LinkedList<String?>?,
    isParagraphIndent: Boolean = false
) {
    val column = when {
        !srcList.isNullOrEmpty() && (char == srcReplaceStr || char == reviewStr) -> {
            val src = srcList.removeFirst()
            val click = clickList?.removeFirst()
            ImageProvider.cacheImage(book, src, ReadBook.bookSource)
            ImageColumn(
                start = absStartX + xStart,
                end = absStartX + xEnd,
                src = src,
                click = click
            )
        }
//            isLineEnd && char == ChapterProvider.reviewChar -> {
//                ReviewColumn(
//                    start = absStartX + xStart,
//                    end = absStartX + xEnd,
//                    count = 10
//                )
//            }

        else -> {
            TextColumn(
                start = absStartX + xStart,
                end = absStartX + xEnd,
                charData = char,
                drawOffset = drawOffset,
                isParagraphIndent = isParagraphIndent
            )
        }
    }
    applyHighlightSpacing(column, textLine,
        textLine.chapterPosition + textLine.columns.sumOf { it.positionLength })
    textLine.addColumn(column)
}

/**
 * 超出边界处理
 */
internal fun TextChapterLayout.exceed(absStartX: Int, textLine: TextLine, words: List<String>, lineWidth: Int) {
    var size = words.size
    if (size < 2) return
    val visibleEnd = absStartX + lineWidth
    val columns = textLine.columns
    var offset = 0
    val endColumn = if (words.last() == " ") {
        size--
        offset++
        columns[columns.lastIndex - 1]
    } else {
        columns.last()
    }
    val explicitPadding = highlightSpacing.hasExplicitPadding(textLine.chapterPosition,
        textLine.chapterPosition + textLine.charSize)
    val endX = if (explicitPadding) endColumn.end else endColumn.end.roundToInt().toFloat()
    if (endX > visibleEnd) {
        textLine.exceed = true
        // Native line breaking can omit edge letter spacing. Keep the fractional
        // correction: integer division leaves small overflows completely unchanged.
        val cc = if (explicitPadding) (endX - visibleEnd) / size
            else ((endX.toInt() - visibleEnd) / size).toFloat()
        for (i in 0..<size) {
            textLine.getColumnReverseAt(i, offset).let {
                val py = cc * (size - i)
                it.start -= py
                it.end -= py
            }
        }
    }
}

/** X88：扫正文段落里既有 `<img src>`，返回原文 src 集合，用于索引插图去重，避免重复入流。 */
internal fun TextChapterLayout.collectBodyImageSrcs(contents: List<String>): Set<String> {
    val srcs = HashSet<String>()
    contents.forEach { content ->
        val matcher = AppPattern.imgPattern.matcher(content)
        while (matcher.find()) {
            matcher.group(1)?.let { srcs.add(it) }
        }
    }
    return srcs
}

/**
 * X88：把索引在册插图补入正文流。取流经 [EpubImageBridge.prepare] 走
 * `EpubFile.cacheEpubImage` 真落盘缓存；既有缓存命中时不重复解压 / 重复写盘，
 * 失败收口到可读占位行，不留白、不崩。
 */
internal suspend fun TextChapterLayout.appendEpubIndexImage(book: Book, ref: EpubImageRef) {
    when (val prepared = EpubImageBridge.prepare(book, ref)) {
        is EpubImageBridge.PreparedImage.Ready -> {
            val size = prepared.size
            if (size == null) {
                appendEpubImagePlaceholder(ref, "插图尺寸未知，暂以占位呈现")
                return
            }
            setTypeImage(
                book,
                ref.resolvedHref ?: ref.rawSrc,
                contentPaintTextHeight,
                null,
                size,
                null,
            )
        }
        is EpubImageBridge.PreparedImage.Placeholder ->
            appendEpubImagePlaceholder(ref, prepared.reason)
    }
}

/**
 * X88 / X92：可读占位行——居中标签带，标注缺失 / 失败原因与截断来源；不渲染空白块。
 *
 * 文本流分离：占位列用 [PlaceholderBandColumn]（纯绘制、非 TextBaseColumn），不调用
 * [recordParagraphLine]——占位文案不写进 ParagraphItems，不进朗读 / 检索文本流；
 * 行文本仍只占单空格，页文本串里占位位置不可见。
 */
internal suspend fun TextChapterLayout.appendEpubImagePlaceholder(ref: EpubImageRef, reason: String) {
    val bandHeight = contentPaintTextHeight * 2.4f
    prepareNextPageIfNeed(bandHeight)
    val sourceLabel = ref.rawSrc.trim().let { if (it.length > 24) it.take(24) + "…" else it }
    val label = if (sourceLabel.isBlank()) reason else "$reason · $sourceLabel"
    val line = TextLine(isImage = true)
    line.text = " "
    line.lineTop = durY + paddingTop
    line.lineBottom = durY + bandHeight + paddingTop
    line.lineBase = line.lineBottom
    val labelWidth = contentPaint.measureText(label)
    val drawWidth = labelWidth.coerceAtMost(visibleWidth * 0.8f)
    val start = absStartX + (visibleWidth - drawWidth) / 2f
    line.addColumn(
        PlaceholderBandColumn(
            start = start,
            end = start + drawWidth,
            label = label,
        )
    )
    durY += bandHeight
    pendingTextPage.addLine(line)
    calcTextLinePosition(textPages, line, stringBuilder.length)
    // 占位纯绘制：不回灌段落条目 / 页文本串，朗读与检索读不到占位文案
    stringBuilder.append(" ")
}

internal fun TextChapterLayout.measureTextSplit(
    text: String,
    widthsArray: FloatArray,
    start: Int = 0
): Pair<ArrayList<String>, ArrayList<Float>> {
    val length = text.length
    var clusterCount = 0
    for (i in start..<start + length) {
        if (widthsArray[i] > 0) clusterCount++
    }
    val widths = ArrayList<Float>(clusterCount)
    val stringList = ArrayList<String>(clusterCount)
    var i = 0
    while (i < length) {
        val clusterBaseIndex = i++
        widths.add(widthsArray[start + clusterBaseIndex])
        while (i < length && widthsArray[start + i] == 0f && !isZeroWidthChar(text[i])) {
            i++
        }
        stringList.add(text.substring(clusterBaseIndex, i))
    }
    return stringList to widths
}

/**
 * 计算段首标点悬挂宽度,不悬挂时返回0
 */
internal fun TextChapterLayout.hangingPunctuationWidth(
    text: String,
    widthsArray: FloatArray,
    isTitle: Boolean,
    isFirstLine: Boolean
): Float {
    if (!hangingPunctuation || isTitle || !isFirstLine) return 0f
    if (!HangingPunctuationRule.shouldHang(text, paragraphIndent)) return 0f
    return LineColumnLayout.hangingWidth(widthsArray, paragraphIndent.length, indentCharWidth)
}
