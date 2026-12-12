package io.legado.app.ui.book.read.page.provider

import android.graphics.Paint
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
import io.legado.app.constant.AppLog
import io.legado.app.constant.AppPattern
import io.legado.app.constant.PageAnim
import io.legado.app.core.text.layout.floatbox.FloatAlign
import io.legado.app.core.text.layout.floatbox.FloatRect
import io.legado.app.core.text.layout.footnote.NoteRef
import io.legado.app.core.text.layout.footnote.PlacedNote
import io.legado.app.core.text.layout.justify.Justifier
import io.legado.app.ui.book.read.ink.EnginePageIndexStore
import io.legado.app.ui.book.read.ink.FootnoteEntry
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.book.BookContent
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.getBookSource
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.model.ImageProvider
import io.legado.app.model.ReadBook
import io.legado.app.model.jsSource.JsSourceReview
import io.legado.app.model.localBook.EpubImageRef
import io.legado.app.ui.book.read.page.entities.TextChapter
import io.legado.app.ui.book.read.page.entities.TextLine
import io.legado.app.ui.book.read.page.entities.TextPage
import io.legado.app.ui.book.read.page.entities.column.ImageColumn
import io.legado.app.ui.book.read.page.entities.column.TextColumn
import io.legado.app.utils.dpToPx
import io.legado.app.utils.fastSum
import io.legado.app.utils.getTextWidthsCompat
import io.legado.app.utils.splitNotBlank
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.LinkedList
import kotlin.math.roundToInt
import kotlin.math.ceil
import android.util.Size
import androidx.core.text.HtmlCompat
import io.legado.app.constant.AppPattern.noWordCountRegex
import io.legado.app.data.appDb
import io.legado.app.ui.book.read.page.entities.TextLine.Companion.atLeastApi28
import io.legado.app.ui.book.read.page.entities.column.TextHtmlColumn
import io.legado.app.ui.book.read.page.provider.ChapterProvider.reviewStr
import io.legado.app.ui.book.read.page.provider.ChapterProvider.srcReplaceStr
import io.legado.app.ui.book.read.page.provider.ChapterProvider.srcReplaceChar
import io.legado.app.ui.book.read.page.provider.ChapterProvider.srcReplacementChar
import io.legado.app.utils.StringUtils
import androidx.core.text.parseAsHtml
import androidx.core.util.component1
import androidx.core.util.component2
import io.legado.app.help.TextViewTagHandler
import io.legado.app.help.TextViewTagHandler.Companion.HR_PLACE_CHAR
import io.legado.app.help.TextViewTagHandler.Companion.HR_PLACE_STR
import io.legado.app.model.analyzeRule.AnalyzeUrl.Companion.paramPattern
import io.legado.app.ui.book.read.page.entities.column.BaseColumn
import io.legado.app.ui.book.read.page.entities.column.TextBaseColumn
import io.legado.app.ui.book.read.paragraph.ParagraphItems
import io.legado.app.ui.book.read.page.provider.ChapterProvider.reviewChar
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject

