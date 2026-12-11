package io.legado.app.ui.book.read.ink

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import io.legado.app.constant.PreferKey
import io.legado.app.data.entities.BookHighlight
import io.legado.app.help.HighlightStyle
import io.legado.app.help.HighlightStyles
import io.legado.app.help.config.AppConfig
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.page.entities.TextChapter
import io.legado.app.ui.book.read.vertical.VerticalPage
import io.legado.app.ui.book.read.vertical.verticalBodyText
import io.legado.app.ui.book.read.vertical.verticalTitle
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getPrefString

/**
 * 选区来源宿主（N05 接线件）：把「正文长按 → 选中文本 → 高亮内核」这条链真接起来。
 *
 * 断点（改动前，逐条 file:line）：
 *  - `ink/InkReadController.kt:565` `onCenterLongPress` 是空实现（注释「文字选择通道后续接入」），
 *    长按正文什么都不发生 → 选区草稿永远为空；
 *  - `ink/InkReadController.kt:656` `isTextSelected()` 恒 false，壳层永远认为「没有选中」；
 *  - `ink/InkSelectionController.kt` / `InkSelectionOverlay.kt` / `InkHighlightActionMenu.kt`
 *    三件**全仓无宿主**（`git grep` 只命中 ink 包自身），选区 / 高亮面是孤岛；
 *  - `ink/InkReadController.kt:421` `createHighlightDraftFromPage` 自认「选区通道（N05）未上线前，
 *    以当前页快照 provisional 装填」——旧路是整页冒充选区，不是真选中段。
 *
 * 段口径（本件统一的不含端口径，见《未闭合并原因.md》未闭合②）：
 *  - [InkSelectionDraft.end] 一律为「末字**后一位**」（不含端）：与
 *    `InkSelectionModel.kt:75`（`length = end - start`）、`InkHighlightCore.kt:98-131`
 *    （`bodyEnd` 需满足 `end - start == bookText.length`，`HighlightAnchor.reanchor` 口径）一致；
 *  - 核心件 `InkSelectionCore.snap/drag` 现状把「末字下标（含）」写进 `end`，且其 `selectedText`
 *    用 `substring(start, end)` 会丢末字；本件**不改核心件、不改既有单测**（那 4 条按含端写），
 *    改由 [normalize] / [toRaw] 在宿主侧做双向换算，核心件只当「偏移吸附 / 交叉翻转」纯算法用。
 *
 * 职责边界：
 *  - 只做「取数 + 换算 + 转发」：字位表 / 正文 / 标题长度全部现取（引擎当前页 + `ReadBook`），
 *    不存第二份章文本 / 进度 / 样式真值（R5）；
 *  - 落库一律走 `ReadBook` 既有方法（经 [InkSelectionController.confirmHighlight]）；
 *    不新建表、不新增偏好键；
 *  - 不改冻结契约（`VerticalLayoutEngine` 三方法 / `BubbleResolver.resolve` 五子类 / `ContextAnchor` /
 *    包名 `com.legado.app` / keystore `luowen` 一律未动）。
 *
 * @param pageProvider 引擎当前页（`VerticalPageView.page`）；未排版返回 null。
 * @param chapterProvider 当前章；缺省 `ReadBook.curTextChapter`。
 * @param highlightsProvider 本书高亮列表；缺省 `ReadBook.highlights`（内部再按章过滤）。
 * @param appContext 读「上次高亮样式」偏好用；为 null 时回落预置样式。
 */
