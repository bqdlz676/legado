package io.legado.app.ui.book.read.page

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.PopupWindow
import io.legado.app.R
import io.legado.app.core.data.source.DegradationLog
import io.legado.app.core.data.source.MapAssetSource
import io.legado.app.core.lexicon.unresolved.PendingSpan
import io.legado.app.core.lexicon.unresolved.TerminalState
import io.legado.app.core.lexicon.unresolved.UnresolvedEntry
import io.legado.app.core.lexicon.unresolved.UnresolvedLedgerReader
import io.legado.app.core.lexicon.unresolved.UnresolvedReconciler
import io.legado.app.core.lexicon.unresolved.UnresolvedSegmentKind
import io.legado.app.core.text.glossary.GlossaryScanner
import io.legado.app.core.text.glossary.wire.GlossaryWiring
import io.legado.app.data.entities.BookHighlight
import io.legado.app.data.entities.Bookmark
import io.legado.app.help.book.isPdf
import io.legado.app.help.chrono.Chronology
import io.legado.app.help.ChineseDict
import io.legado.app.help.AllusionDict
import io.legado.app.help.EnDict
import io.legado.app.help.HanConv
import io.legado.app.help.HighlightMatcher
import io.legado.app.help.HighlightRuleMatcher
import io.legado.app.help.HighlightStyle
import io.legado.app.help.HighlightWire
import io.legado.app.help.book.isOnLineTxt
import io.legado.app.help.config.AppConfig
import io.legado.app.model.ReadBook
import io.legado.app.model.isForBook
import io.legado.app.ui.association.OpenUrlConfirmActivity
import io.legado.app.ui.book.read.page.delegate.PageDelegate
import io.legado.app.ui.highlight.CrossPageHighlightState
import io.legado.app.ui.book.read.page.entities.TextLine
import io.legado.app.ui.book.read.page.entities.TextPage
import io.legado.app.ui.book.read.page.entities.TextPos
import io.legado.app.ui.book.read.page.entities.column.BaseColumn
import io.legado.app.ui.book.read.page.entities.column.ButtonColumn
import io.legado.app.ui.book.read.page.entities.column.TextHtmlColumn
import io.legado.app.ui.book.read.page.entities.column.ImageColumn
import io.legado.app.ui.book.read.page.entities.column.ReviewColumn
import io.legado.app.ui.book.read.page.entities.column.TextBaseColumn
import io.legado.app.ui.book.read.page.entities.column.TextColumn
import io.legado.app.ui.book.read.page.provider.ChapterProvider
import io.legado.app.ui.book.read.page.provider.TextPageFactory
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.utils.activity
import io.legado.app.utils.dpToPx
import io.legado.app.utils.getCompatColor
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import java.util.IdentityHashMap
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/**
 * 阅读内容视图
 */