class TextChapterLayout(
    scope: CoroutineScope,
    private val textChapter: TextChapter,
    private val textPages: MutableList<TextPage>,
    private val book: Book,
    private val bookContent: BookContent,
    private val saveChapterData: Boolean,
) {

    @Volatile
    private var listener: LayoutProgressListener? = textChapter

    private val paddingLeft = ChapterProvider.paddingLeft
    private val paddingRight = ChapterProvider.paddingRight
    private val paddingTop = ChapterProvider.paddingTop
    private val highlightSpacing = textChapter.highlightSpacing

    private val titlePaint = ChapterProvider.titlePaint
    private val titlePaintTextHeight = ChapterProvider.titlePaintTextHeight
    private val titlePaintFontMetrics = ChapterProvider.titlePaintFontMetrics
    private val titleNumberPaint = ChapterProvider.titleNumberPaint
    private val titleNumberPaintTextHeight = ChapterProvider.titleNumberPaintTextHeight
    private val titleNumberPaintFontMetrics = ChapterProvider.titleNumberPaintFontMetrics

    private val contentPaint = ChapterProvider.contentPaint
    private val reviewCharWidth by lazy { contentPaint.measureText(srcReplaceStr) * 1.5556f }
    private val contentPaintTextHeight = ChapterProvider.contentPaintTextHeight
    private val contentPaintFontMetrics = ChapterProvider.contentPaintFontMetrics

    private val titleTopSpacing = ChapterProvider.titleTopSpacing
    private val titleBottomSpacing = ChapterProvider.titleBottomSpacing
    private val titleNumberSpacing = ReadBookConfig.titleNumberSpacing.dpToPx()
    private val lineSpacingExtra = ChapterProvider.lineSpacingExtra
    private val titleLineSpacingExtra = ChapterProvider.titleLineSpacingExtra
    private val paragraphSpacing = ChapterProvider.paragraphSpacing

    private val visibleHeight = ChapterProvider.visibleHeight
    private val visibleWidth = ChapterProvider.visibleWidth

    private val viewWidth = ChapterProvider.viewWidth
    private val doublePage = ChapterProvider.doublePage
    private val indentCharWidth = ChapterProvider.indentCharWidth
    private val stringBuilder = StringBuilder()
    private val paragraphItems = ParagraphItems()

    private val bookChapter inline get() = textChapter.chapter
    private val displayTitle inline get() = textChapter.title
    private val chaptersSize inline get() = textChapter.chaptersSize

    private val paragraphIndent = ReadBookConfig.paragraphIndent
    private val titleMode = ReadBookConfig.titleMode
    private val useZhLayout = ReadBookConfig.useZhLayout
    private val isMiddleTitle = ReadBookConfig.isMiddleTitle
    private val isRightTitle = ReadBookConfig.isRightTitle
    private val textFullJustify = ReadBookConfig.textFullJustify
    private val hangingPunctuation = ReadBookConfig.hangingPunctuation
    private val punctuationCompressMode = ReadBookConfig.punctuationCompress
    private val punctuationCompressor = if (punctuationCompressMode.enabled) {
        PunctuationCompressor(contentPaint)
    } else {
        null
    }
    private val adaptSpecialStyle = AppConfig.adaptSpecialStyle
    private val pageAnim = book.getPageAnim()
    private val rightTitleHasReview = isRightTitle && ChapterProvider.getReviewCount(
        paragraphNum = 0,
        isTitle = true,
        chapterIndex = bookChapter.index,
    ) > 0
    private val rightTitleMayHaveReview = isRightTitle && if (
        ChapterProvider.hasReviewCountProvider(bookChapter.index)
    ) {
        rightTitleHasReview
    } else {
        ReadBook.bookSource?.let { source ->
            if (source.isJsSource()) {
                JsSourceReview.hasReviewCapability(source)
            } else {
                source.ruleReview?.configuredSummaryUrl() != null
            }
        } == true
    }
    private val rightTitleReviewInset = if (isRightTitle) {
        ReviewColumnGeometry.trailingInset(
            ChapterProvider.getReviewWidth(true),
            paddingRight.toFloat(),
            1.dpToPx().toFloat()
        )
    } else {
        0f
    }
    private val splitTitle = ChapterTitleParser.split(
        displayTitle,
        ReadBookConfig.splitChapterTitle,
        bookChapter.isVolume
    )
    private val reviewTitleOffset = if (
        titleMode != 2 || bookChapter.isVolume || !textChapter.hasBodyContent
    ) {
        if (splitTitle == null) 1 else 2
    } else {
        0
    }

    private var pendingTextPage = TextPage()

    /**
     * 引擎分页适配器：横排正文页序由 core Paginator 决定。双页列拆分口径未对齐 PageSpec，
     * 此时不启用；引擎结果非法 / 异常时同样回落旧高度阈值，掉线经 CoreEngineBridge 留痕。
     */
    private val enginePageBreaker = EnginePageBreaker(
        lineGapPx = ceil((lineSpacingExtra - 1f).coerceAtLeast(0f) * contentPaintTextHeight).toInt(),
    )
    /** 当前待落页首行在章节行序列中的序号；引擎页序号回查用。 */
    private var currentPageFirstSlot = 0
    /** 分页层掉线留痕是否已记（一章一条，避免环形留痕链被刷爆）。 */
    private var paginateTraceRecorded = false
    /**
     * 整章一次性版面计划（主分页依据）；整章 plan 在位时页界只认计划页，掉线回落引擎逐行
     * 分页器，再回落旧高度阈值。逐段断行几何只用于行内落点，不出第二套页界。
     */
    private var wholeChapterPlan: ChapterPlanBridge.ChapterPlan? = null
    /** 上一行所属计划页序号；-1 为首行 / 新页复位。 */
    private var lastPlanPageIndex = -1
    /** 本章脚注锚清单（正文注号 → 注文文本），整章计划一次取齐后下传引擎。 */
    private var chapterNotes: List<NoteRef> = emptyList()
    /** 本章脚注条目（引擎页脚回注 app 脚注列），供宿主 / 控制器登记。 */
    private var chapterNoteEntries: List<FootnoteEntry> = emptyList()
    /** X88：本章经 EpubFile 插图索引对齐后的引用；索引不可用 / 非 EPUB 时为空表。 */
    private var epubChapterImages: List<EpubImageRef> = emptyList()
    /** X88：索引装配是否降级（书缺失 / 解压解析失败）；降级后不再补入索引在册插图。 */
    private var epubIndexDegraded = false

    private var durY = 0f
    private var absStartX = paddingLeft
    private var floatArray = FloatArray(128)

    private var isCompleted = false
    private val job: Coroutine<*>

    var exception: Throwable? = null

    var channel = Channel<TextPage>(Channel.UNLIMITED)


    init {
        job = Coroutine.async(
            scope,
            start = CoroutineStart.LAZY,
            executeContext = IO
        ) {
            if (saveChapterData) {
                launch {
                    val bookSource = book.getBookSource() ?: return@launch
                    BookHelp.saveImages(bookSource, book, bookChapter, bookContent.toString())
                }
            }
            getTextChapter(book, bookChapter, displayTitle, bookContent)
        }.onError {
            exception = it
            onException(it)
        }.onCancel {
            channel.cancel()
        }.onFinally {
            isCompleted = true
        }
        job.start()
    }

    fun cancel() {
        job.cancel()
        listener = null
    }

    fun withHighlightSpacing(scope: CoroutineScope, spacing: HighlightSpacing): TextChapter =
        textChapter.copy().apply {
            this.highlightSpacing = spacing
            highlightSpacingBase = textChapter.highlightSpacingBase ?: textChapter
            createLayout(scope, book, bookContent, saveChapterData = false)
        }

    private fun chapterPosition(): Int =
        (textPages.lastOrNull()?.lines?.lastOrNull()?.run {
            chapterPosition + charSize + if (isParagraphEnd) 1 else 0
        } ?: 0) + stringBuilder.length

    /**
     * 引擎分页是否参与本页裁决。
     * 双页（[doublePage]）列拆分口径未对齐 PageSpec；引擎结果非法 / 异常时回落旧阈值。
     * 掉线一章只留痕一条，原因带掉线层与摘要，不静默回落。
     */
    private fun enginePaginationActive(): Boolean {
        if (doublePage) return false
        if (!enginePageBreaker.active()) {
            if (!paginateTraceRecorded) {
                CoreEngineBridge.recordPaginate(
                    "prepareNextPageIfNeed",
                    enginePageBreaker.lastFailure ?: "engine paginator unavailable",
                    "AppPagination",
                )
                paginateTraceRecorded = true
            }
            return false
        }
        return true
    }

    /** 整章计划是否参与本页裁决；双页双列口径未对齐 PageSpec，计划与逐行分页器一并停用。 */
    private fun planActive(): Boolean = wholeChapterPlan != null && !doublePage

    /**
     * 行落页裁决（主备）：整章计划在位时按计划页界断页，跨计划页即断；计划掉线回落引擎
     * 逐行分页器，再掉线回落旧高度阈值。计划页序逐行推进，新页首行复位不重复断。
     */
    private fun planBreakForLine(charPos: Int, slotOrdinal: Int): Boolean {
        val plan = wholeChapterPlan?.takeIf { planActive() }
        if (plan != null) {
            val page = ChapterPlanBridge.pageIndexForChar(plan, charPos)
            if (page != null) {
                val breakPage = lastPlanPageIndex >= 0 && page != lastPlanPageIndex
                lastPlanPageIndex = page
                return breakPage
            }
        }
        return enginePaginationActive() && enginePageBreaker.startsNewPage(slotOrdinal)
    }

    /** 双页双列边界绝对 x（引擎栏位裁决，含版心左沿偏移）；单页路径不调用。 */
    private fun columnBoundaryX(): Int =
        DualColumnBridge.boundaryAbsolute(
            contentWidthPx = visibleWidth,
            gutterPx = ceil(contentPaint.textSize).toInt(),
            leftPadPx = paddingLeft,
        )

    /** 把一行正文快照喂给引擎分页适配器；行高取实测 px，段首标记供分页绑定策略取用。 */
    private fun appendEngineSlot(
        text: String,
        heightPx: Float,
        paragraphStart: Boolean,
        keepWithNext: Boolean,
    ) {
        enginePageBreaker.add(
            text = text,
            heightPx = ceil(heightPx).toInt(),
            paragraphStart = paragraphStart,
            keepWithNext = keepWithNext,
            chapterIndex = bookChapter.index,
        )
    }

    private fun highlightLineInsets(start: Int, end: Int): Pair<Int, Int> {
        val padding = ceil(highlightSpacing.edgePadding(start, end)).toInt()
        // Existing page margins already provide space for the cap. Reserve only the deficit,
        // on every soft-wrapped line, so a different break cannot consume it again.
        return (padding - paddingLeft).coerceAtLeast(0) to
            (padding - paddingRight).coerceAtLeast(0)
    }

    private fun applyHighlightSpacing(column: BaseColumn, line: TextLine, position: Int,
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

    private fun onPageCompleted() {
        val textPage = pendingTextPage
        textPage.index = textPages.size
        textPage.chapterIndex = bookChapter.index
        textPage.chapterSize = chaptersSize
        textPage.title = displayTitle
        textPage.doublePage = doublePage
        textPage.paddingTop = paddingTop
        textPage.isCompleted = true
        textPage.textChapter = textChapter
        textPage.upLinesPosition()
        textPage.upRenderHeight()
        // 页序回写：整章计划页序优先，回落引擎逐行分页器；旧兜底分页记 -1。引擎页序号与
        // 起止行序号随页独立落盘，重进阅读页按引擎页序号恢复，不只靠字符偏移反解。
        if (planActive() || enginePaginationActive()) {
            val planPage = wholeChapterPlan?.takeIf { planActive() }?.let {
                ChapterPlanBridge.pageIndexForChar(it, textPage.chapterPosition)
            }
            val engineIdx = planPage ?: enginePageBreaker.pageIndex(currentPageFirstSlot) ?: -1
            textPage.enginePageIndex = engineIdx
            textPage.engineFirstSlot = currentPageFirstSlot
            textPage.engineLastSlot = enginePageBreaker.size - 1
            EnginePageIndexStore.save(
                book.bookUrl,
                EnginePageIndexStore.EnginePageMark(
                    chapterIndex = bookChapter.index,
                    enginePageIndex = engineIdx,
                    firstSlot = currentPageFirstSlot,
                    lastSlot = enginePageBreaker.size - 1,
                    chapterPos = chapterPosition(),
                    savedAt = System.currentTimeMillis(),
                ),
            )
        }
        textPages.add(textPage)
        if (ChapterProvider.hasReviewCountProvider(bookChapter.index)) {
            ChapterProvider.refreshReviewColumns(textPage, bookChapter.index)
        }
        channel.trySend(textPage)
        try {
            listener?.onLayoutPageCompleted(textPages.lastIndex, textPage)
        } catch (e: Exception) {
            e.printStackTrace()
            AppLog.put("调用布局进度监听回调出错\n${e.localizedMessage}", e)
        }
    }

    private fun onCompleted() {
        try {
            listener?.onLayoutCompleted()
        } catch (e: Exception) {
            e.printStackTrace()
            AppLog.put("调用布局进度监听回调出错\n${e.localizedMessage}", e)
        } finally {
            listener = null
            // Publish completion and paragraph items before the sole channel consumer resumes.
            channel.close()
        }
    }

    private fun onException(e: Throwable) {
        channel.close(e)
        if (e is CancellationException) {
            listener = null
            return
        }
        try {
            listener?.onLayoutException(e)
        } catch (e: Exception) {
            e.printStackTrace()
            AppLog.put("调用布局进度监听回调出错\n${e.localizedMessage}", e)
        } finally {
            listener = null
        }
    }

    /**
     * 获取拆分完的章节数据
     */
    private suspend fun getTextChapter(
        book: Book,
        bookChapter: BookChapter,
        displayTitle: String,
        bookContent: BookContent,
    ) {
        val contents = bookContent.textList
        val imageStyle = book.getImageStyle()
        val isSingleImageStyle = imageStyle.equals(Book.imgStyleSingle, true)

        // 整章一次性计划：页划分主依据。先取脚注锚清单（注号 → 注文文本），再整章合成并做
        // 覆盖校验；掉线记痕后回落引擎逐行分页器 / 旧高度阈值，不在此静默降级。
        val chapterPlainText = contents.joinToString("\n")
        chapterNotes = ChapterNoteBridge.refsOf(chapterPlainText)
        wholeChapterPlan = ChapterPlanBridge.plan(
            chapterText = chapterPlainText,
            paint = contentPaint,
            textSizePx = contentPaint.textSize,
            availableWidthPx = visibleWidth,
            pageHeightPx = visibleHeight,
            indentChars = paragraphIndent.length,
            alignMode = if (textFullJustify) Justifier.AlignMode.JUSTIFY else Justifier.AlignMode.LEFT,
            notes = chapterNotes,
            lineGapPx = (lineSpacingExtra - 1f).coerceAtLeast(0f) * contentPaint.textSize,
            chapterIndex = bookChapter.index,
        )
        wholeChapterPlan?.let { plan ->
            chapterNoteEntries = ChapterNoteBridge.entriesOf(
                plan.pages.flatMap { it.notes }
                    .map { PlacedNote(ref = it, rows = 0, oversize = false) },
            )
        }

        // X88：装配本章 EPUB 插图索引并与章节正文对齐。非 EPUB / 书缺失 / 解析失败一律收口到
        // 降级分支：不抛异常、不阻断既有正文流；索引在册插图在正文段落排完后按出现顺序补入流内。
        when (val chapterImages = EpubImageBridge.loadChapter(book, bookChapter.url)) {
            is EpubImageBridge.ChapterImages.Ready -> epubChapterImages = chapterImages.images
            EpubImageBridge.ChapterImages.NotEpub -> Unit
            is EpubImageBridge.ChapterImages.Unavailable -> {
                epubIndexDegraded = true
                AppLog.putDebug("X88 插图索引降级：${chapterImages.reason}")
            }
        }

        if (titleMode != 2 || bookChapter.isVolume || contents.isEmpty()) {
            paragraphItems.beginBlock("title:image", title = true)
            val titleLines = splitTitle?.let {
                listOf(it.first to true, it.second to false)
            } ?: displayTitle.splitNotBlank("\n").map { it to false }
            val titleImageIndex = titleLines.indexOfFirst { !it.second }.coerceAtLeast(0)
            val titleImg = bookChapter.imgUrl?.takeIf { it.isNotBlank() }
            var titleImgClick: String? = null
            var parsedTitleImgText: Char? = null
            if (titleImg != null) {
                val urlMatcher = paramPattern.matcher(titleImg)
                var style: String? = null
                var imgSize = ImageProvider.getImageSize(book, titleImg, ReadBook.bookSource)
                if (urlMatcher.find()) {
                    var width: String? = null
                    val urlOptionStr = titleImg.substring(urlMatcher.end())
                    GSON.fromJsonObject<Map<String, String>>(urlOptionStr).getOrNull()
                        ?.let { map ->
                            map.forEach { (key, value) ->
                                when (key) {
                                    "style" -> style = value
                                    "width" -> width = value
                                    "click" -> titleImgClick = value
                                }
                            }
                        }
                    width?.let { widthValue ->
                        if (widthValue.endsWith("%")) {
                            widthValue.dropLast(1).toIntOrNull()?.let { percentage ->
                                val imgWidth = visibleWidth * percentage / 100
                                val (sizeHeight, sizeWidth) = imgSize
                                imgSize = Size(imgWidth, sizeHeight * imgWidth / sizeWidth)
                            }
                        } else {
                            widthValue.toIntOrNull()?.let { width ->
                                val (sizeHeight, sizeWidth) = imgSize
                                imgSize = Size(width, sizeHeight * width / sizeWidth)
                            }
                        }
                    }
                }
                if (style == null) {
                    style = if (imgSize.width < 80 && imgSize.height < 80) {
                        "text"
                    } else {
                        imageStyle
                    }
                }
                when (style) {
                    "text" -> parsedTitleImgText = srcReplaceChar
                    "TEXT" -> parsedTitleImgText = reviewChar
                    else -> setTypeImage(
                        book,
                        titleImg,
                        contentPaintTextHeight,
                        style,
                        imgSize,
                        titleImgClick,
                        isTitle = true
                    )
                }
            }
            val titleImgText = parsedTitleImgText
            //标题非隐藏
            titleLines.forEachIndexed { lineIndex, (text, isTitleNumber) ->
                paragraphItems.beginBlock("title:$lineIndex", title = true)
                val srcList = LinkedList<String>()
                val clickList = LinkedList<String?>()
                if (lineIndex == titleImageIndex && titleImg != null && titleImgText != null) {
                    srcList.add(titleImg)
                    clickList.add(titleImgClick)
                }
                setTypeText(
                    book,
                    if (lineIndex == titleImageIndex && titleImgText != null) {
                        text + titleImgText
                    } else {
                        text
                    },
                    if (isTitleNumber) titleNumberPaint else titlePaint,
                    if (isTitleNumber) titleNumberPaintTextHeight else titlePaintTextHeight,
                    if (isTitleNumber) titleNumberPaintFontMetrics else titlePaintFontMetrics,
                    imageStyle,
                    srcList = srcList,
                    clickList = clickList,
                    isTitle = true,
                    isTitleNumber = isTitleNumber,
                    emptyContent = contents.isEmpty(),
                    isVolumeTitle = bookChapter.isVolume
                )
                pendingTextPage.lines.lastOrNull()?.let { titleLine ->
                    titleLine.isParagraphEnd = true
                    if (rightTitleHasReview) {
                        ChapterProvider.appendReviewColumnIfNeeded(
                            titleLine,
                            chapterIndex = bookChapter.index,
                        )
                    }
                }
                if (isTitleNumber) durY += titleNumberSpacing
                stringBuilder.append("\n")
            }
            durY += titleBottomSpacing

            // 如果是单图模式且当前页有内容，强制分页
            if (isSingleImageStyle && pendingTextPage.lines.isNotEmpty() && contents.isNotEmpty()) {
                prepareNextPageIfNeed()
            }
        }
        textChapter.layoutTitleLength =
            textPages.sumOf { it.text.length } + stringBuilder.length

        val isTextImageStyle = imageStyle.equals(Book.imgStyleText, true)

        val sb = StringBuffer()
        var isSetTypedImage = false
        var wordCount = 0
        contents.forEachIndexed { contentIndex, content ->
            paragraphItems.beginBlock("body:$contentIndex")
            currentCoroutineContext().ensureActive()
            if (adaptSpecialStyle) {
                val text = content.trim()
                if (text == "[newpage]") {
                    prepareNextPageIfNeed()
                    return@forEachIndexed
                } else if (text.startsWith("<usehtml>")) {
                    val endInt = text.lastIndexOf("<")
                    if (endInt > 9) {
                        setTypeHtml(imageStyle, book, text.substring(9, endInt))
                        return@forEachIndexed
                    }
                }
            }
            var text = content.replace(srcReplaceChar, srcReplacementChar)
            if (isTextImageStyle) {
                //图片样式为文字嵌入类型
                val srcList = LinkedList<String>()
                sb.setLength(0)
                val matcher = AppPattern.imgPattern.matcher(text)
                while (matcher.find()) {
                    matcher.group(1)?.let { src ->
                        srcList.add(src)
                        matcher.appendReplacement(sb, srcReplaceStr)
                    }
                }
                matcher.appendTail(sb)
                text = sb.toString()
                wordCount += text.replace(noWordCountRegex,"").length
                setTypeText(
                    book,
                    text,
                    contentPaint,
                    contentPaintTextHeight,
                    contentPaintFontMetrics,
                    imageStyle,
                    srcList = srcList,
                    clickList = null
                )
            } else {
                if (isSingleImageStyle && isSetTypedImage) {
                    isSetTypedImage = false
                    prepareNextPageIfNeed()
                }
                var start = 0
                val srcList = LinkedList<String>()
                val clickList = LinkedList<String?>()
                sb.setLength(0)
                var isFirstLine = true
                if (content.contains("<img")) {
                    val matcher = AppPattern.imgPattern.matcher(text)
                    while (matcher.find()) {
                        currentCoroutineContext().ensureActive()
                        val imgSrc = matcher.group(1)!!
                        var style: String? = null
                        var click: String? = null
                        var imgSize = ImageProvider.getImageSize(book, imgSrc, ReadBook.bookSource)
                        val urlMatcher = paramPattern.matcher(imgSrc)
                        if (urlMatcher.find()) {
                            var width: String? = null
                            val urlOptionStr = imgSrc.substring(urlMatcher.end())
                            GSON.fromJsonObject<Map<String, String>>(urlOptionStr).getOrNull()?.let { map ->
                                map.forEach { (key, value) ->
                                    when (key) {
                                        "style" -> style = value
                                        "width" -> width = value
                                        "click" -> click = value
                                    }
                                }
                            }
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
                        }
                        if (style == null) {
                            style = if (imgSize.width < 80 && imgSize.height < 80) {
                                "text"
                            } else {
                                imageStyle
                            }
                        }
                        if (start < matcher.start()) {
                            sb.append(text.subSequence(start, matcher.start()))
                        }
                        when (style) {
                            "TEXT" -> {
                                sb.append(reviewChar)
                                srcList.add(imgSrc)
                                clickList.add(click)
                            }
                            "text" -> {
                                sb.append(srcReplaceChar)
                                srcList.add(imgSrc)
                                clickList.add(click)
                            }
                            else -> {
                                val textBefore = sb.toString()
                                if (textBefore.isNotBlank()) {
                                    wordCount += textBefore.replace(noWordCountRegex, "").length
                                    setTypeText(
                                        book,
                                        sb.toString(),
                                        contentPaint,
                                        contentPaintTextHeight,
                                        contentPaintFontMetrics,
                                        "TEXT",
                                        isFirstLine = isFirstLine,
                                        srcList = srcList,
                                        clickList = clickList
                                    )
                                    sb.setLength(0)
                                    isFirstLine = false
                                }
                                setTypeImage(
                                    book,
                                    imgSrc,
                                    contentPaintTextHeight,
                                    style,
                                    imgSize,
                                    click
                                )
                                isSetTypedImage = true
                            }
                        }
                        start = matcher.end()
                    }
                }
                if (start < content.length) {
                    if (isSingleImageStyle && isSetTypedImage) {
                        isSetTypedImage = false
                        prepareNextPageIfNeed()
                    }
                    val textAfter = content.subSequence(start, content.length)
                    sb.append(textAfter)
                }
                text = sb.toString()
                if (text.isNotBlank()) {
                    wordCount += text.replace(noWordCountRegex,"").length
                    setTypeText(
                        book,
                        text,
                        contentPaint,
                        contentPaintTextHeight,
                        contentPaintFontMetrics,
                        "TEXT",
                        isFirstLine = isFirstLine,
                        srcList = srcList,
                        clickList = clickList
                    )
                }
            }
            pendingTextPage.lines.lastOrNull()?.let { line ->
                line.isParagraphEnd = true
                ChapterProvider.appendReviewColumnIfNeeded(
                    line,
                    chapterIndex = bookChapter.index,
                )
            }
            stringBuilder.append("\n")
        }
        // X88：索引在册但正文 HTML 未保留的插图（SVG <image> 被格式化剥离等）按文档内出现顺序
        // 补入正文流；已在正文流内的 <img> 由既有 X17 图文绕排路径渲染，此处不重复入流。
        if (!epubIndexDegraded) {
            val bodyImageSrcs = collectBodyImageSrcs(contents)
            epubChapterImages.forEach { ref ->
                val alreadyInBody = ref.rawSrc in bodyImageSrcs ||
                    (ref.resolvedHref != null && ref.resolvedHref in bodyImageSrcs)
                if (!alreadyInBody) appendEpubIndexImage(book, ref)
            }
        }
        if (saveChapterData) {
            val chapterWordCount = StringUtils.wordCountFormat(wordCount.toString())
            bookChapter.wordCount = chapterWordCount
            appDb.bookChapterDao.upWordCount(bookChapter.bookUrl, bookChapter.url, chapterWordCount)
        }
        val textPage = pendingTextPage
        val endPadding = 20.dpToPx()
        val durYPadding = durY + endPadding
        if (textPage.height < durYPadding) {
            textPage.height = durYPadding
        } else {
            textPage.height += endPadding
        }
        textPage.text = stringBuilder.toString()
        currentCoroutineContext().ensureActive()
        onPageCompleted()
        textChapter.paragraphItems = paragraphItems.build(
            textPages.lastOrNull()?.let { page ->
                page.lines.firstOrNull()?.chapterPosition?.plus(page.charSize)
            } ?: 0
        )
        onCompleted()
    }

    /**
     * 排版图片
     */
    private suspend fun setTypeImage(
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
     * 排版html样式
     */
    private suspend fun setTypeHtml(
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
            val lineHeight = mLineBottom - mLineTop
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
                            linkUrl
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
    private suspend fun layoutCoreHtmlLines(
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
            val lineHeight = coreHtmlLineHeight(chapterStart, lineStart, lineEnd)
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
                                (absStartX + wrapRight - paddingRight).toFloat(),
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
    private fun justifyHtmlLine(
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

    private fun extractTextSize(spanned: Spanned, index: Int, defaultSize: Float): Float {
        val relativeSpans = spanned.getSpans(index, index + 1, RelativeSizeSpan::class.java)
        // 如果有 RelativeSizeSpan，基于基准大小计算
        relativeSpans.firstOrNull()?.let { span ->
            return defaultSize * span.sizeChange
        }
//        val sizeSpans = spanned.getSpans(index, index + 1, AbsoluteSizeSpan::class.java)
//        sizeSpans.firstOrNull()?.let { span ->
//            return span.size.toFloat()
//        }
        return defaultSize
    }

    private fun extractTextColor(spanned: Spanned, index: Int): Int? {
        val foregroundSpans = spanned.getSpans(index, index + 1, ForegroundColorSpan::class.java)
        return foregroundSpans.firstOrNull()?.foregroundColor
    }

    private fun extractLinkUrl(spanned: Spanned, index: Int): String? {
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
    private fun collectHtmlParagraphAlign(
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
    private suspend fun collectFloatRects(spanned: Spanned, layoutWidth: Int): List<FloatRect> {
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
    private fun coreHtmlLineHeight(chapterStart: Int, lineStart: Int, lineEnd: Int): Float {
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


    /**
     * 排版文字
     */
    @Suppress("DEPRECATION")
    private suspend fun setTypeText(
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

    private fun recordParagraphLine(line: TextLine) {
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

    /** X88：扫正文段落里既有 `<img src>`，返回原文 src 集合，用于索引插图去重，避免重复入流。 */
    private fun collectBodyImageSrcs(contents: List<String>): Set<String> {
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
    private suspend fun appendEpubIndexImage(book: Book, ref: EpubImageRef) {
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
    private suspend fun appendEpubImagePlaceholder(ref: EpubImageRef, reason: String) {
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

    private fun recordHtmlSource(spanned: Spanned) {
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

    private fun calcTextLinePosition(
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

    /**
     * 计算段首标点悬挂宽度,不悬挂时返回0
     */
    private fun hangingPunctuationWidth(
        text: String,
        widthsArray: FloatArray,
        isTitle: Boolean,
        isFirstLine: Boolean
    ): Float {
        if (!hangingPunctuation || isTitle || !isFirstLine) return 0f
        if (!HangingPunctuationRule.shouldHang(text, paragraphIndent)) return 0f
        return LineColumnLayout.hangingWidth(widthsArray, paragraphIndent.length, indentCharWidth)
    }

    /**
     * 有缩进,两端对齐
     */
    private suspend fun addCharsToLineFirst(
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
    private fun applyJustify(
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
    private suspend fun addCharsToLineMiddle(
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
    private suspend fun addCharsToLineNatural(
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
    private suspend fun addCoreGeomLine(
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
    private fun applyCoreJustify(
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
    private suspend fun addCharToLine(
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
    private fun exceed(absStartX: Int, textLine: TextLine, words: List<String>, lineWidth: Int) {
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

    private suspend fun prepareNextPageIfNeed(requestHeight: Float = -1f) {
        if (requestHeight > visibleHeight || requestHeight == -1f) {
            val textPage = pendingTextPage
            // 双页的 durY 不正确，可能会小于实际高度
            if (textPage.height < durY) {
                textPage.height = durY
            }
            if (doublePage && DualColumnBridge.isLeftColumn(absStartX.toFloat(), columnBoundaryX())) {
                //当前页面左列结束
                textPage.leftLineSize = textPage.lineSize
                absStartX = columnBoundaryX()
            } else {
                //当前页面结束,设置各种值
                if (textPage.leftLineSize == 0) {
                    textPage.leftLineSize = textPage.lineSize
                }
                textPage.text = stringBuilder.toString()
                currentCoroutineContext().ensureActive()
                onPageCompleted()
                //新建页面
                pendingTextPage = TextPage()
                currentPageFirstSlot = enginePageBreaker.size
                lastPlanPageIndex = -1
                stringBuilder.clear()
                absStartX = paddingLeft
            }
            durY = 0f
        }
    }

    private fun allocateFloatArray(size: Int): FloatArray {
        if (size > floatArray.size) {
            floatArray = FloatArray(size)
        }
        return floatArray
    }

    private fun measureTextSplit(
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

    private fun isZeroWidthChar(char: Char): Boolean {
        val code = char.code
        // ZWJ stays in its glyph cluster; drawing the following emoji separately creates overlap.
        return code == 8203 || code == 8204 || code == 8288
    }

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
