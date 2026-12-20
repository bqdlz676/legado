package io.legado.app.ui.book.read.page.provider

import androidx.core.util.component1
import androidx.core.util.component2
import io.legado.app.constant.AppLog
import io.legado.app.constant.AppPattern
import io.legado.app.core.text.layout.footnote.NoteRef
import io.legado.app.core.text.layout.footnote.PlacedNote
import io.legado.app.core.text.layout.justify.Justifier
import io.legado.app.ui.book.read.ink.EnginePageIndexStore
import io.legado.app.ui.book.read.ink.FootnoteEntry
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.appDb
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
import io.legado.app.ui.book.read.page.entities.TextPage
import io.legado.app.ui.book.read.paragraph.ParagraphItems
import io.legado.app.utils.dpToPx
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.StringUtils
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.LinkedList
import kotlin.math.ceil
import android.util.Size
import io.legado.app.constant.AppPattern.noWordCountRegex
import io.legado.app.ui.book.read.page.provider.ChapterProvider.reviewChar
import io.legado.app.ui.book.read.page.provider.ChapterProvider.srcReplaceChar
import io.legado.app.ui.book.read.page.provider.ChapterProvider.srcReplaceStr
import io.legado.app.ui.book.read.page.provider.ChapterProvider.srcReplacementChar
import io.legado.app.model.analyzeRule.AnalyzeUrl.Companion.paramPattern

/**
 * 章节排版装配门面：持有章节排版状态、协程任务与对外 API；HTML 分支见
 * [TextChapterLayoutHtmlStrategy]，纯文本分支见 [TextChapterLayoutTextStrategy]，
 * 双分支共用的行/列映射与悬挂规则见 [TextChapterLayoutCommon]。
 */