class InkSelectionHost(
    private val pageProvider: () -> VerticalPage?,
    private val chapterProvider: () -> TextChapter? = { ReadBook.curTextChapter },
    private val highlightsProvider: () -> List<BookHighlight> = { ReadBook.highlights },
    private val appContext: Context? = null,
) {

    // 文本流缓存：章正文 / 标题串引用未变则复用折叠结果，避免每次长按 / 拖动重扫全文。
    private var cachedBody: String? = null
    private var cachedTitle: String? = null
    private var cachedStream: InkSelectionSource.BodyStream? = null

    /** 已绑定的章 url（[syncChapter] 用；null = 尚未绑定）。 */
    private var boundChapterUrl: String? = null

    /** 已访问页槽表（`pageIndex -> 槽`，写入序 LinkedList；条目上限 [PAGE_SLOT_CACHE_LIMIT]）。 */
    private val pageSlotCache = LinkedHashMap<Int, List<InkGlyphSlot>>()

    /** 选区 / 高亮控制器：字位与正文全部换成**正文坐标**灌入，内核沿用既有口径。 */
    val selection: InkSelectionController = InkSelectionController(
        glyphs = { glyphs() },
        bodyText = { stream()?.bodyText.orEmpty() },
        titleLength = { layoutTitleLength() },
        chapterHighlights = { chapterScopedHighlights() },
    )

    /** 当前选区草稿（不含端口径，Compose 可观察）；null = 未选中。 */
    val draft: InkSelectionDraft? get() = selection.state.draft

    /** 正在编辑的高亮（动作菜单目标）。 */
    val editingHighlight: BookHighlight? get() = selection.state.editingHighlight

    /**
     * 高亮集修订号：样式回写 / 删除 / 新建后自增，供覆盖层重组重算渲染带。
     * （`ReadBook.highlights` 非 Compose 状态，不主动通知重组；此处做唯一的重绘信号。）
     */
    var revision by mutableStateOf(0)
        private set

    /**
     * 批注面板是否开着。
     *
     * 面板开关原本是 `InkSelectionLayer` 的局部 `remember`，壳与宿主看不见它 —— 于是返回键会
     * 「一次退两层」（先清草稿+编辑目标，面板才跟着消失），面板开着时点正文也还能换目标/起新选区。
     * 收到宿主后：[InkReaderShell.handleBack] 可先关面板，层内的页面外点击也能统一收敛。
     */
    var notePanelOpen by mutableStateOf(false)
        private set

    fun openNotePanel() {
        if (notePanelOpen) return
        notePanelOpen = true
        revision++
    }

    fun closeNotePanel() {
        if (!notePanelOpen) return
        notePanelOpen = false
        revision++
    }

    /**
     * 正文长按进入选词。
     *
     * @param streamOffset 引擎命中给的字符流下标（[CharHit.offset]）。
     * @param selectParagraph 偏好 `AppConfig.longPressSelectParagraph`（长按整段）。
     * @return 是否真的进入选区（标题字 / 空白位 / 未排版 / 无章全部 false，由调用侧放行其它手势）。
     */
    fun beginAt(streamOffset: Int, selectParagraph: Boolean): Boolean {
        val text = stream() ?: return false
        if (text.isTitle(streamOffset)) return false
        val bodyOffset = text.bodyIndexOf(streamOffset)
        if (bodyOffset < 0) return false
        val raw = InkSelectionCore.snap(
            glyphs = glyphs(),
            bodyText = text.bodyText,
            hitOffset = bodyOffset,
            level = InkSelectionLevel.WORD,
            selectParagraph = selectParagraph,
        ) ?: return false
        selection.state.openDraft(normalize(raw))
        return selection.state.draft != null
    }

    /**
     * 拖起点手柄到正文偏移（手柄手势尚未接入手势层，本入口供单测 / 后续批次）。
     * 落空保持原选区。
     */
    fun dragStartTo(bodyOffset: Int) {
        if (clearIfChapterChanged()) return
        val current = draft ?: return
        val next = InkSelectionCore.dragStart(
            glyphs = glyphs(),
            bodyText = stream()?.bodyText.orEmpty(),
            draft = toRaw(current),
            newOffset = bodyOffset,
        ) ?: return
        selection.state.openDraft(normalize(next))
    }

    /** 拖终点手柄到正文偏移；落空保持原选区。 */
    fun dragEndTo(bodyOffset: Int) {
        if (clearIfChapterChanged()) return
        val current = draft ?: return
        val next = InkSelectionCore.dragEnd(
            glyphs = glyphs(),
            bodyText = stream()?.bodyText.orEmpty(),
            draft = toRaw(current),
            newOffset = bodyOffset,
        ) ?: return
        selection.state.openDraft(normalize(next))
    }

    /**
     * 换章守卫（W16-B RACE-02）：草稿记的是上一章的正文偏移，章已换但清场还没跑到时，
     * 拖动 / 换档 / 续选会拿新章字位算出脏区间。命中即清场并返回 true。
     * 与 `confirm` 同一判据（`currentUrl` 与 `boundChapterUrl` 都有值且不等才算换章），
     * 首轮正常加载（`boundChapterUrl == null`）不会被误伤。
     */
    private fun clearIfChapterChanged(): Boolean {
        val currentUrl = chapterProvider()?.chapter?.url
        if (currentUrl != null && boundChapterUrl != null && currentUrl != boundChapterUrl) {
            cancel()
            revision++
            return true
        }
        return false
    }

    /**
     * 取消选区（点空白 / 返回键 / 菜单「取消 / 关闭」）。
     *
     * 顺手复位批注面板：菜单「关闭 / 复制」走的也是本入口，面板 flag 不收会让下一次
     * `openNotePanel()` 被幂等守卫挡住（W12-D 洞 2）。
     */
    fun cancel() {
        notePanelOpen = false
        selection.cancel()
    }

    /**
     * 把当前选区落成高亮（`ReadBook.addHighlight` 既有通道）。
     * 落库成功后清掉选区草稿、保留编辑目标，避免「选区菜单」与「高亮动作菜单」同时在场。
     */
    fun confirm(style: HighlightStyle = lastStyle()): BookHighlight? {
        // 换章竞态（W11-B P1-1）：草稿记的是上一章的正文偏移，章已换但清场还没跑到时落库，
        // 会把旧偏移+旧摘录挂到新章 url 上（同文异章就误锚）。宁可让用户重选，也不跨章错锚。
        // 判据统一收在 clearIfChapterChanged()，拖动 / 换档 / 续选复用同一份（W16-B RACE-02）。
        if (clearIfChapterChanged()) return null
        // 摘录上限兜底（W11-B E-015）：基线段 `buildDraftHighlight` 不裁摘录，超 5000 字会入库
        // 一份超大高亮。这里在确认前把草稿终点收窄到 start+上限，保证「摘录长度 == 区间长度」，
        // 不给上层留下会脱钩的长区间。上限与 `InkHighlightCore.MAX_BOOK_TEXT_LENGTH` 同值。
        val draft = selection.state.draft
        if (draft != null && draft.length > MAX_HIGHLIGHT_TEXT_LENGTH) {
            dragEndTo(draft.start.offset + MAX_HIGHLIGHT_TEXT_LENGTH)
            // 收窄可能落空（当前页字位为空 / 吸附锚点不存在），此时不能静默落库超大记录。
            if ((selection.state.draft?.length ?: 0) > MAX_HIGHLIGHT_TEXT_LENGTH) {
                cancel()
                revision++
                return null
            }
        }
        val created = selection.confirmHighlight(style)
        if (created != null) {
            selection.state.openDraft(null)
            revision++
        }
        return created
    }

    /** 样式回写（同时记「上次样式」，对齐旧 `onHighlightStyleChanged`）。 */
    fun applyStyle(highlight: BookHighlight, style: HighlightStyle = lastStyle()) {
        selection.applyStyle(highlight, style)
        revision++
    }

    /** 删除高亮（`ReadBook.removeHighlight`）。 */
    fun delete(highlight: BookHighlight) {
        selection.delete(highlight)
        // 删除后批注面板不再有目标：不收 flag 会让下次进编辑态面板自弹（W16-B STATE-01）。
        notePanelOpen = false
        revision++
    }

    /** 点按引擎流下标命中已有高亮；未命中 / 标题字返回 null（旧 `highlightAt`）。 */
    fun hitAt(streamOffset: Int): BookHighlight? {
        val text = stream() ?: return null
        val bodyOffset = text.bodyIndexOf(streamOffset)
        if (bodyOffset < 0) return null
        return selection.hitHighlight(bodyOffset)
    }

    /** 当前页高亮渲染带（正文坐标；只取当前页区间，不把全章带一次画完）。 */
    fun bands(): List<InkHighlightRenderCore.InkRenderBand> {
        // 读一次修订号：让组合期计算出的渲染带依赖高亮集变化（样式 / 删除 / 新建即重算），
        // 同时 pageTick 引起的重组会重新调用本方法，翻页后不会留着上一页的带。
        val revision = this.revision
        if (revision < 0) return emptyList()
        val range = InkSelectionSource.pageBodyRange(pageProvider(), stream()) ?: return emptyList()
        return selection.renderBands(range.first, range.last + 1)
    }

    /**
     * 正文区间 → 逐行字框（覆盖层按行落笔，跨行高亮不再糊成一块）。
     * 空区间 / 未排版返回空表。
     */
    fun rectsFor(start: Int, endExclusive: Int): List<Rect> {
        val page = pageProvider()
        if (page == null) return emptyList()
        // 逐行框按「页实例 + 区间」记忆化：覆盖层一帧里每条带都会来问一次，之前每次都全页扫。
        // 页实例变了（翻页/重排换页对象）就整表丢弃，键是 start/end 两个 Int 拼的 Long。
        if (page !== rectsCachePage) {
            rectsCache.clear()
            rectsCacheRects = 0
            rectsCachePage = page
        }
        val key = (start.toLong() shl 32) xor (endExclusive.toLong() and 0xFFFFFFFFL)
        val cached = rectsCache[key]
        if (cached != null) return cached
        val built = InkSelectionSource.lineRectsOf(page, stream(), start, endExclusive)
            .map { Rect(it.left, it.top, it.right, it.bottom) }
        // 单条超长带不进缓存：它一条就能吃掉整个框预算，还会把其它热带的条目全挤掉。
        if (built.size <= RECTS_CACHE_SINGLE_LIMIT) {
            // 同键覆盖（页实例复用但区间重算）先把旧框数扣掉，否则记账漂移会让淘汰提前（W16-B LOOP-02）。
            rectsCache.put(key, built)?.let { rectsCacheRects -= it.size }
            rectsCacheRects += built.size
            trimRectsCache()
        }
        return built
    }

    /**
     * 按「总框数预算 + 条数上限」逐条淘汰最久未用（`accessOrder = true`）。
     * 之前是「条数到 64 就整表 clear()」：重度批注的书一页可能上百条带，整表清空会让每帧都全丢重算，
     * 命中率降到个位数（W15-B 仿真：200 带时 0.9%），等于白做缓存。
     */
    private fun trimRectsCache() {
        while (rectsCacheRects > RECTS_CACHE_RECT_BUDGET || rectsCache.size > RECTS_CACHE_LIMIT) {
            val eldest = rectsCache.entries.iterator()
            if (!eldest.hasNext()) {
                rectsCacheRects = 0
                return
            }
            val entry = eldest.next()
            rectsCacheRects -= entry.value.size
            eldest.remove()
        }
    }

    /** 正文字位矩形（覆盖层 `anchorRect` 回算）；越界 / 未排版返回 null。 */
    fun boxFor(bodyOffset: Int): Rect? =
        InkSelectionSource.boxOfBody(pageProvider(), stream(), bodyOffset)?.let {
            Rect(it.left, it.top, it.right, it.bottom)
        }

    /** 当前选区摘录（复制 / 书摘入口）。 */
    fun selectedText(): String = selection.state.draft?.selectedText.orEmpty()

    /** 选区字数（0 = 未选中）。 */
    fun selectionLength(): Int = selection.state.draft?.length ?: 0

    /** 无选区且无编辑目标时，覆盖层可整层跳过绘制。 */
    fun isIdle(): Boolean =
        selection.state.draft == null && selection.state.editingHighlight == null

    /**
     * 上次使用的高亮样式：读 `PreferKey.highlightLastStyle` 的 style JSON（旧
     * `ReadBook.saveLastHighlightStyle` 写入口径），解析失败回落预置首个样式。
     */
    fun lastStyle(): HighlightStyle {
        val raw = appContext?.getPrefString(PreferKey.highlightLastStyle)
        if (!raw.isNullOrBlank()) {
            GSON.fromJsonObject<HighlightStyle>(raw).getOrNull()?.let { return it.normalized() }
        }
        return HighlightStyles.presets.first()
    }

    /** 正文字位槽（正文下标）。
     *
     * 跨页（W1-L3-1 结论：不改引擎、零索引跳转）：每次调用把**当前页**槽表按 `pageIndex` 记入
     * [pageSlotCache]，再返回本章**已访问页**的并集（按正文偏移升序）。
     * 复用依据：`InkGlyphSlot` 只夹带正文偏移与段落包络，不含 rect —— 重排只改几何，
     * 偏移稳定，故缓存槽表在重排后仍然有效；跨页端点吸附只需偏移序。
     * 代价：只有「本次会话已翻到的页」参与跨页选区（未访问页要等翻到，见《未闭合并原因.md》⑤）。
     */
    private fun glyphs(): List<InkGlyphSlot> {
        val current = InkSelectionSource.glyphsOf(pageProvider(), stream())
        val pageIndex = pageProvider()?.pageIndex
        if (pageIndex != null && current.isNotEmpty()) {
            pageSlotCache.remove(pageIndex)
            pageSlotCache[pageIndex] = current
            while (pageSlotCache.size > PAGE_SLOT_CACHE_LIMIT) {
                val eldest = pageSlotCache.keys.firstOrNull() ?: break
                pageSlotCache.remove(eldest)
            }
        }
        if (pageSlotCache.size <= 1) return current
        val merged = ArrayList<InkGlyphSlot>(current.size * 2)
        pageSlotCache.values.forEach { merged.addAll(it) }
        merged.sortBy { it.offset }
        return merged
    }

    /** 当前章高亮：按 `chapterUrl` 过滤，避免别章摘录在同文异章上误锚。 */
    private fun chapterScopedHighlights(): List<BookHighlight> {
        val chapterUrl = chapterProvider()?.chapter?.url ?: return emptyList()
        return highlightsProvider().filter { it.chapterUrl == chapterUrl }
    }

    /**
     * 布局标题长度（`BookHighlight.chapterPos` 口径：章内布局位置 = 正文偏移 + 标题长度）。
     *
     * 取**折叠流自己算出的标题格数**（`BodyStream.titleCellCount`），不在宿主侧重算第二份
     * 「去空白字数」：同一份规则只留一处，未来空白谓词（NBSP / trim）调整时不会两边分叉。
     * 旧面用 `chapter.title.length`（原始标题串，含空格与行尾换行）会与字流错开一个「标题内空白数」，
     * 新写的高亮跨代回锚（`HighlightAnchor.reanchor`）会整体漂移 —— 见 W8-A《结论.md》R1。
     *
     * 章未就绪返回 -1，由 [InkHighlightCore.buildDraftHighlight] 拒绝落库。
     */
    private fun layoutTitleLength(): Int = stream()?.titleCellCount ?: -1

    /**
     * 已落库高亮首字的**正文偏移**（章内布局位置 − 布局标题长度）。
     * 编辑态菜单靠它回算字位框来决定贴顶 / 贴底（W13-A M2）；标题长度未知时按当前字流兜底。
     */
    fun bodyOffsetOf(highlight: BookHighlight): Int {
        val titleLength = highlight.layoutTitleLength.takeIf { it >= 0 }
            ?: (stream()?.titleCellCount ?: 0)
        return (highlight.chapterPos - titleLength).coerceAtLeast(0)
    }

    /** 本章文本流（标题 + 正文折叠），串引用未变即复用。 */
    private fun stream(): InkSelectionSource.BodyStream? {
        val chapter = chapterProvider() ?: return null
        val body = chapter.verticalBodyText()
        val title = chapter.verticalTitle().orEmpty()
        val cached = cachedStream
        if (cached != null && cachedBody === body && cachedTitle === title) return cached
        val built = InkSelectionSource.of(title, body)
        cachedBody = body
        cachedTitle = title
        cachedStream = built
        return built
    }

    /** 核心件含端草稿 → 本件不含端草稿（摘录按正文重算，不用核心件那版丢末字的串）。 */
    private fun normalize(raw: InkSelectionDraft): InkSelectionDraft =
        InkSelectionSource.toExclusive(raw, stream()?.bodyText.orEmpty())

    /** 本件不含端草稿 → 核心件含端入参（拖动换算用）。 */
    private fun toRaw(draft: InkSelectionDraft): InkSelectionDraft =
        InkSelectionSource.toInclusive(draft)

    // ── 以下为 W1/W2 深挖批新增入口（纯追加，不改上面任何语义） ──────────────────

    /**
     * 点按已有高亮 → 进入编辑（旧面「点高亮弹菜单」）。壳侧命中后调用本入口，
     * 不在壳里直接摸 `selection.state`，保持 state 只由宿主收口。
     */
    fun editExisting(highlight: BookHighlight) {
        selection.state.setEditing(highlight)
        revision++
    }

    /**
     * 保存批注：摘录沿用高亮自身 `bookText`，note 由 [InkSelectionController.saveNote] 按
     * `InkHighlightCore.clampNote` 截断后落库（空串 = 清批注，高亮本身保留）。
     *
     * @return 是否真的写库（无编辑目标时 false）。
     */
    fun saveNote(note: String): Boolean {
        val target = selection.state.editingHighlight ?: return false
        selection.saveNote(target, target.bookText, note)
        revision++
        return true
    }

    /**
     * 章切换同步：换章后草稿、编辑目标、文本流缓存全部失效。
     *
     * 调用侧（壳）在「章 url 变化」时调一次即可；重复调用同 url 是空操作。
     * 触发原因：`draft` 与 `editingHighlight` 都带章内偏移，跨章残留会指向另一章的同名位置。
     */
    /**
     * 剪贴板文本（三态，见 [InkClipText]）：原文 + 出处（书名/作者/章名/页码）由宿主现取，
     * 页面层只管「选哪种格式」。
     *
     * @param format 目标格式。
     * @param text 待复制正文；缺省取当前选区摘录（编辑态复制请显式传 `editingHighlight.bookText`）。
     */
    fun clipText(format: ClipFormat, text: String = selectedText()): String {
        if (text.isEmpty()) return ""
        val book = ReadBook.book
        val chapter = ReadBook.curTextChapter
        val page = (pageProvider()?.pageIndex ?: -1) + 1
        return InkClipText.format(
            f = format,
            text = text,
            bookName = book?.name.orEmpty(),
            author = book?.author.orEmpty(),
            chapterTitle = chapter?.title.orEmpty(),
            page = page,
        )
    }

    /**
     * 换选区粒度（字 / 词 / 段）：以当前选区起点为落点重吸附，仍出**不含端**草稿。
     *
     * @return 是否成功换档（无选区 / 章未就绪 / 吸附落空返回 false，原选区保持不变）。
     */
    fun resnap(level: InkSelectionLevel): Boolean {
        if (clearIfChapterChanged()) return false
        val current = selection.state.draft ?: return false
        val text = stream() ?: return false
        val raw = InkSelectionCore.snap(
            glyphs = glyphs(),
            bodyText = text.bodyText,
            hitOffset = current.start.offset,
            level = level,
            selectParagraph = level == InkSelectionLevel.PARAGRAPH,
        ) ?: return false
        selection.state.openDraft(normalize(raw))
        return true
    }

    /**
     * 翻页续选（跨页选区的可用形态，不需要引擎新增只读缝）：选区在场时把终点延到
     * **当前页末字**，于是「选区→翻页→再长按收紧」或「拖柄拖到页尾→翻页→继续拖」都能跨页。
     *
     * @return 是否真的延展（无选区 / 无页区间 / 终点已在页尾或更远 → false）。
     */
    fun extendToCurrentPageEnd(): Boolean {
        if (clearIfChapterChanged()) return false
        val current = selection.state.draft ?: return false
        val range = InkSelectionSource.pageBodyRange(pageProvider(), stream()) ?: return false
        val pageEndExclusive = range.last + 1
        if (pageEndExclusive <= current.end.offset) return false
        dragEndTo(range.last)
        return true
    }

    /** 页面明暗（真值来自 `AppConfig.isNightTheme`，不是系统暗色推断）。 */
    fun pageTone(): PageTone = if (AppConfig.isNightTheme) PageTone.DARK else PageTone.LIGHT

    /** 烛光叠层是否在场：在场时带色降饱和偏暖（`InkBandColor.bandColorCandle`）。 */
    var candlelight: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            revision++
        }

    /**
     * 一次清场：草稿 + 编辑目标 + 面板占位。
     *
     * 半屏菜单 / 目录 / 设置这类「整屏换面」的操作开屏前必须调一次，否则关掉半屏回来
     * 会看到上次残留的草稿或仍在编辑的高亮（W7-B 接缝 S5 的 054/056 两条断言）。
     * 与 [cancel] 的区别：cancel 只清草稿、保留编辑目标；本入口两者都清。
     */
    fun dismissSelection() {
        notePanelOpen = false
        if (selection.state.draft != null) selection.cancel()
        selection.state.clearEditing()
        revision++
    }

    fun syncChapter(url: String?) {
        if (boundChapterUrl == url) return
        boundChapterUrl = url
        notePanelOpen = false   // 换章连面板一起收，否则下次点「批注」被幂等守卫拦住（W12-D 洞 1）
        selection.cancel()
        selection.state.clearEditing()
        cachedBody = null
        cachedTitle = null
        cachedStream = null
        pageSlotCache.clear()
        revision++
    }

    /** 逐行框记忆化：按页实例失效，容量有限（一次选区/一屏带不会超过几十个区间）。 */
    private var rectsCachePage: VerticalPage? = null
    private val rectsCache = LinkedHashMap<Long, List<Rect>>(16, 0.75f, true)
    private var rectsCacheRects = 0

    private companion object {
        /** 跨页槽表缓存页数上限（一次会话里前后各几页足够；超出丢最早访问的页）。 */
        const val PAGE_SLOT_CACHE_LIMIT = 12

        /** 逐行框缓存条数上限（超过整表丢弃，避免长会话里越攒越多）。 */
        const val RECTS_CACHE_LIMIT = 256

        /** 逐行框缓存的总框数预算（超出按最久未用逐条淘汰，约 20000 × 16B ≈ 320KB 上限）。 */
        const val RECTS_CACHE_RECT_BUDGET = 20000

        /** 单条带超过这么多框就不入缓存（超长选区一次能吃掉整个预算）。 */
        const val RECTS_CACHE_SINGLE_LIMIT = 1500

        /** 单条高亮摘录上限（与 `InkHighlightCore.MAX_BOOK_TEXT_LENGTH` 同值，基线未提供公开常量）。 */
        const val MAX_HIGHLIGHT_TEXT_LENGTH = 5000
    }
}
