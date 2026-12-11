package io.legado.app.ui.book.read.ink

/**
 * 脚注路由（A7：点锚点跳注释 / 回跳 / 跨页定位）。
 *
 * 职责边界：
 *  - **只做编排**：章内索引由 [InkFootnoteJumpCore] 算；面板显隐、登记表、跳章仍然归
 *    `InkReadController.footnoteState` 与 `ReadBook`（唯一状态源，R5），本件不存第二份
 *    面板状态、不存章 / 页真值；
 *  - 端口 [InkFootnotePort] 由装配层（`InkReaderBook`）把控制器与 ReadBook 能力灌进来，
 *    本件不持 Activity / View / Context，普通 JVM 单测可用假端口构造。
 *
 * 三条链路：
 *  1. **点锚点 → 开注释**：正文点上标（[onTapChar] 命中跨度）→ 开面板；
 *  2. **跨页定位**：注文页与上标页不同 → 先记回跳目标，再跳注文页，再开面板；
 *     目标页自证不过（偏移口径错位）→ 不跳页，只开面板（不伪造可达）；
 *  3. **回跳**：面板上的「返回正文」走 [back]，回到跳走前的章 / 页。
 *
 * 未闭合并（见桶内 `未闭合.md`）：系统返回键回跳需给 `InkBackResult` 增一档或改
 * `ReaderShellHost` 契约，属共享面，本批不动；面板「返回正文」按钮已覆盖用户主路径。
 */
class InkFootnoteRoute(private val port: InkFootnotePort) {

    /** 当前章脚注索引（派生自章正文，非第二份真值）。 */
    var index: FootnoteChapterIndex = FootnoteChapterIndex(emptyList(), emptyMap(), emptyList())
        private set

    /** 回跳目标；null = 无可回跳（上标与注文同页 / 已回跳 / 换章）。 */
    var backTarget: FootnoteBackTarget? = null
        private set

    /** 面板显隐直读控制器状态，本件不自存。 */
    val panelState: FootnoteState get() = port.panelState()

    /**
     * 章 / 页稳定后重建索引并回灌登记表。
     *
     * 换章时作废回跳目标（跨章回跳不在本批范围）；面板若开着且条目已不在本章 → 关面板。
     */
    fun onChapterSettled(chapterText: String) {
        val next = InkFootnoteJumpCore.index(chapterText)
        index = next
        port.registerFootnotes(next.entries)
        val opened = port.panelState() as? FootnoteState.Opened
        if (opened != null && next.entries.none { it.id == opened.entry.id }) {
            port.closeFootnote()
        }
        val back = backTarget
        if (back != null && back.chapterIndex != port.currentChapterIndex()) {
            backTarget = null
        }
    }

    /**
     * 正文点上标（`CharHit.offset` = 章字符流下标）。
     *
     * @return true = 已消费（开了脚注面板，调用侧不得再出气泡）；false = 不是上标，交回原链路。
     */
    fun onTapChar(offset: Int): Boolean {
        val span = InkFootnoteJumpCore.refAt(index, offset) ?: return false
        return openSpan(span.id)
    }

    /**
     * 按 id 直接开注释（`footnote:` / `note:` 链接的转交通道，见 [InkLinkOpenRoute]）。
     *
     * @return true = 已开（或已按跨页口径跳页后开）；false = 本章未登记该 id，不弹空面板。
     */
    fun openById(id: String): Boolean = openSpan(id)

    /**
     * 开某条注释：能跨页就跳注文页，能回跳就留目标；自证不过只开面板不跳页。
     */
    private fun openSpan(id: String): Boolean {
        val entry = InkFootnoteJumpCore.entryOf(index, id) ?: return false

        val bodyStart = index.bodyStartById[id]
        if (bodyStart == null) {
            // 有上标无注文位：只开面板（面板显示已登记原文），不跳页。
            port.openFootnote(id)
            return true
        }

        val currentChapter = port.currentChapterIndex()
        val currentPage = port.currentPageIndex()
        val targetPage = InkFootnoteJumpCore.pageIndexByOffset(port.pageCharSizes(), bodyStart)
        val head = InkFootnoteJumpCore.bodyHead(entry.text)
        val decision = InkFootnoteJumpCore.decide(
            footnoteId = id,
            bodyStart = bodyStart,
            currentPageIndex = currentPage,
            targetPageIndex = targetPage,
            targetAccepted = InkFootnoteJumpCore.pageAccepts(port.pageText(targetPage), head),
        )
        if (decision != null) {
            backTarget = FootnoteBackTarget(
                chapterIndex = currentChapter,
                chapterPos = port.pageChapterStart(currentPage),
            )
            port.openChapter(currentChapter, port.pageChapterStart(decision.targetPageIndex))
        }
        port.openFootnote(id)
        return true
    }

    /**
     * 回跳到跳走前位置。
     *
     * @return true = 已回跳（面板同时关闭）；false = 无可回跳目标，调用侧不得假装成功。
     */
    fun back(): Boolean {
        val target = backTarget ?: return false
        backTarget = null
        port.closeFootnote()
        port.openChapter(target.chapterIndex, target.chapterPos)
        return true
    }

    /**
     * 关面板（A8）：**关 = 收摊**，语义一次到位，不留残目标。
     *
     * - 曾跨页跳走（有回跳目标）→ 一并回正文原位，再关面板（否则读者会被丢在注文页）；
     * - 未跳页（同页 / 只开面板）→ 只关面板，不动页码。
     */
    fun close() {
        if (backTarget != null) {
            back()
            return
        }
        port.closeFootnote()
    }
}

/** 回跳目标：跳走前的章序号 + 该页章内起始字符位。 */
data class FootnoteBackTarget(
    val chapterIndex: Int,
    val chapterPos: Int,
)

/**
 * 脚注路由端口：章 / 页 / 面板 / 登记四类能力由装配层灌入。
 *
 * 约定：所有读方法必须回源唯一状态源（`ReadBook` / `InkReadController.footnoteState`），
 * 端口实现侧不缓存、不改写引擎口径。
 */
interface InkFootnotePort {

    /** 回灌本章脚注登记表（→ `InkReadController.registerFootnotes`）。 */
    fun registerFootnotes(entries: List<FootnoteEntry>)

    /** 开面板（→ `InkReadController.openFootnote`；id 不存在由状态机回落隐藏）。 */
    fun openFootnote(id: String)

    /** 关面板。 */
    fun closeFootnote()

    /** 面板当前状态（→ `InkReadController.footnoteState.state`）。 */
    fun panelState(): FootnoteState

    /** 当前章序号（→ `ReadBook.durChapterIndex`）。 */
    fun currentChapterIndex(): Int

    /** 当前页序号 0 基（→ `ReadBook.durPageIndex`）。 */
    fun currentPageIndex(): Int

    /** 当前章各页字数（→ `chapter.pages.map { it.charSize }`），供偏移反解页序。 */
    fun pageCharSizes(): List<Int>

    /** 指定页的章内起始位（→ `chapter.getPage(index).chapterPosition`），作跳页入参。 */
    fun pageChapterStart(index: Int): Int

    /** 指定页文本（→ `chapter.getPage(index).text`），供目标页自证。 */
    fun pageText(index: Int): String?

    /** 跳章 / 页（→ `InkReadController.openChapter(chapterIndex, durChapterPos)`）。 */
    fun openChapter(chapterIndex: Int, chapterPos: Int)
}