class ContentTextView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private var charBubble: PopupWindow? = null
    private val allusionCache = IdentityHashMap<TextPage, Map<TextLine, List<AllusionDict.Hit>>>()
    private val allusionPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x80567A46.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.3f * resources.displayMetrics.density
        }
    }
    /** 待考标注按页缓存：行 → 待考区间 + 主表扫描截断标记；与典故缓存同口径，翻页超限整表清空。 */
    private class PendingPageMarks(
        val spans: Map<TextLine, List<PendingSpan>>,
        val truncated: Boolean,
    )
    private val pendingCache = IdentityHashMap<TextPage, PendingPageMarks>()
    /** 待考虚线笔：原型口径 1.5px 虚线（rust #b4552d），常驻可见，区别于点按气泡。 */
    private val pendingPaint by lazy {
        val density = resources.displayMetrics.density
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(255, 180, 85, 45)
            style = Paint.Style.STROKE
            strokeWidth = 1.3f * density
            pathEffect = DashPathEffect(floatArrayOf(4f * density, 3f * density), 0f)
        }
    }
    /** 待考「?」角标圆牌底色（同虚线色）。 */
    private val pendingBadgePaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(255, 180, 85, 45)
            style = Paint.Style.FILL
        }
    }
    /** 角标白字「?」：居中压在圆牌上。 */
    private val pendingBadgeTextPaint by lazy {
        TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9f * resources.displayMetrics.density
            textAlign = Paint.Align.CENTER
        }
    }
    var selectAble = AppConfig.textSelectAble
    val selectedPaint by lazy {
        Paint().apply {
            color = context.getCompatColor(R.color.btn_bg_press_2)
            style = Paint.Style.FILL
        }
    }
    private var callBack: CallBack
    private val visibleRect = ChapterProvider.visibleRect
    val selectStart = TextPos(0, -1, -1)
    private val selectEnd = TextPos(0, -1, -1)
    var textPage: TextPage = TextPage()
        private set
    var isMainView = false
    var longScreenshot = false
    var reverseStartCursor = false
    var reverseEndCursor = false

    //滚动参数
    private val pageFactory get() = callBack.pageFactory
    private val pageDelegate get() = callBack.pageDelegate
    private var pageOffset = 0
    private var autoPager: AutoPager? = null
    private var isScroll = false
    private val renderRunnable by lazy { Runnable { preRenderPage() } }
    private var lastClickTime = 0L
    private var doubleClick = false
    private data class HighlightTapTarget(val id: Long, val start: Int, val end: Int, val manual: Boolean)
    private var highlightTapTarget: HighlightTapTarget? = null
    private var highlightTapPage: TextPage? = null
    private var highlightTapTime = 0L
    private var highlightTapX = 0f
    private var highlightTapY = 0f
    // W899/W911: 可视窗口内跨页高亮片段的合并终态，按 Range 分组保留；供批注 / 摘录路径
    // 按高亮区间读取各自的跨页直拼全文与缺口页。同窗多组并存时后组不再覆盖先组终态。
    private var crossPageHighlights: Map<HighlightMatcher.Range, CrossPageHighlightState> = emptyMap()

    /**
     * 可视窗口内全部跨页高亮终态（Range → 三态之一）；无跨页组时返空 Map。
     * 批注 / 摘录路径优先用 [crossPageHighlightState] 按目标 Range 查询，不要遍历取末位。
     */
    internal fun crossPageHighlightStates(): Map<HighlightMatcher.Range, CrossPageHighlightState> =
        crossPageHighlights

    /** 按目标 Range 取跨页终态；该 Range 无跨页组（单片 / 未命中）返 null。 */
    internal fun crossPageHighlightState(range: HighlightMatcher.Range): CrossPageHighlightState? =
        crossPageHighlights[range]
    private val highlightDoubleTapSlop = ViewConfiguration.get(context).scaledDoubleTapSlop
    internal fun cancelHighlightTap() { highlightTapTarget = null; highlightTapPage = null }
    private val pdfZoom: PdfZoom?
        get() = (parent?.parent?.parent as? ReadView)?.pdfZoom
    private var pdfRenderer: PdfZoomRenderer? = null
    internal val pdfRenderedPixelCount: Int get() = pdfRenderer?.renderedPixelCount ?: 0
    internal val pdfRenderCount: Int get() = pdfRenderer?.renderCount ?: 0
    internal val pdfRenderedPages: List<Int> get() = pdfRenderer?.renderedPages.orEmpty()

    internal fun closePdfRenderer() {
        pdfRenderer?.close()
        pdfRenderer = null
    }

    override fun onDetachedFromWindow() {
        cancelHighlightTap()
        closePdfRenderer()
        super.onDetachedFromWindow()
    }

    //绘制图片的paint
    val imagePaint by lazy {
        Paint().apply {
            isAntiAlias = AppConfig.useAntiAlias
        }
    }

    init {
        callBack = activity as CallBack
    }

    /**
     * 设置内容
     */
    fun setContent(textPage: TextPage) {
        cancelHighlightTap()
        this.textPage = textPage
        upHighlight()
        // 非滑动翻页动画需要同步重绘，不然翻页可能会出现闪烁
        if (isScroll) {
            postInvalidate()
        } else {
            invalidate()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (!isMainView) return
        ChapterProvider.upViewSize(w, h)
        textPage.format()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        autoPager?.onDraw(canvas)
        if (longScreenshot) {
            canvas.translate(0f, scrollY.toFloat())
        }
        check(!visibleRect.isEmpty) { "visibleRect 为空" }
        // Capsule backgrounds may extend into either page margin. Keep the shared
        // visibleRect unchanged: PDF zoom and reading positions still use its bounds.
        canvas.clipRect(0f, visibleRect.top, visibleRect.right, visibleRect.bottom)
        val zoom = pdfZoom?.takeIf { it.isEnabled() && !longScreenshot }
        if (zoom != null) {
            zoom.setBounds(visibleRect)
            val saved = canvas.save()
            zoom.transform(canvas)
            drawPage(canvas)
            canvas.restoreToCount(saved)
            if (isMainView && zoom.scale > 1f && ReadBook.book?.isPdf == true) {
                val pages = mutableListOf(textPage to relativeOffset(0))
                if (callBack.isScroll && pageFactory.hasNext()) {
                    pages.add(relativePage(1) to relativeOffset(1))
                    if (pageFactory.hasNextPlus()) pages.add(relativePage(2) to relativeOffset(2))
                }
                if (!zoom.isInteracting) {
                    val renderer = pdfRenderer ?: PdfZoomRenderer(this).also { pdfRenderer = it }
                    ReadBook.book?.let { renderer.draw(canvas, it, zoom, pages) }
                }
            } else if (pdfRenderer != null) {
                closePdfRenderer()
            }
        } else {
            closePdfRenderer()
            drawPage(canvas)
        }
    }

    /**
     * 绘制页面
     */
    private fun drawPage(canvas: Canvas) {
        var relativeOffset = relativeOffset(0)
        textPage.draw(this, canvas, relativeOffset)
        drawAllusions(canvas, textPage, relativeOffset)
        drawPending(canvas, textPage, relativeOffset)
        if (!callBack.isScroll) return
        //滚动翻页
        if (!pageFactory.hasNext()) return
        val textPage1 = relativePage(1)
        relativeOffset += textPage.height
        textPage1.draw(this, canvas, relativeOffset)
        drawAllusions(canvas, textPage1, relativeOffset)
        drawPending(canvas, textPage1, relativeOffset)
        if (!pageFactory.hasNextPlus()) return
        relativeOffset += textPage1.height
        if (relativeOffset < ChapterProvider.visibleHeight) {
            val textPage2 = relativePage(2)
            textPage2.draw(this, canvas, relativeOffset)
            drawAllusions(canvas, textPage2, relativeOffset)
            drawPending(canvas, textPage2, relativeOffset)
        }
    }

    /** 正文中命中的典故词，在字下画一道细线 */
    private fun drawAllusions(canvas: Canvas, page: TextPage, offset: Float) {
        if (page.lines.isEmpty()) return
        val hits = allusionCache[page] ?: run {
            if (allusionCache.size > 8) allusionCache.clear()
            val map = HashMap<TextLine, List<AllusionDict.Hit>>()
            for (line in page.lines) {
                val t = line.text
                if (t.length < 2) continue
                val h = AllusionDict.match(context, t)
                if (h.isNotEmpty()) map[line] = h
            }
            allusionCache[page] = map
            map
        }
        if (hits.isEmpty()) return
        val dy = 2.5f * resources.displayMetrics.density
        for ((line, list) in hits) {
            val y = line.lineBottom + offset + dy
            for (h in list) {
                val c1 = line.getColumn(h.start) as? TextColumn ?: continue
                val c2 = line.getColumn(h.end - 1) as? TextColumn ?: continue
                canvas.drawLine(c1.start, y, c2.end, y, allusionPaint)
            }
        }
    }

    /** 单行对账结果：[spans] 待考区间；[truncated] 为主表扫描预算截断标记，透传标注层。 */
    private class LinePending(
        val spans: List<PendingSpan>,
        val truncated: Boolean,
    )

    /**
     * 单行待考区间：core 对账薄层出「已解 / 待考 / 纯文本」分段，本层只取 PENDING 段。
     * 既有典故细线已覆盖的区间不重复挂待考记号（已解口径交既有链路）；对账异常按空序列回落。
     */
    private fun reconcileLine(line: TextLine): LinePending {
        val text = line.text
        if (text.length < 2) return LinePending(emptyList(), false)
        val result = runCatching {
            UnresolvedReconciler.reconcile(text, glossaryScanner, unresolvedReader)
        }.getOrNull() ?: return LinePending(emptyList(), false)
        val pending = result.segments
            .filter { it.kind == UnresolvedSegmentKind.PENDING }
            .mapNotNull { it.pending }
        val allusionRanges = AllusionDict.match(context, text)
            .map { it.start until it.end }
        val filtered = if (allusionRanges.isEmpty()) pending else pending.filter { span ->
            allusionRanges.none { span.start < it.last + 1 && it.first < span.end }
        }
        return LinePending(filtered, result.truncated)
    }

    /**
     * 待考条目常驻标注：词下虚线 + 词尾「?」圆牌角标。常驻可见，与点按气泡并存，
     * 不替代既有点按链路；台账 / 扫描器缺件时整行不画，不崩。
     */
    private fun drawPending(canvas: Canvas, page: TextPage, offset: Float) {
        if (page.lines.isEmpty()) return
        val marks = pendingCache[page] ?: run {
            if (pendingCache.size > 8) pendingCache.clear()
            val map = HashMap<TextLine, List<PendingSpan>>()
            var truncated = false
            for (line in page.lines) {
                val linePending = reconcileLine(line)
                truncated = truncated || linePending.truncated
                if (linePending.spans.isNotEmpty()) map[line] = linePending.spans
            }
            val pageMarks = PendingPageMarks(map, truncated)
            pendingCache[page] = pageMarks
            pageMarks
        }
        if (marks.spans.isEmpty()) return
        val density = resources.displayMetrics.density
        val dy = 2.5f * density
        val badgeRadius = 5f * density
        for ((line, list) in marks.spans) {
            val y = line.lineBottom + offset + dy
            for (span in list) {
                val c1 = line.getColumn(span.start) as? TextColumn ?: continue
                val c2 = line.getColumn(span.end - 1) as? TextColumn ?: continue
                canvas.drawLine(c1.start, y, c2.end, y, pendingPaint)
                // 词尾「?」角标：圆牌对齐行高中线，白字居中。
                val badgeX = c2.end + badgeRadius
                val badgeY = line.lineTop + offset + line.height / 2f
                canvas.drawCircle(badgeX, badgeY, badgeRadius, pendingBadgePaint)
                canvas.drawText(
                    "?",
                    badgeX,
                    badgeY + pendingBadgeTextPaint.textSize * 0.35f,
                    pendingBadgeTextPaint,
                )
            }
        }
    }

    /** 从行文本里取出包含 pos 的英文单词 */
    private fun englishWordAt(text: String, pos: Int): String? {
        if (pos !in text.indices) return null
        fun isWordChar(c: Char) = c.isLetter() || c == '\'' || c == '-'
        if (!isWordChar(text[pos])) return null
        var s = pos
        while (s > 0 && isWordChar(text[s - 1])) s--
        var e = pos
        while (e + 1 < text.length && isWordChar(text[e + 1])) e++
        return text.substring(s, e + 1).trim('-', '\'').takeIf { it.isNotEmpty() }
    }

    private fun columnIndexOf(line: TextLine, column: TextBaseColumn): Int {
        val n = line.getColumnsCount()
        for (i in 0 until n) {
            if (line.getColumn(i) === column) return i
        }
        return -1
    }

    override fun computeScroll() {
        pageDelegate?.computeScroll()
        autoPager?.computeOffset()
    }

    /**
     * 滚动事件
     * pageOffset 向上滚动 减小 向下滚动 增大
     * pageOffset 范围 0 ~ -textPage.height 大于0为上一页，小于-textPage.height为下一页
     * 以内容显示区域顶端为界，pageOffset的绝对值为textPage上方的高度
     * pageOffset + textPage.height 为 textPage 下方的高度
     */
    fun scroll(mOffset: Int) {
        if (pageFactory.isRefreshingResources) return
        cancelHighlightTap()
        val previousOffset = pageOffset
        val previousPage = textPage
        pageOffset += mOffset
        if (longScreenshot) {
            scrollY += -mOffset
        }
        if (!pageFactory.hasPrev() && pageOffset > 0) {
            pageOffset = 0
            pageDelegate?.abortAnim()
        } else if (!pageFactory.hasNext()
            && pageOffset < 0
            && pageOffset + textPage.height < ChapterProvider.visibleHeight
        ) {
            val offset = (ChapterProvider.visibleHeight - textPage.height).toInt()
            pageOffset = min(0, offset)
            pageDelegate?.abortAnim()
        } else if (pageOffset > 0) {
            if (pageFactory.moveToPrev(true)) {
                pageOffset -= textPage.height.toInt()
            } else {
                pageOffset = 0
                pageDelegate?.abortAnim()
            }
        } else if (pageOffset < -textPage.height) {
            val height = textPage.height
            if (pageFactory.moveToNext(upContent = true)) {
                pageOffset += height.toInt()
            } else {
                pageOffset = -height.toInt()
                pageDelegate?.abortAnim()
            }
        }
        val moved = if (textPage === previousPage) pageOffset - previousOffset else mOffset
        if (!longScreenshot && moved != 0) callBack.onReadScroll(moved)
        postInvalidateOnAnimation()
    }

    fun submitRenderTask() {
        renderThread.submit(renderRunnable)
    }

    private fun preRenderPage() {
        val view = this
        var invalidate = false
        pageFactory.run {
            if (hasPrev() && prevPage.render(view)) {
                invalidate = true
            }
            if (curPage.render(view)) {
                invalidate = true
            }
            if (hasNext() && nextPage.render(view) && callBack.isScroll) {
                invalidate = true
            }
            if (hasNextPlus() && nextPlusPage.render(view) && callBack.isScroll
                && relativeOffset(2) < ChapterProvider.visibleHeight
            ) {
                invalidate = true
            }
            if (invalidate) {
                postInvalidate()
                pageDelegate?.postInvalidate()
            }
        }
    }

    /**
     * 重置滚动位置
     */
    fun resetPageOffset() {
        pageOffset = 0
    }

    fun isAtChapterTop(): Boolean {
        return textPage.index == 0 && pageOffset == 0
    }

    fun restorePageOffset(chapterPos: Int) {
        val line = textPage.lines.firstOrNull { it.chapterPosition == chapterPos }
            ?: textPage.lines.firstOrNull {
                chapterPos in it.chapterPosition..<it.chapterPosition + it.charSize
            }
            ?: return
        if (line === textPage.lines.firstOrNull()) return
        scroll((ChapterProvider.paddingTop - line.lineTop).toInt())
    }

    /**
     * 长按
     */
    fun longPress(
        x: Float,
        y: Float,
        select: (textPos: TextPos) -> Unit,
    ) {
        cancelHighlightTap()
        val highlightActionTrigger = AppConfig.highlightActionTrigger
        touch(x, y) { relativeOffset, textPos, textPage, textLine, column ->
            when (column) {
                is ImageColumn -> callBack.onImageLongPress(x, y, column.src)
                is TextColumn -> {
                    if (highlightActionTrigger == "longPress" && column.highlightStyle != null &&
                        notifyHighlightClick(column, textPos, textPage, textLine, relativeOffset)
                    ) return@touch
                    if (!selectAble) return@touch
                    column.selected = true
                    select(textPos)
                }
                is TextHtmlColumn -> {
                    if (
                        column.highlightStyle != null &&
                        (highlightActionTrigger == "longPress" ||
                            (column.linkUrl != null && highlightActionTrigger != "doubleTap")) &&
                        notifyHighlightClick(column, textPos, textPage, textLine, relativeOffset)
                    ) return@touch
                    if (!selectAble) return@touch
                    column.selected = true
                    select(textPos)
                }
            }
        }
    }

    /**
     * 单击
     * @return true:已处理, false:未处理
     */
    @Suppress("UNUSED_ANONYMOUS_PARAMETER")
    fun click(x: Float, y: Float): Boolean {
        val currentTime = System.currentTimeMillis()
        val debounceClick = currentTime - lastClickTime < 300L //300毫秒防抖和双击
        lastClickTime = currentTime
        doubleClick = if (debounceClick) {
            !doubleClick
        } else {
            false
        }
        val highlightActionTrigger = AppConfig.highlightActionTrigger
        val previousHighlightTarget = highlightTapTarget
        val previousHighlightPage = highlightTapPage
        cancelHighlightTap()
        fun highlightTap(
            column: TextBaseColumn,
            textPos: TextPos,
            page: TextPage,
            line: TextLine,
            relativeOffset: Float,
        ): Boolean {
            if (highlightActionTrigger == "doubleTap") {
                val target = highlightAt(column, textPos, page)?.let {
                    HighlightTapTarget(it.time, it.chapterPos, it.chapterPosEnd, true)
                } ?: highlightRuleAt(column, textPos, page)?.let {
                    HighlightTapTarget(it.ruleId, it.start, it.end, false)
                } ?: return false
                val now = SystemClock.uptimeMillis()
                val dx = x - highlightTapX
                val dy = y - highlightTapY
                val isDoubleTap = previousHighlightPage === page && previousHighlightTarget == target &&
                    now - highlightTapTime <= ViewConfiguration.getDoubleTapTimeout() &&
                    dx * dx + dy * dy <= highlightDoubleTapSlop * highlightDoubleTapSlop
                if (!isDoubleTap) {
                    highlightTapTarget = target
                    highlightTapPage = page
                    highlightTapTime = now
                    highlightTapX = x
                    highlightTapY = y
                    // Consume the first tap so it cannot turn the page before the second.
                    return true
                }
            }
            return notifyHighlightClick(column, textPos, page, line, relativeOffset)
        }
        var handled = false
        touch(x, y) { relativeOffset, textPos, textPage, textLine, column ->
            when (column) {
                is ButtonColumn -> {
                    context.toastOnUi("Button Pressed!")
                    handled = true
                }

                is ReviewColumn -> {
                    if (!debounceClick) {
                        callBack.onReviewClick(
                            resolveReviewId(textLine),
                            column.count,
                            textPage.chapterIndex
                        )
                    }
                    handled = true
                }

                is ImageColumn -> when (AppConfig.clickImgWay) {
                    "1" -> { //预览图片
                        activity?.showDialogFragment(PhotoDialog(column.src, isBook = true))
                        handled = true
                    }
                    "2" -> { //兼容处理
                        if (!debounceClick) {
                            if (ReadBook.book?.isOnLineTxt == true) {
                                val click = column.click
                                val src = column.src
                                if (!click.isNullOrBlank()) {
                                    callBack.clickImg(click, src)
                                    handled = true
                                } else {
                                    handled = callBack.oldClickImg(src)
                                }
                            }
                        }
                    }
                    "3" -> { //关闭
                        handled = false
                    }
                    "4" -> { //双击
                        if (doubleClick) {
                            val click = column.click
                            if (!click.isNullOrBlank()) {
                                callBack.clickImg(click, column.src)
                                handled = true
                            }
                        } else {
                            handled = true
                        }
                    }
                    else -> { //默认点击
                        if (!debounceClick) {
                            val click = column.click
                            if (!click.isNullOrBlank()) {
                                callBack.clickImg(click, column.src)
                                handled = true
                            }
                        }
                    }
                }
                is TextHtmlColumn -> {
                    val linkUrl = column.linkUrl
                    if (linkUrl != null) {
                        activity?.startActivity<OpenUrlConfirmActivity> {
                            putExtra("uri", linkUrl)
                        }
                        handled = true
                    } else if (highlightActionTrigger != "longPress" && column.highlightStyle != null) {
                        handled = highlightTap(
                            column,
                            textPos,
                            textPage,
                            textLine,
                            relativeOffset
                        )
                    }
                }

                is TextColumn -> {
                    if (highlightActionTrigger != "longPress" &&
                        column.highlightStyle != null
                    ) {
                        handled = highlightTap(
                            column,
                            textPos,
                            textPage,
                            textLine,
                            relativeOffset
                        )
                    } else {
                        val ch = column.charData
                        if (ch.length == 1 && ch[0].code in 0x4E00..0x9FFF) {
                            val colIdx = columnIndexOf(textLine, column)
                            val lineText = textLine.text
                            val chronoHit = if (colIdx >= 0) {
                                chronoHitAt(lineText, colIdx)
                            } else null
                            // 弱锚定：本章还没锚点时，用这一行的王公/年号纪年兜一次底；
                            // 已有锚点就不动，免得读者逐字点过去把年份带跑
                            if (colIdx >= 0 && !io.legado.app.help.chrono.ContextAnchor.hasAnchor()) {
                                io.legado.app.help.chrono.Chronology.anchorFromText(
                                    lineText, bookDynastyHint()
                                )?.let { g ->
                                    g.year?.let {
                                        io.legado.app.help.chrono.ContextAnchor.setYearRange(
                                            it..it, g.state
                                        )
                                    }
                                }
                            }
                            if (chronoHit != null) {
                                val y2 = chronoHit.year
                                showBubble(
                                    chronoHit.title, "", chronoHit.detail,
                                    x, y, relativeOffset, textLine,
                                    chronoHit.title.length >= 5, y2 != null,
                                    if (y2 != null) {
                                        {
                                            dismissCharBubble()
                                            // 旧纪年工厂内的锚定副作用保留：
                                            // 用户主动点年号 = 最高优先级锚定，纪年 / 地名 / 人物 / 地图从此读同一年份。
                                            io.legado.app.help.chrono.ContextAnchor.setYear(y2)
                                            callBack.openReaderSheet(
                                                ReaderDetailRequest(
                                                    kind = ReaderDetailKind.YEAR,
                                                    token = chronoHit.title,
                                                    year = y2,
                                                    detail = chronoHit.detail,
                                                )
                                            )
                                        }
                                    } else null
                                )
                                handled = true
                            } else {
                                val hit = if (colIdx >= 0) {
                                    AllusionDict.hitAt(context, lineText, colIdx)
                                } else null
                                if (hit != null) {
                                    showAllusionBubble(hit.entry, x, y, relativeOffset, textLine)
                                } else {
                                    val nm = if (colIdx >= 0) {
                                        io.legado.app.help.NameResolver.matchAt(context, lineText, colIdx)
                                    } else null
                                    if (nm != null) {
                                        val body = buildString {
                                            if (nm.meta.isNotBlank()) {
                                                append("〔").append(nm.meta).append("〕\n")
                                            }
                                            append(nm.detail)
                                        }
                                        // 半屏 sheet：原文不离眼，返回不重建（B1 接线，统一走 InkHalfSheet）
                                        val personDetail: (() -> Unit)? =
                                            if (nm.kind == io.legado.app.help.NameResolver.Kind.PERSON) {
                                                {
                                                    dismissCharBubble()
                                                    callBack.openReaderSheet(
                                                        ReaderDetailRequest(
                                                            kind = ReaderDetailKind.PERSON,
                                                            token = nm.name,
                                                            year = nm.anchorYear,
                                                            excerpt = lineText,
                                                            detail = body,
                                                        )
                                                    )
                                                }
                                            } else {
                                                {
                                                    dismissCharBubble()
                                                    callBack.openReaderSheet(
                                                        ReaderDetailRequest(
                                                            kind = ReaderDetailKind.PLACE,
                                                            token = nm.name,
                                                            detail = nm.detail,
                                                            placeOthers = nm.others,
                                                        )
                                                    )
                                                }
                                            }
                                        showBubble(
                                            nm.name, nm.pinyin, body,
                                            x, y, relativeOffset, textLine,
                                            nm.name.length >= 4, personDetail != null,
                                            personDetail
                                        )
                                    } else {
                                        // 待考对账（B1）：主表 / 典故 / 人名地名链路全 miss 后，
                                        // 再查只读未解台账；命中在池条目走待考档案卡，既有链路顺序与行为不变。
                                        // 豁免 / 噪声态不标注；台账缺件 / 查询异常静默回落单字气泡。
                                        val unresolved = if (colIdx >= 0) {
                                            unresolvedLedgerHit(lineText, colIdx)
                                        } else null
                                        if (unresolved != null) {
                                            showUnresolvedBubble(unresolved, x, y, relativeOffset, textLine)
                                        } else {
                                            showCharBubble(ch, x, y, relativeOffset, textLine)
                                        }
                                    }
                                }
                                handled = true
                            }
                        } else if (ch.length == 1 && (ch[0] in 'a'..'z' || ch[0] in 'A'..'Z')) {
                            val colIdx = columnIndexOf(textLine, column)
                            if (colIdx >= 0) {
                                val word = englishWordAt(textLine.text, colIdx)
                                if (word != null) {
                                    val entry = EnDict.lookup(context, word)
                                    showBubble(
                                        word,
                                        entry?.phonetic.orEmpty(),
                                        entry?.translation ?: "词库未收录",
                                        x, y, relativeOffset, textLine,
                                        word.length >= 9, false
                                    )
                                    handled = true
                                }
                            }
                        }
                    }
                }
            }
        }
        return handled
    }

    /**
     * 选择文字
     */
    fun selectText(
        x: Float,
        y: Float,
        select: (textPos: TextPos) -> Unit,
    ) {
        touchRough(x, y) { _, textPos, _, _, column ->
            if (column is TextBaseColumn) {
                column.selected = true
                select(textPos)
            }
        }
    }

    /**
     * 开始选择符移动
     */
    fun selectStartMove(x: Float, y: Float) {
        touchRough(x, y) { _, textPos, _, _, _ ->
            if (selectStart.compare(textPos) == 0) {
                return@touchRough
            }
            if (textPos.compare(selectEnd) <= 0) {
                selectStartMoveIndex(textPos)
            } else {
                touchRough(x - 2 * cursorWidth, y) { _, textPos, _, _, _ ->
                    if (textPos.compare(selectEnd) > 0) {
                        reverseStartCursor = true
                        reverseEndCursor = false
                        selectEnd.columnIndex++
                        selectStartMoveIndex(selectEnd)
                        selectEndMoveIndex(textPos)
                    }
                }
            }
        }
    }

    /**
     * 结束选择符移动
     */
    fun selectEndMove(x: Float, y: Float) {
        touchRough(x, y) { _, textPos, _, _, _ ->
            if (textPos.compare(selectEnd) == 0) {
                return@touchRough
            }
            if (textPos.compare(selectStart) >= 0) {
                selectEndMoveIndex(textPos)
            } else {
                touchRough(x + 2 * cursorWidth, y) { _, textPos, _, _, _ ->
                    if (textPos.compare(selectStart) < 0) {
                        reverseEndCursor = true
                        reverseStartCursor = false
                        selectStart.columnIndex--
                        selectEndMoveIndex(selectStart)
                        selectStartMoveIndex(textPos)
                    }
                }
            }
        }
    }

    /**
     * 触碰位置信息
     * @param touched 回调
     */
    private fun touch(
        x: Float,
        y: Float,
        touched: (
            relativeOffset: Float,
            textPos: TextPos,
            textPage: TextPage,
            textLine: TextLine,
            column: BaseColumn
        ) -> Unit
    ) {
        if (!visibleRect.contains(x, y)) return
        var relativeOffset: Float
        for (relativePos in 0..2) {
            relativeOffset = relativeOffset(relativePos)
            if (relativePos > 0) {
                //滚动翻页
                if (!callBack.isScroll) return
                if (relativeOffset >= ChapterProvider.visibleHeight) return
            }
            val textPage = relativePage(relativePos)
            for ((lineIndex, textLine) in textPage.lines.withIndex()) {
                if (textLine.isTouch(x, y, relativeOffset)) {
                    val reviewIndex = textLine.columns.indexOfFirst {
                        it is ReviewColumn && it.isTouch(x, y, relativeOffset)
                    }
                    if (reviewIndex >= 0) {
                        touched.invoke(
                            relativeOffset,
                            TextPos(relativePos, lineIndex, reviewIndex),
                            textPage,
                            textLine,
                            textLine.columns[reviewIndex]
                        )
                        return
                    }
                    for ((charIndex, textColumn) in textLine.columns.withIndex()) {
                        if (textColumn !is ReviewColumn && textColumn.isTouch(x)) {
                            touched.invoke(
                                relativeOffset,
                                TextPos(relativePos, lineIndex, charIndex),
                                textPage, textLine, textColumn
                            )
                            return
                        }
                    }
                    return
                }
            }
        }
    }

    /**
     * 触碰位置信息
     * 文本选择专用
     * @param touched 回调
     */
    private fun touchRough(
        x: Float,
        y: Float,
        touched: (
            relativeOffset: Float,
            textPos: TextPos,
            textPage: TextPage,
            textLine: TextLine,
            column: BaseColumn
        ) -> Unit
    ) {
        var relativeOffset: Float
        for (relativePos in 0..2) {
            relativeOffset = relativeOffset(relativePos)
            if (relativePos > 0) {
                //滚动翻页
                if (!callBack.isScroll) return
                if (relativeOffset >= ChapterProvider.visibleHeight) return
            }
            val textPage = relativePage(relativePos)
            for (lineIndex in textPage.lines.indices) {
                val textLine = textPage.getLine(lineIndex)
                if (textLine.isTouchY(y, relativeOffset)) {
                    if (textPage.doublePage) {
                        val halfWidth = width / 2
                        if (textLine.isLeftLine && x > halfWidth) {
                            continue
                        }
                        if (!textLine.isLeftLine && x < halfWidth) {
                            continue
                        }
                    }
                    val columns = textLine.columns
                    for (charIndex in columns.indices) {
                        val textColumn = columns[charIndex]
                        if (textColumn.isTouch(x)) {
                            touched.invoke(
                                relativeOffset,
                                TextPos(relativePos, lineIndex, charIndex),
                                textPage, textLine, textColumn
                            )
                            return
                        }
                    }
                    val isLast = columns.first().start < x
                    val charIndex = if (isLast) columns.lastIndex + 1 else -1
                    val textColumn = if (isLast) columns.last() else columns.first()
                    touched.invoke(
                        relativeOffset,
                        TextPos(relativePos, lineIndex, charIndex),
                        textPage, textLine, textColumn
                    )
                    return
                }
            }
        }
    }

    fun getCurVisiblePage(): TextPage {
        val visiblePage = TextPage()
        var relativeOffset: Float
        for (relativePos in 0..2) {
            relativeOffset = relativeOffset(relativePos)
            if (relativePos > 0) {
                //滚动翻页
                if (!callBack.isScroll) break
                if (relativeOffset >= ChapterProvider.visibleHeight) break
            }
            val textPage = relativePage(relativePos)
            val lines = textPage.lines
            for (i in lines.indices) {
                val textLine = lines[i]
                if (textLine.isVisible(relativeOffset)) {
                    val visibleLine = textLine.copy().apply {
                        lineTop += relativeOffset
                        lineBottom += relativeOffset
                    }
                    visiblePage.addLine(visibleLine)
                }
            }
        }
        return visiblePage
    }

    fun getReadPosition(): Pair<Int, TextLine>? {
        if (textPage.isMsgPage) return null
        val offset = relativeOffset(0)
        val line = textPage.lines.firstOrNull { it.isVisible(offset) }
            ?: textPage.lines.lastOrNull()
            ?: return null
        return textPage.chapterIndex to line
    }

    fun getReadAloudPos(): Pair<Int, TextLine>? {
        var relativeOffset: Float
        for (relativePos in 0..2) {
            relativeOffset = relativeOffset(relativePos)
            if (relativePos > 0) {
                //滚动翻页
                if (!callBack.isScroll) break
                if (relativeOffset >= ChapterProvider.visibleHeight) break
            }
            val textPage = relativePage(relativePos)
            val lines = textPage.lines
            for (i in lines.indices) {
                val textLine = lines[i]
                if (textLine.isVisible(relativeOffset)) {
                    val visibleLine = textLine.copy().apply {
                        lineTop += relativeOffset
                        lineBottom += relativeOffset
                    }
                    return textPage.chapterIndex to visibleLine
                }
            }
        }
        return null
    }

    /**
     * 选择开始文字
     */
    fun selectStartMoveIndex(
        relativePagePos: Int,
        lineIndex: Int,
        charIndex: Int,
    ) {
        selectStart.relativePagePos = relativePagePos
        selectStart.lineIndex = lineIndex
        selectStart.columnIndex = max(0, charIndex)
        val textLine = relativePage(relativePagePos).getLine(lineIndex)
        val textColumn = textLine.getColumn(charIndex)
        upSelectedStart(
            if (charIndex < textLine.columns.size) textColumn.start else textColumn.end,
            textLine.lineBottom + relativeOffset(relativePagePos),
            textLine.lineTop + relativeOffset(relativePagePos)
        )
        upSelectChars()
    }

    fun selectStartMoveIndex(textPos: TextPos) = textPos.run {
        selectStartMoveIndex(relativePagePos, lineIndex, columnIndex)
    }

    /**
     * 选择结束文字
     */
    fun selectEndMoveIndex(
        relativePage: Int,
        lineIndex: Int,
        charIndex: Int,
    ) {
        selectEnd.relativePagePos = relativePage
        selectEnd.lineIndex = lineIndex
        val textLine = relativePage(relativePage).getLine(lineIndex)
        selectEnd.columnIndex = min(charIndex, textLine.columns.lastIndex)
        val textColumn = textLine.getColumn(charIndex)
        upSelectedEnd(
            if (charIndex > -1) textColumn.end else textColumn.start,
            textLine.lineBottom + relativeOffset(relativePage)
        )
        upSelectChars()
    }

    fun selectEndMoveIndex(textPos: TextPos) = textPos.run {
        selectEndMoveIndex(relativePagePos, lineIndex, columnIndex)
    }

    private fun upSelectChars() {
        if (!selectStart.isSelected() && !selectEnd.isSelected()) {
            return
        }
        val last = if (callBack.isScroll) 2 else 0
        val textPos = TextPos(0, 0, 0)
        for (relativePos in 0..last) {
            textPos.relativePagePos = relativePos
            val textPage = relativePage(relativePos)
            for ((lineIndex, textLine) in textPage.lines.withIndex()) {
                textPos.lineIndex = lineIndex
                for ((charIndex, column) in textLine.columns.withIndex()) {
                    textPos.columnIndex = charIndex
                    if (column is TextBaseColumn) {
                        val compareStart = textPos.compare(selectStart)
                        val compareEnd = textPos.compare(selectEnd)
                        column.selected = compareStart >= 0 && compareEnd <= 0
                        column.isSearchResult =
                            column.selected && callBack.isSelectingSearchResult
                        if (column.isSearchResult) {
                            textPage.searchResult.add(column)
                        }
                    }
                }
            }
        }
        postInvalidate()
    }

    private fun upSelectedStart(x: Float, y: Float, top: Float) {
        callBack.run {
            upSelectedStart(x + imgBgPaddingStart, y + headerHeight, top + headerHeight)
        }
    }

    private fun upSelectedEnd(x: Float, y: Float) {
        callBack.run {
            upSelectedEnd(x + imgBgPaddingStart, y + headerHeight)
        }
    }

    fun resetReverseCursor() {
        reverseStartCursor = false
        reverseEndCursor = false
    }

    fun cancelSelect(clearSearchResult: Boolean = false) {
        val last = if (callBack.isScroll) 2 else 0
        for (relativePos in 0..last) {
            val textPage = relativePage(relativePos)
            textPage.lines.forEach { textLine ->
                textLine.columns.forEach {
                    if (it is TextBaseColumn) {
                        it.selected = false
                        if (clearSearchResult) {
                            it.isSearchResult = false
                            textPage.searchResult.remove(it)
                        }
                    }
                }
            }
        }
        selectStart.reset()
        selectEnd.reset()
        postInvalidate()
        callBack.onCancelSelect()
    }

    fun upHighlight() {
        val last = if (isScroll) 2 else 0
        val windowSlices = mutableListOf<Pair<HighlightMatcher.Range, HighlightWire.PageSlice>>()
        for (relativePos in 0..last) {
            val page = relativePage(relativePos)
            if (page.lines.isEmpty() || page.isMsgPage) continue
            val chapter = page.getTextChapter()
            if (chapter.isTransient || !chapter.isForBook(ReadBook.book)) {
                page.lines.forEach { line ->
                    line.columns.forEach { column ->
                        if (column is TextBaseColumn) column.highlightStyle = null
                    }
                }
                continue
            }
            val pageBase = chapter.getReadLength(page.index)
            val pageLength = page.lines.sumOf {
                it.charSize + if (it.isParagraphEnd) 1 else 0
            }
            val pageEnd = pageBase + pageLength
            val chapterRanges = ReadBook.highlightRangesOfChapter(chapter)
            if (!ReadBook.upHighlightSpacing(chapter, chapterRanges)) continue
            val ranges = chapterRanges.filter { it.start < pageEnd && it.end > pageBase }
            val lineSpecs = page.lines.map { line ->
                HighlightMatcher.LineSpec(
                    charSize = line.charSize,
                    columnCharLengths = line.columns.map { it.positionLength },
                    isParagraphEnd = line.isParagraphEnd,
                    isTitle = line.isTitle,
                    paragraphIndentColumns = line.columns.map { (it as? TextBaseColumn)?.isParagraphIndent == true }
                )
            }
            val styles = HighlightMatcher.resolve(
                pageBase,
                lineSpecs,
                ranges
            )
            page.lines.forEachIndexed { lineIndex, line ->
                line.columns.forEachIndexed { columnIndex, column ->
                    if (column is TextBaseColumn) {
                        column.highlightStyle = styles[lineIndex][columnIndex]
                    }
                }
            }
            // 本页命中切片入窗；跨页合并器按高亮分组核对连续性（W899 接线）。
            ranges.forEach { range ->
                val sliceStart = (range.start - pageBase).coerceAtLeast(0)
                val sliceEnd = (range.end - pageBase).coerceAtMost(pageLength)
                if (sliceEnd > sliceStart) {
                    val safeEnd = sliceEnd.coerceAtMost(page.text.length)
                    val safeStart = sliceStart.coerceAtMost(safeEnd)
                    val text = page.text.substring(safeStart, safeEnd)
                    windowSlices.add(
                        range to HighlightWire.PageSlice(relativePos + 1, sliceStart, sliceEnd, text)
                    )
                }
            }
        }
        // 跨页合并按 Range 分组保留终态：同窗多组各自落 Map，后组不覆盖先组（W911 修终态覆盖）。
        crossPageHighlights = HighlightWire.reconcileGroups(windowSlices)
        postInvalidate()
    }

    fun getSelectedText(): String {
        val textPos = TextPos(0, 0, 0)
        val builder = StringBuilder()
        for (relativePos in selectStart.relativePagePos..selectEnd.relativePagePos) {
            val textPage = relativePage(relativePos)
            textPos.relativePagePos = relativePos
            textPage.lines.forEachIndexed { lineIndex, textLine ->
                textPos.lineIndex = lineIndex
                val lastTextColumnIndex = textLine.columns.indexOfLast {
                    it is TextBaseColumn
                }
                textLine.columns.forEachIndexed { charIndex, column ->
                    textPos.columnIndex = charIndex
                    val compareStart = textPos.compare(selectStart)
                    val compareEnd = textPos.compare(selectEnd)
                    if (column is TextBaseColumn) {
                        when {
                            compareStart == -1 -> if (
                                selectStart.columnIndex == textLine.columns.size
                                && charIndex == lastTextColumnIndex
                            ) {
                                builder.append("\n")
                            }

                            compareEnd == 1 -> if (selectEnd.columnIndex == -1 && charIndex == 0) {
                                builder.append("\n")
                            }

                            compareStart >= 0 && compareEnd <= 0 -> {
                                builder.append(column.charData)
                                if (
                                    textLine.isParagraphEnd
                                    && charIndex == lastTextColumnIndex
                                    && compareEnd != 0
                                ) {
                                    builder.append("\n")
                                }
                            }
                        }
                    }
                }
            }
        }
        return builder.toString()
    }

    private fun dismissCharBubble() {
        charBubble?.takeIf { it.isShowing }?.dismiss()
        charBubble = null
    }

    private fun showCharBubble(
        ch: String,
        x: Float,
        y: Float,
        relativeOffset: Float,
        textLine: TextLine,
    ) {
        val info = ChineseDict.getChar(context, ch)
        showBubble(
            ch,
            info?.pinyin?.takeIf { it.isNotBlank() } ?: charPinyin(context, ch).orEmpty(),
            info?.meaning.orEmpty(),
            x, y, relativeOffset, textLine, false, true
        )
    }

    private fun showAllusionBubble(
        entry: AllusionDict.Entry,
        x: Float,
        y: Float,
        relativeOffset: Float,
        textLine: TextLine,
    ) {
        // 典故释义与出处已在气泡内联展示；旧全屏典故详情页已清剿，不再出「详情」跳转。
        showBubble(
            entry.word,
            entry.pinyin,
            entry.meaning + "\n〔出处〕" + entry.source,
            x, y, relativeOffset, textLine, entry.word.length >= 3, false
        )
    }

    /**
     * core 资产接缝：由 `AssetManager` 供数，缺件开口返 null；内核不持有平台句柄。
     * 台账读取器与主表扫描器共用同一只只读接缝，本层不写 assets / 不写 manifest。
     */
    private val coreAssetSource: MapAssetSource by lazy {
        MapAssetSource { path ->
            runCatching {
                context.applicationContext.assets.open(path).use { it.readBytes() }
            }.getOrNull()
        }
    }

    /**
     * 待考台账只读读取器（B1 对账源）。装配失败 / 台账缺件为 null，整条待考对账链
     * 静默回落单字气泡，不抛穿透。读取器只读，本层不写台账 / 不写 manifest。
     */
    private val unresolvedReader: UnresolvedLedgerReader? by lazy {
        runCatching { UnresolvedLedgerReader.from(coreAssetSource) }.getOrNull()
    }

    /**
     * 主表词条扫描器（A1 已解命中来源）。装配失败 / 源缺件为 null：标注层按「无已解区间」
     * 回落，待考匹配在整行上进行，不抛穿透、不造候选。
     */
    private val glossaryScanner: GlossaryScanner? by lazy {
        runCatching {
            GlossaryWiring.build(coreAssetSource, emptySet(), DegradationLog())
        }.getOrNull()
    }

    /**
     * 待考台账对账：在点字窗口内取 2–4 字候选按 subject 查台账；最长优先，首条可标注条目
     * 命中即返。豁免（EXEMPT）/ 噪声（NOISE）态不标注（红线口径）；候选待复核态由档案卡
     * 角标区分，不在标注层压制。同形多义不择一，仅返首条在池项。查询异常按空序列处理，
     * 不把异常抛进点按链路。
     */
    private fun unresolvedLedgerHit(text: String, pos: Int): UnresolvedEntry? {
        val reader = unresolvedReader ?: return null
        if (!reader.ledgerPresent) return null
        for (len in 4 downTo 2) {
            val s0 = maxOf(0, pos - len + 1)
            val s1 = minOf(pos, text.length - len)
            if (s1 < s0) continue
            for (s in s0..s1) {
                val candidate = text.substring(s, s + len).trim()
                if (candidate.length < 2) continue
                val entries = runCatching { reader.bySubject(candidate) }.getOrElse { emptyList() }
                val hit = entries.firstOrNull { entry ->
                    val state = runCatching { reader.terminalState(entry.subject) }.getOrNull()
                    state != TerminalState.EXEMPT && state != TerminalState.NOISE
                }
                if (hit != null) return hit
            }
        }
        return null
    }

    /** 待考气泡：缺口一句话内联展示；详情动作打开未解档案卡（B1 → B6 分派 UNRESOLVED）。 */
    private fun showUnresolvedBubble(
        entry: UnresolvedEntry,
        x: Float,
        y: Float,
        relativeOffset: Float,
        textLine: TextLine,
    ) {
        val reader = unresolvedReader
        val state = runCatching { reader?.terminalState(entry.subject) }.getOrNull()
        val request = ReaderDetailRequest(
            kind = ReaderDetailKind.UNRESOLVED,
            token = entry.subject,
            source = entry.domain,
            ledgerId = entry.id,
            terminalState = state?.name,
            missingFields = entry.missingFields.ifBlank { null },
            triedSources = entry.triedSources.ifBlank { null },
            nextSources = entry.nextSources.ifBlank { null },
            note = entry.note.ifBlank { null },
            attempts = entry.attempts,
            lastAttempt = entry.lastAttemptUtc.ifBlank { null },
            status = entry.status.ifBlank { null },
        )
        val meaning = entry.missingFields.ifBlank { "台账在池，待外部源复核" }
        showBubble(
            entry.subject,
            "",
            meaning,
            x, y, relativeOffset, textLine,
            entry.subject.length >= 4,
            true,
        ) {
            dismissCharBubble()
            callBack.openReaderSheet(request)
        }
    }


    /**
     * 行内年代识别：
     * 点到「己巳」这类干支日，结合同行年月算出公历；
     * 点到「贞观三年」这类年号纪年，直接换公元与干支年。
     */
    /** 书名/章节名能看出朝代时，用来给重名年号排序 */
    private fun bookDynastyHint(): String? {
        val name = io.legado.app.model.ReadBook.book?.name ?: return null
        val map = listOf(
            "西汉" to listOf("汉书", "史记", "淮南子", "说苑"),
            "东汉" to listOf("后汉书", "论衡", "说文"),
            "三国" to listOf("三国志", "魏书", "蜀书", "吴书"),
            "晋" to listOf("晋书", "世说新语", "搜神记"),
            "南北朝" to listOf("宋书", "南齐书", "梁书", "陈书", "魏书", "北齐书", "周书", "文心雕龙"),
            "隋" to listOf("隋书"),
            "唐" to listOf("唐书", "全唐", "唐会要", "贞观", "通典"),
            "五代" to listOf("旧五代", "新五代", "花间"),
            "宋" to listOf("宋史", "宋书", "东坡", "梦溪", "东京梦华"),
            "元" to listOf("元史", "元曲"),
            "明" to listOf("明史", "本草纲目", "永乐"),
            "清" to listOf("清史", "红楼梦", "聊斋"),
        )
        for ((dyn, keys) in map) {
            if (keys.any { name.contains(it) }) return dyn
        }
        return null
    }

    private data class ChronoHit(val title: String, val detail: String, val year: Int?)

    private fun chronoHitAt(lineText: String, pos: Int): ChronoHit? {
        if (lineText.isEmpty()) return null

        // 干支日：点到的两字，或左侧起算的两字
        val cands = ArrayList<String>(2)
        if (pos >= 0 && pos + 2 <= lineText.length) {
            cands.add(lineText.substring(pos, pos + 2))
        }
        if (pos >= 1 && pos + 1 <= lineText.length) {
            cands.add(lineText.substring(pos - 1, pos + 1))
        }
        for (c in cands) {
            if (Chronology.ganzhiIndex(c) == null) continue
            val year = yearInLine(lineText)
            val month = monthInLine(lineText)
            return if (year != null && month != null) {
                val days = Chronology.resolveDays(year, month, c)
                if (days.isEmpty()) {
                    ChronoHit(c, "本年${month}月无${c}日", year)
                } else {
                    val ds = days.joinToString(" / ") { "${it.dayOfMonth}日" }
                    ChronoHit(
                        c,
                        "公元${year}年${month}月${ds}（${Chronology.yearGanzhi(year)}年）· 距今${Chronology.yearsAgo(year)}年",
                        year
                    )
                }
            } else {
                ChronoHit(c, "干支日；同行无年月，无法落到具体公历", null)
            }
        }

        // 年号纪年；先秦无年号，退到王公纪年（鲁隐公元年这类）
        for (m in KOTLIN_YEAR_RE.findAll(lineText)) {
            if (pos < m.range.first || pos > m.range.last) continue
            val era = m.groupValues[1]
            val n = chnNumber(m.groupValues[2]) ?: continue
            val cands = Chronology.eraCandidates(era)
            if (cands.size == 1) {
                val e = cands[0]
                val y = e.startYear + n - 1
                return ChronoHit(
                    "${era}${m.groupValues[2]}年",
                    "${Chronology.yearLabel(y)}（${e.dynasty}）",
                    y
                )
            } else if (cands.size > 1) {
                // 重名年号：全部列出，交给上下文判断，不替用户裁决
                val hint = bookDynastyHint()
                val sorted = if (hint == null) cands else
                    cands.sortedByDescending { it.dynasty == hint || it.dynasty.contains(hint) }
                val lines = sorted.take(4).joinToString("\n") { e ->
                    "${e.dynasty}　" + Chronology.yearLabel(e.startYear + n - 1)
                }
                return ChronoHit(
                    "${era}${m.groupValues[2]}年",
                    "同名年号 ${cands.size} 个，按朝代各算：\n" + lines,
                    null
                )
            }
            val py = Chronology.princeYear(era, n)
            if (py != null) {
                return ChronoHit(
                    "${era}${m.groupValues[2]}年",
                    "${Chronology.yearLabel(py)}（王公纪年）",
                    py
                )
            }
        }
        return null
    }

    private fun yearInLine(lineText: String): Int? {
        for (m in KOTLIN_YEAR_RE.findAll(lineText)) {
            val n = chnNumber(m.groupValues[2]) ?: continue
            Chronology.eraOf(m.groupValues[1])?.let { return it.startYear + n - 1 }
            Chronology.princeYear(m.groupValues[1], n)?.let { return it }
        }
        return null
    }

    private fun monthInLine(lineText: String): Int? {
        KOTLIN_MONTH_RE.find(lineText)?.let { m ->
            chnNumber(m.groupValues[1])?.takeIf { it in 1..12 }?.let { return it }
        }
        return when {
            lineText.contains("正月") -> 1
            lineText.contains("冬月") -> 11
            lineText.contains("腊月") -> 12
            else -> null
        }
    }

    /** 一~九百九十九够用，古籍纪年不会更大 */
    private fun chnNumber(raw: String): Int? {
        if (raw.isEmpty()) return null
        var total = 0
        var section = 0
        var num = 0
        for (c in raw) {
            when (c) {
                '一', '壹' -> num = 1
                '二', '贰', '兩', '两' -> num = 2
                '三', '叁' -> num = 3
                '四', '肆' -> num = 4
                '五', '伍' -> num = 5
                '六', '陆' -> num = 6
                '七', '柒' -> num = 7
                '八', '捌' -> num = 8
                '九', '玖' -> num = 9
                '十', '拾' -> {
                    section += if (num == 0) 10 else num * 10
                    num = 0
                }
                '百', '佰' -> {
                    section += if (num == 0) 100 else num * 100
                    num = 0
                }
                '千', '仟' -> {
                    section += if (num == 0) 1000 else num * 1000
                    num = 0
                }
                else -> return null
            }
        }
        total = section + num
        return total.takeIf { it > 0 }
    }

    private fun showBubble(
        ch: String,
        pinyinText: String,
        meaningText: String,
        x: Float,
        y: Float,
        relativeOffset: Float,
        textLine: TextLine,
        titleSmall: Boolean,
        detail: Boolean,
        customDetail: (() -> Unit)? = null,
    ) {
        if (charBubble?.isShowing == true) {
            dismissCharBubble()
            return
        }
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        val screenX = loc[0] + x
        val lineTopY = loc[1] + relativeOffset + textLine.lineTop
        val lineBottomY = lineTopY + textLine.height
        val simpLine = HanConv.simpLine(ch)
        val meaningFinal = if (simpLine.isNotEmpty()) {
            if (meaningText.isBlank()) simpLine else "$simpLine\n$meaningText"
        } else meaningText
        val bubble = BubbleView(context).apply {
            char = ch
            pinyin = pinyinText
            meaning = meaningFinal
            this.titleSmall = titleSmall
            showDetail = detail
            onDetail = customDetail ?: {
                dismissCharBubble()
                callBack.openReaderSheet(
                    ReaderDetailRequest(
                        kind = ReaderDetailKind.CHAR,
                        token = ch,
                        detail = meaningFinal,
                    )
                )
            }
        }
        bubble.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val w = bubble.measuredWidth
        val h = bubble.measuredHeight
        val frame = Rect()
        getWindowVisibleDisplayFrame(frame)
        var top = (lineBottomY + 2f).toInt()
        var arrowUp = true
        if (top + h > frame.bottom - 4) {
            top = (lineTopY - h - 2f).toInt()
            arrowUp = false
        }
        if (top < frame.top + 4) top = frame.top + 4
        bubble.arrowUp = arrowUp
        var left = (screenX - w / 2f).toInt()
        left = min(max(left, frame.left + 4), frame.right - w - 4)
        bubble.arrowX = screenX - left
        val pw = PopupWindow(
            bubble,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            setBackgroundDrawable(ColorDrawable(0x00000000))
            isOutsideTouchable = true
            isFocusable = false
        }
        pw.showAtLocation(this, Gravity.NO_GRAVITY, left, top)
        bubble.startFlow()
        bubble.pivotX = bubble.arrowX.coerceIn(0f, w.toFloat())
        bubble.pivotY = if (arrowUp) 0f else h.toFloat()
        bubble.scaleX = 0.32f
        bubble.scaleY = 0.32f
        bubble.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(260)
            .setInterpolator(OvershootInterpolator(1.35f))
            .start()
        charBubble = pw
    }

    private class BubbleView(context: Context) : View(context) {
        var char: String = ""
        var pinyin: String = ""
        var meaning: String = ""
        var titleSmall: Boolean = false
        var showDetail: Boolean = false
        var onDetail: (() -> Unit)? = null
        var arrowUp: Boolean = true
        var arrowX: Float = -1f
        private val dm = resources.displayMetrics
        private val pad = 14f * dm.density
        private val arrowH = 9f * dm.density
        private val arrowW = 8f * dm.density
        private val radius = 12f * dm.density
        private val maxBoxW = 236f * dm.density
        private val gap = 4f * dm.density
        private val detH = 22f * dm.density
        private var meaningLayout: StaticLayout? = null

        private val detPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFC23B2E.toInt()
            textSize = 12f * dm.scaledDensity
            textAlign = Paint.Align.RIGHT
        }

        init {
            isClickable = true
        }

        private val charPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF24201A.toInt()
            textSize = 26f * dm.scaledDensity
            textAlign = Paint.Align.CENTER
        }
        private val pyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF3A5C6C.toInt()
            textSize = 13f * dm.scaledDensity
            textAlign = Paint.Align.CENTER
        }
        private val meanPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1A1410.toInt()
            textSize = 12f * dm.scaledDensity
            textAlign = Paint.Align.LEFT
        }
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFBF6EA.toInt()
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFCFC6B4.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * dm.density
        }

        // —— 撕边纸片 / 金边流光 ——
        private val bodyPath = Path()
        private val arrowPath = Path()
        private var builtW = -1f
        private var builtH = -1f
        private val goldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xC08B6914.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1f * dm.density
        }
        private val flowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE8C77A.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 1.4f * dm.density
            strokeCap = Paint.Cap.ROUND
        }
        private val flowDst = Path()
        private val flowMeasure = PathMeasure()
        private var flowOn = false
        private var flowPos = 0f
        private var flowAnimator: ValueAnimator? = null

        init {
            // 暖金辉光走 software layer，撕边 path 的阴影才画得出来
            setLayerType(LAYER_TYPE_SOFTWARE, null)
            bgPaint.setShadowLayer(7f * dm.density, 0f, 3f * dm.density, 0x40D4A54A)
        }

        /** 金边流光跑一圈（2s）后自动熄灭。 */
        fun startFlow() {
            flowAnimator?.cancel()
            flowOn = true
            flowPos = 0f
            val anim = ValueAnimator.ofFloat(0f, 1f)
            anim.duration = 2000
            anim.addUpdateListener {
                flowPos = it.animatedValue as Float
                invalidate()
            }
            anim.addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    flowOn = false
                    invalidate()
                }
            })
            flowAnimator = anim
            anim.start()
        }

        override fun onDetachedFromWindow() {
            flowAnimator?.cancel()
            flowAnimator = null
            super.onDetachedFromWindow()
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            charPaint.textSize = when {
                char.length >= 11 -> 13f * dm.scaledDensity
                titleSmall -> 18f * dm.scaledDensity
                else -> 26f * dm.scaledDensity
            }
            val fm = charPaint.fontMetrics
            val hasPy = pinyin.isNotEmpty()
            val innerMax = (maxBoxW - pad * 2).toInt().coerceAtLeast(1)
            val ml = if (meaning.isNotEmpty()) {
                StaticLayout.Builder
                    .obtain(meaning, 0, meaning.length, meanPaint, innerMax)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(0f, 1.2f)
                    .setMaxLines(9)
                    .setEllipsize(TextUtils.TruncateAt.END)
                    .build()
            } else null
            meaningLayout = ml
            val tw = max(
                charPaint.measureText(char),
                max(
                    if (hasPy) pyPaint.measureText(pinyin) else 0f,
                    ml?.width?.toFloat() ?: 0f
                )
            )
            val boxW = (tw + pad * 2).coerceAtMost(maxBoxW)
            val th = fm.descent - fm.ascent
            val ph = if (hasPy) {
                pyPaint.fontMetrics.let { it.descent - it.ascent } + 3f * dm.density
            } else 0f
            val mh = if (ml != null) ml.height + gap * 2f else 0f
            val dh = if (showDetail) detH else 0f
            setMeasuredDimension(
                boxW.toInt(),
                (th + ph + mh + pad * 2 + arrowH + dh).toInt()
            )
        }

        /**
         * 撕边纸片。上、右、下、左四条边都由 10 段折线构成，每段抖 1.6dp ——
         * 远看是直边，近看是手工裁纸的毛口；四角不抖，纸片不会散架。
         */
        private fun buildTearPath(w: Float, h: Float) {
            if (w == builtW && h == builtH) return
            builtW = w
            builtH = h
            val d = dm.density
            val rt = if (arrowUp) arrowH else 0f
            val rb = if (arrowUp) h else h - arrowH
            val jitter = 1.6f * d
            val calm = 0.15f * d
            val seg = 10
            bodyPath.reset()
            arrowPath.reset()

            for (i in 0..seg) {
                val x = w * i / seg
                val y = rt + if (i == 0 || i == seg) 0.7f * d else if (i % 2 == 0) jitter else calm
                if (i == 0) bodyPath.moveTo(x, y) else bodyPath.lineTo(x, y)
            }
            for (i in 1..seg) {
                val y = rt + (rb - rt) * i / seg
                val x = w - if (i == seg) 0.7f * d else if (i % 2 == 0) jitter else calm
                bodyPath.lineTo(x, y)
            }
            for (i in seg downTo 0) {
                val x = w * i / seg
                val y = rb - if (i == 0 || i == seg) 0.7f * d else if (i % 2 == 0) jitter else calm
                bodyPath.lineTo(x, y)
            }
            for (i in (seg - 1) downTo 1) {
                val y = rt + (rb - rt) * i / seg
                val x = if (i % 2 == 0) jitter else calm
                bodyPath.lineTo(x, y)
            }
            bodyPath.close()

            val minX = 10f * d + arrowW
            val maxX = w - 10f * d - arrowW
            val tx = if (maxX > minX) {
                (arrowX.takeIf { it >= 0f } ?: (w / 2f)).coerceIn(minX, maxX)
            } else {
                w / 2f
            }
            if (arrowUp) {
                arrowPath.moveTo(tx - arrowW, rt + 1.2f * d)
                arrowPath.lineTo(tx, 0f)
                arrowPath.lineTo(tx + arrowW, rt + 1.2f * d)
            } else {
                arrowPath.moveTo(tx - arrowW, rb - 1.2f * d)
                arrowPath.lineTo(tx, h)
                arrowPath.lineTo(tx + arrowW, rb - 1.2f * d)
            }
            arrowPath.close()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            buildTearPath(w, h)
            val rt = if (arrowUp) arrowH else 0f
            canvas.drawPath(bodyPath, bgPaint)
            canvas.drawPath(arrowPath, bgPaint)
            canvas.drawPath(bodyPath, goldPaint)
            if (flowOn) {
                flowMeasure.setPath(bodyPath, false)
                val len = flowMeasure.length
                if (len > 0f) {
                    val segLen = len * 0.20f
                    val from = (flowPos * (len + segLen)) % (len + segLen) - segLen
                    val to = from + segLen
                    flowDst.reset()
                    var appended = false
                    val a = from.coerceIn(0f, len)
                    val b = to.coerceIn(0f, len)
                    if (b > a) {
                        appended = flowMeasure.getSegment(a, b, flowDst, true)
                    }
                    if (to > len) {
                        val head = to - len
                        flowMeasure.getSegment(0f, head.coerceAtMost(len), flowDst, appended)
                    }
                    canvas.drawPath(flowDst, flowPaint)
                }
            }
            val fm = charPaint.fontMetrics
            val charBase = rt + pad - fm.ascent
            canvas.drawText(char, w / 2f, charBase, charPaint)
            var bottom = charBase + fm.descent
            if (pinyin.isNotEmpty()) {
                val pfm = pyPaint.fontMetrics
                val pyBase = bottom + 3f * dm.density - pfm.ascent
                canvas.drawText(pinyin, w / 2f, pyBase, pyPaint)
                bottom = pyBase + pfm.descent
            }
            meaningLayout?.let { ml ->
                canvas.save()
                canvas.translate(pad, bottom + gap * 2f)
                ml.draw(canvas)
                canvas.restore()
            }
            if (showDetail) {
                val bottomPad = if (arrowUp) pad else pad + arrowH
                canvas.drawText(
                    "详情 ›",
                    w - pad,
                    h - bottomPad - 3f * dm.density,
                    detPaint
                )
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (!showDetail) return super.onTouchEvent(event)
            if (event.action == MotionEvent.ACTION_UP) {
                val bottomPad = if (arrowUp) pad else pad + arrowH
                if (event.y > height - bottomPad - detH) {
                    onDetail?.invoke()
                }
            }
            return true
        }
    }

    fun createBookmark(): Bookmark? {
        val page = relativePage(selectStart.relativePagePos)
        page.getTextChapter().let { chapter ->
            ReadBook.book?.let { book ->
                return book.createBookMark().apply {
                    chapterIndex = page.chapterIndex
                    chapterPos = chapter.getReadLength(page.index) +
                            page.getPosByLineColumn(selectStart.lineIndex, selectStart.columnIndex)
                    chapterName = chapter.title
                    bookText = getSelectedText()
                }
            }
        }
        return null
    }

    fun createHighlight(style: HighlightStyle): BookHighlight? {
        val book = ReadBook.book ?: return null
        val startPage = relativePage(selectStart.relativePagePos)
        val endPage = relativePage(selectEnd.relativePagePos)
        if (startPage.chapterIndex != endPage.chapterIndex) return null
        val startLine = startPage.getLine(selectStart.lineIndex)
        val endLine = endPage.getLine(selectEnd.lineIndex)
        if (startLine.isTitle || endLine.isTitle) return null
        val chapter = startPage.getTextChapter()
        if (!chapter.isForBook(book)) return null
        val titleLength = chapter.layoutTitleLength.takeIf { it >= 0 } ?: return null
        val endLength = highlightSelectionEndLength(selectEnd.columnIndex) {
            endLine.getColumn(selectEnd.columnIndex).positionLength
        }
        val rawStart = chapter.getReadLength(startPage.index) +
                startPage.getPosByLineColumn(selectStart.lineIndex, selectStart.columnIndex)
        val rawEnd = chapter.getReadLength(endPage.index) +
                endPage.getPosByLineColumn(selectEnd.lineIndex, selectEnd.columnIndex) + endLength
        val bodyStart = (rawStart - titleLength).coerceAtLeast(0)
        val bodyEnd = (rawEnd - titleLength).coerceAtLeast(0)
        if (bodyEnd <= bodyStart) return null
        val bookText = getSelectedText()
        if (!bookText.hasHighlightableText()) return null
        ReadBook.anchoredHighlightsOfChapter(chapter, titleLength)
            .lastOrNull { (_, anchor) -> anchor.start == bodyStart && anchor.end == bodyEnd }
            ?.first?.let { return it }
        return BookHighlight(
            bookUrl = book.bookUrl,
            chapterUrl = chapter.chapter.url,
            bookName = book.name,
            bookAuthor = book.author,
            chapterIndex = startPage.chapterIndex,
            chapterPos = bodyStart + titleLength,
            chapterPosEnd = bodyEnd + titleLength,
            layoutTitleLength = titleLength,
            chapterName = chapter.title,
            bookText = bookText
        ).apply { applyStyle(style) }
    }

    private fun notifyHighlightClick(
        column: TextBaseColumn,
        textPos: TextPos,
        page: TextPage,
        line: TextLine,
        relativeOffset: Float
    ): Boolean {
        if (AppConfig.highlightActionTrigger == "off") return false
        val x = column.start + callBack.imgBgPaddingStart
        val y = line.lineTop + relativeOffset + callBack.headerHeight
        highlightAt(column, textPos, page)?.let {
            callBack.onHighlightClick(it, x, y)
            return true
        }
        highlightRuleAt(column, textPos, page)?.let {
            callBack.onHighlightRuleClick(it.ruleId, x, y)
            return true
        }
        return false
    }

    private fun highlightAt(
        column: TextBaseColumn,
        textPos: TextPos,
        page: TextPage
    ): BookHighlight? {
        val book = ReadBook.book ?: return null
        val chapter = page.getTextChapter()
        if (!chapter.isForBook(book)) return null
        if (page.getLine(textPos.lineIndex).isTitle) return null
        val titleLength = chapter.layoutTitleLength.takeIf { it >= 0 } ?: return null
        val rawColumnStart = chapter.getReadLength(page.index) +
                page.getPosByLineColumn(textPos.lineIndex, textPos.columnIndex)
        val columnStart = (rawColumnStart - titleLength).coerceAtLeast(0)
        val columnEnd = (rawColumnStart + column.positionLength - titleLength).coerceAtLeast(0)
        return ReadBook.anchoredHighlightsOfChapter(chapter, titleLength)
            .lastOrNull { (_, anchor) ->
                highlightRangeIntersects(columnStart, columnEnd, anchor.start, anchor.end)
            }
            ?.first
    }

    private fun highlightRuleAt(
        column: TextBaseColumn,
        textPos: TextPos,
        page: TextPage
    ): HighlightRuleMatcher.RuleMatch? {
        val book = ReadBook.book ?: return null
        val chapter = page.getTextChapter()
        if (!chapter.isForBook(book)) return null
        val line = page.getLine(textPos.lineIndex)
        val columnStart = chapter.getReadLength(page.index) +
                page.getPosByLineColumn(textPos.lineIndex, textPos.columnIndex)
        val columnEnd = columnStart + column.positionLength
        return highlightRuleAtColumn(
            ReadBook.ruleMatchesOfChapter(chapter),
            columnStart,
            columnEnd,
            line.isTitle
        )
    }

    private fun relativeOffset(relativePos: Int): Float {
        return when (relativePos) {
            0 -> pageOffset.toFloat()
            1 -> pageOffset + textPage.height
            else -> pageOffset + textPage.height + pageFactory.nextPage.height
        }
    }

    fun relativePage(relativePos: Int): TextPage {
        return when (relativePos) {
            0 -> textPage
            1 -> pageFactory.nextPage
            else -> pageFactory.nextPlusPage
        }
    }

    fun setAutoPager(autoPager: AutoPager?) {
        this.autoPager = autoPager
    }

    fun setIsScroll(value: Boolean) {
        isScroll = value
    }

    override fun canScrollVertically(direction: Int): Boolean {
        return callBack.isScroll && pageFactory.hasNext()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                longScreenshot = true
                scrollY = 0
            }

            MotionEvent.ACTION_UP -> {
                longScreenshot = false
                scrollY = 0
            }
        }
        return callBack.onLongScreenshotTouchEvent(event)
    }

    companion object {
        /** 年号+年，如「贞观三年」 */
        private val KOTLIN_YEAR_RE = Regex("([\u4e00-\u9fff]{2,4})([一二三四五六七八九十百]+)年")
        /** 月份，如「二月」「十二月」 */
        private val KOTLIN_MONTH_RE = Regex("([一二三四五六七八九十]+)月")

        private val renderThread by lazy {
            Executors.newSingleThreadExecutor {
                Thread(it, "TextPageRender")
            }
        }
        private val cursorWidth = 24.dpToPx()

        @Volatile
        private var pinyinMap: Map<String, String>? = null

        fun charPinyin(context: Context, ch: String): String? {
            val map = pinyinMap ?: synchronized(this) {
                val loaded = HashMap<String, String>(24000)
                runCatching {
                    context.applicationContext.assets.open("char_pinyin.txt")
                        .bufferedReader()
                        .useLines { lines ->
                            lines.forEach { line ->
                                val tab = line.indexOf('\t')
                                if (tab > 0) {
                                    loaded[line.substring(0, tab)] = line.substring(tab + 1)
                                }
                            }
                        }
                }
                pinyinMap = loaded
                loaded
            }
            return map[ch]?.substringBefore(',')
        }

        /** 全部读音，给字详情页 */
        fun charPinyinAll(context: Context, ch: String): String? {
            charPinyin(context, ch)
            return pinyinMap?.get(ch)
        }

        @Volatile
        private var dictMap: Map<String, String>? = null

        fun preloadDict(context: Context) {
            charMeaning(context, "\u0000")
        }

        fun charMeaning(context: Context, ch: String): String? {
            val map = dictMap ?: synchronized(this) {
                val loaded = HashMap<String, String>(18000)
                runCatching {
                    context.applicationContext.assets.open("char_dict.txt")
                        .bufferedReader()
                        .useLines { lines ->
                            lines.forEach { line ->
                                val a = line.indexOf('\t')
                                val b = line.indexOf('\t', a + 1)
                                if (a > 0 && b > a) {
                                    loaded[line.substring(0, a)] = line.substring(b + 1)
                                }
                            }
                        }
                }
                dictMap = loaded
                loaded
            }
            return map[ch]
        }
    }

    interface CallBack {
        val headerHeight: Int
        val imgBgPaddingStart: Int
        val pageFactory: TextPageFactory
        val pageDelegate: PageDelegate?
        val isScroll: Boolean
        fun onReadScroll(offset: Int)
        var isSelectingSearchResult: Boolean
        fun upSelectedStart(x: Float, y: Float, top: Float)
        fun upSelectedEnd(x: Float, y: Float)
        fun onImageLongPress(x: Float, y: Float, src: String)
        fun onCancelSelect()
        fun onLongScreenshotTouchEvent(event: MotionEvent): Boolean
        fun oldClickImg(src: String): Boolean
        fun clickImg(click: String, src: String)
        fun onReviewClick(paragraphNum: Int, count: Int, chapterIndex: Int)
        fun onHighlightClick(highlight: BookHighlight, x: Float, y: Float)
        fun onHighlightRuleClick(ruleId: Long, x: Float, y: Float)

        /**
         * 点字详情请求出口（B1 接线）：View 层只打包命中结果抛给宿主 Compose 层，
         * 由统一自绘 InkHalfSheet 覆盖层渲染；View 内不再直接弹 Fragment / Dialog。
         */
        fun openReaderSheet(request: ReaderDetailRequest)
    }

    private fun resolveReviewId(textLine: TextLine): Int {
        if (textLine.isTitle) return -1
        val reviewId = textLine.paragraphNum - textLine.reviewTitleOffset
        return if (reviewId > 0) reviewId else textLine.paragraphNum
    }
}

internal fun highlightRangeIntersects(
    columnStart: Int,
    columnEnd: Int,
    rangeStart: Int,
    rangeEnd: Int
): Boolean = columnStart < columnEnd && rangeStart < rangeEnd &&
        columnStart < rangeEnd && columnEnd > rangeStart

internal fun highlightRuleAtColumn(
    matches: List<HighlightRuleMatcher.RuleMatch>,
    columnStart: Int,
    columnEnd: Int,
    isTitle: Boolean
): HighlightRuleMatcher.RuleMatch? = matches.lastOrNull {
    (if (isTitle) it.applyToTitle else it.applyToBody) &&
            highlightRangeIntersects(columnStart, columnEnd, it.start, it.end)
}

internal inline fun highlightSelectionEndLength(
    columnIndex: Int,
    columnLength: () -> Int
): Int = if (columnIndex < 0) 0 else columnLength()

internal fun String.hasHighlightableText(): Boolean = any { it != '\r' && it != '\n' }