class TextChapterLayout(
    scope: CoroutineScope,
    private val textChapter: TextChapter,
    internal val textPages: MutableList<TextPage>,
    internal val book: Book,
    private val bookContent: BookContent,
    private val saveChapterData: Boolean,
) {

    @Volatile
    private var listener: LayoutProgressListener? = textChapter

    internal val paddingLeft = ChapterProvider.paddingLeft
    internal val paddingRight = ChapterProvider.paddingRight
    internal val paddingTop = ChapterProvider.paddingTop
    internal val highlightSpacing = textChapter.highlightSpacing

    private val titlePaint = ChapterProvider.titlePaint
    private val titlePaintTextHeight = ChapterProvider.titlePaintTextHeight
    private val titlePaintFontMetrics = ChapterProvider.titlePaintFontMetrics
    private val titleNumberPaint = ChapterProvider.titleNumberPaint
    private val titleNumberPaintTextHeight = ChapterProvider.titleNumberPaintTextHeight
    private val titleNumberPaintFontMetrics = ChapterProvider.titleNumberPaintFontMetrics

    internal val contentPaint = ChapterProvider.contentPaint
    internal val reviewCharWidth by lazy { contentPaint.measureText(srcReplaceStr) * 1.5556f }
    internal val contentPaintTextHeight = ChapterProvider.contentPaintTextHeight
    internal val contentPaintFontMetrics = ChapterProvider.contentPaintFontMetrics

    internal val titleTopSpacing = ChapterProvider.titleTopSpacing
    private val titleBottomSpacing = ChapterProvider.titleBottomSpacing
    private val titleNumberSpacing = ReadBookConfig.titleNumberSpacing.dpToPx()
    internal val lineSpacingExtra = ChapterProvider.lineSpacingExtra
    internal val titleLineSpacingExtra = ChapterProvider.titleLineSpacingExtra
    internal val paragraphSpacing = ChapterProvider.paragraphSpacing

    internal val visibleHeight = ChapterProvider.visibleHeight
    internal val visibleWidth = ChapterProvider.visibleWidth

    private val viewWidth = ChapterProvider.viewWidth
    internal val doublePage = ChapterProvider.doublePage
    internal val indentCharWidth = ChapterProvider.indentCharWidth
    internal val stringBuilder = StringBuilder()
    internal val paragraphItems = ParagraphItems()

    internal val bookChapter inline get() = textChapter.chapter
    private val displayTitle inline get() = textChapter.title
    private val chaptersSize inline get() = textChapter.chaptersSize

    internal val paragraphIndent = ReadBookConfig.paragraphIndent
    private val titleMode = ReadBookConfig.titleMode
    internal val useZhLayout = ReadBookConfig.useZhLayout
    internal val isMiddleTitle = ReadBookConfig.isMiddleTitle
    internal val isRightTitle = ReadBookConfig.isRightTitle
    internal val textFullJustify = ReadBookConfig.textFullJustify
    internal val hangingPunctuation = ReadBookConfig.hangingPunctuation
    internal val punctuationCompressMode = ReadBookConfig.punctuationCompress
    internal val punctuationCompressor = if (punctuationCompressMode.enabled) {
        PunctuationCompressor(contentPaint)
    } else {
        null
    }
    private val adaptSpecialStyle = AppConfig.adaptSpecialStyle
    internal val pageAnim = book.getPageAnim()
    internal val rightTitleHasReview = isRightTitle && ChapterProvider.getReviewCount(
        paragraphNum = 0,
        isTitle = true,
        chapterIndex = bookChapter.index,
    ) > 0
    internal val rightTitleMayHaveReview = isRightTitle && if (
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
    internal val rightTitleReviewInset = if (isRightTitle) {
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
    internal val reviewTitleOffset = if (
        titleMode != 2 || bookChapter.isVolume || !textChapter.hasBodyContent
    ) {
        if (splitTitle == null) 1 else 2
    } else {
        0
    }

    internal var pendingTextPage = TextPage()

    /**
     * 引擎分页适配器：横排正文页序由 core Paginator 决定。双页列拆分口径未对齐 PageSpec，
     * 此时不启用；引擎结果非法 / 异常时同样回落旧高度阈值，掉线经 CoreEngineBridge 留痕。
     */
    internal val enginePageBreaker = EnginePageBreaker(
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
    internal var chapterNotes: List<NoteRef> = emptyList()
    /** 本章脚注条目（引擎页脚回注 app 脚注列），供宿主 / 控制器登记。 */
    private var chapterNoteEntries: List<FootnoteEntry> = emptyList()
    /** X88：本章经 EpubFile 插图索引对齐后的引用；索引不可用 / 非 EPUB 时为空表。 */
    private var epubChapterImages: List<EpubImageRef> = emptyList()
    /** X88：索引装配是否降级（书缺失 / 解压解析失败）；降级后不再补入索引在册插图。 */
    private var epubIndexDegraded = false

    internal var durY = 0f
    internal var absStartX = paddingLeft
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

    internal fun chapterPosition(): Int =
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
    internal fun planBreakForLine(charPos: Int, slotOrdinal: Int): Boolean {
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
    internal fun columnBoundaryX(): Int =
        DualColumnBridge.boundaryAbsolute(
            contentWidthPx = visibleWidth,
            gutterPx = ceil(contentPaint.textSize).toInt(),
            leftPadPx = paddingLeft,
        )

    /** 把一行正文快照喂给引擎分页适配器；行高取实测 px，段首标记供分页绑定策略取用。 */
    internal fun appendEngineSlot(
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
            AppLog.put("调用布局进度监听回调出错\n${e.localizedMessage}", e)
        }
    }

    private fun onCompleted() {
        try {
            listener?.onLayoutCompleted()
        } catch (e: Exception) {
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

    internal suspend fun prepareNextPageIfNeed(requestHeight: Float = -1f) {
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

    internal fun allocateFloatArray(size: Int): FloatArray {
        if (size > floatArray.size) {
            floatArray = FloatArray(size)
        }
        return floatArray
    }
}
