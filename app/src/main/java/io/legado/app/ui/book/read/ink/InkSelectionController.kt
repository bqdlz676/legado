package io.legado.app.ui.book.read.ink

import io.legado.app.data.entities.BookHighlight
import io.legado.app.help.HighlightStyle
import io.legado.app.model.ReadBook
import io.legado.app.audio.SfxAssetKeys
import io.legado.app.audio.sfx.SfxPlaybackEntry

/**
 * 选区 / 高亮 / 笔记控制器（ink 面接线宿主）。
 *
 * 职责：把 View 层灌入的字位表 / 正文 / 标题长度交给纯 JVM 核心件裁决，落库与
 * 回写一律走 `ReadBook` 既有方法（`addHighlight / updateHighlightStyle /
 * updateHighlight / removeHighlight / saveLastHighlightStyle`），不新建表、不
 * 另造持久化通道。
 *
 * 状态源（R5）：书 / 章 / 页 / 高亮真值唯一在 `ReadBook`；本控制器只持有壳层
 * 选区草稿与编辑目标引用（[InkSelectionState]），不复制章文本 / 标题 / 进度镜像。
 *
 * 对照旧面接线：
 *  - 长按选词：`ReadBookActivity.onCenterLongPress` 旧空实现 → 本件 `onLongPress`；
 *  - 手柄拖动：旧 `selectStartMoveAtRaw / selectEndMoveAtRaw`（`ReadBookActivity.kt:1447-1467`）；
 *  - 新建高亮：旧 `menu_highlight` 分支（`ReadBookActivity.kt:1748-1766`）；
 *  - 样式回写：旧 `onHighlightStyleChanged`（`ReadBookActivity.kt:1692-1697`）；
 *  - 批注回写：旧 `HighlightNoteDialog` 确认分支（`HighlightNoteDialog.kt:175-179`）；
 *  - 删除：旧 `ACTION_HIGHLIGHT_DELETE`（`ReadBookActivity.kt:1577-1580`）。
 *
 * @param glyphs 本章可视字位表提供者（View 层从引擎页字位表转换）。
 * @param bodyText 章正文提供者（不含标题）。
 * @param titleLength 当前排版标题长度提供者；未知返回 -1。
 */
