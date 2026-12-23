package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * patch210 本批三簇面板汇总挂载件：全书搜索 / 高亮笔记 / 脚注。
 *
 * 挂载口径：三簇面板由本件汇总装配，待新基线阅读菜单面板结构落地后挂入既有半屏槽
 * （旧 D20 选项面板壳未随 `307c66e5de` 带入）；本件只做控制器状态与面板的接线装配，
 * 不自存第二份真值。面板本体见：
 *  - [InkBookSearchPanel]（S02）
 *  - [InkHighlightNotePanel]（N01 / N03 / N04）
 *  - [InkFootnotePanel]（D03b）
 *
 * 选区通道 N05、引擎 span 挂载、锚点 / 链接抽取等阻塞项见 `阻塞清单2.md`。
 */
@Composable
fun InkReaderBatchPanels(
    controller: InkReadController,
    modifier: Modifier = Modifier,
) {
    InkBookSearchPanel(
        state = controller.bookSearchState,
        onLaunch = { query -> controller.requestBookSearch(query) },
        onJump = { hit -> controller.jumpToHit(hit) },
        modifier = modifier,
    )

    InkHighlightNotePanel(
        state = controller.highlightNoteState,
        onNew = {
            controller.createHighlightDraftFromPage(note = "")?.let { draft ->
                controller.commitHighlightDraft(draft)
            }
        },
        onSaveNote = { time, note -> controller.saveHighlightNote(time, note) },
        onDelete = { entry -> controller.deleteHighlightNote(entry) },
        modifier = modifier,
        // 方向真值随 modeState 预设；书摘空态口径随之在横排契约 / 竖排旧口径间切换。
        horizontal = controller.modeState.isHorizontal,
    )

    InkFootnotePanel(
        state = controller.footnoteState.state,
        onClose = { controller.closeFootnote() },
        modifier = modifier,
    )
}