class InkSelectionController(
    private val glyphs: () -> List<InkGlyphSlot>,
    private val bodyText: () -> String,
    private val titleLength: () -> Int,
    /**
     * 本章高亮提供者（N05 接线追加）：由宿主按 `chapterUrl` 过滤后灌入，避免别章摘录
     * 在同文异章上被 `HighlightAnchor.reanchor` 误锚。缺省回落全书 `ReadBook.highlights`，
     * 保持既有调用面不变。
     */
    private val chapterHighlights: () -> List<BookHighlight> = { ReadBook.highlights },
) {

    /** 壳层可观察状态。 */
    val state = InkSelectionState()

    /**
     * 长按落点进入选词。
     *
     * @param hitOffset 落点章正文偏移。
     * @param selectParagraph 偏好：长按是否整段选择（旧 `AppConfig.longPressSelectParagraph`）。
     */
    fun onLongPress(hitOffset: Int, selectParagraph: Boolean) {
        val draft = InkSelectionCore.snap(
            glyphs = glyphs(),
            bodyText = bodyText(),
            hitOffset = hitOffset,
            level = InkSelectionLevel.WORD,
            selectParagraph = selectParagraph,
        ) ?: return
        state.openDraft(draft)
    }

    /** 拖起点手柄到新偏移；落空保持原选区。 */
    fun onDragStart(newOffset: Int) {
        val current = state.draft ?: return
        val next = InkSelectionCore.dragStart(glyphs(), bodyText(), current, newOffset) ?: return
        state.openDraft(next)
    }

    /** 拖终点手柄到新偏移；落空保持原选区。 */
    fun onDragEnd(newOffset: Int) {
        val current = state.draft ?: return
        val next = InkSelectionCore.dragEnd(glyphs(), bodyText(), current, newOffset) ?: return
        state.openDraft(next)
    }

    /** 取消选区（点空白 / 菜单命令完成 / 返回键）。 */
    fun cancel() {
        state.clear()
    }

    /** 本章已解析锚点高亮（命中测试 / 渲染带共用）；取宿主过滤后的本章清单。 */
    private fun hits(): List<InkHighlightCore.InkHighlightHit> =
        InkHighlightCore.anchorHighlights(chapterHighlights(), bodyText(), titleLength())

    /** 点按命中已有高亮；未命中返回 null（旧 `highlightAt`，`ContentTextView.kt:1763-1782`）。 */
    fun hitHighlight(offset: Int): BookHighlight? = InkHighlightCore.hitAt(hits(), offset)

    /**
     * 把当前选区落成高亮。
     *
     * 拒绝口径（旧 `createHighlight`）：跨章选区、标题行选区、空 / 纯空白选区
     * 均返回 null；同锚点既有高亮复用不重复插入。
     *
     * @param style 本次套用样式（缺省样式由宿主按上次样式偏好灌入）。
     * @return 落库高亮；拒绝时 null。
     */
    fun confirmHighlight(style: HighlightStyle): BookHighlight? {
        val draft = state.draft ?: return null
        if (!InkSelectionCore.canCreateHighlight(draft)) return null
        if (rejectsTitleLine(draft)) return null
        val book = ReadBook.book ?: return null
        val chapter = ReadBook.curTextChapter ?: return null
        val highlight = InkHighlightCore.buildDraftHighlight(
            bookUrl = book.bookUrl,
            bookName = book.name,
            bookAuthor = book.author,
            chapterUrl = chapter.chapter.url,
            chapterIndex = chapter.chapter.index,
            chapterName = chapter.title,
            draft = draft,
            titleLength = titleLength(),
            style = style,
            existing = hits(),
        ) ?: return null
        ReadBook.addHighlight(highlight)
        state.setEditing(highlight)
        return highlight
    }

    /** 样式编辑回写：套用到高亮并保存为上次样式（旧 `ReadBookActivity.kt:1692-1697`）。 */
    fun applyStyle(highlight: BookHighlight, style: HighlightStyle) {
        ReadBook.updateHighlightStyle(highlight, style)
        ReadBook.saveLastHighlightStyle(style)
    }

    /**
     * 批注回写：摘录 / 备注按上限截断后更新高亮（旧 `HighlightNoteDialog.kt:175-179`）。
     */
    fun saveNote(highlight: BookHighlight, bookText: String, note: String) {
        // 只裁备注、不回写摘录（W11-B P1-2）：摘录被截到 5000 而 chapterPos/chapterPosEnd 不收缩，
        // 会让回锚等式 `end - start == bookText.length` 脱钩，章文本一变就留下错位高亮。
        // 摘录在**新建**时就已按同一上限裁过（`InkHighlightCore.buildDraftHighlight`），这里重裁没有收益。
        highlight.note = InkHighlightCore.clampNote(bookText, note).second
        ReadBook.updateHighlight(highlight)
    }

    /** 删除高亮；删后清宿主编辑态（旧 `ReadBookActivity.kt:1577-1580`）。 */
    fun delete(highlight: BookHighlight) {
        ReadBook.removeHighlight(highlight)
        SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_DELETE)
        if (state.editingHighlight?.time == highlight.time) state.clearEditing()
    }

    /**
     * 渲染本章某页高亮带（重叠 / 同几何已合并）。
     *
     * @param pageStart 页首字正文偏移（含）。
     * @param pageEnd 页尾字正文偏移（不含）。
     */
    fun renderBands(pageStart: Int, pageEnd: Int): List<InkHighlightRenderCore.InkRenderBand> =
        InkHighlightRenderCore.mergeRuns(
            InkHighlightRenderCore.bandsForPage(hits(), pageStart, pageEnd),
        )

    /** 本章高亮快照（列表面板 / 汇总入口用；只读回源本章清单，不另存镜像）。 */
    fun highlightsSnapshot(): List<BookHighlight> = chapterHighlights()

    private fun rejectsTitleLine(draft: InkSelectionDraft): Boolean {
        val slots = glyphs()
        val startSlot = slots.firstOrNull { it.offset == draft.start.offset }
        val endSlot = slots.lastOrNull { it.offset == draft.end.offset }
        return startSlot?.isTitle == true || endSlot?.isTitle == true
    }
}
