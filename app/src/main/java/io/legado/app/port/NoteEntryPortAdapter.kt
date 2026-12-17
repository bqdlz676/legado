package io.legado.app.port

import io.legado.app.core.port.NoteEditorState
import io.legado.app.core.port.NoteEntryPort
import io.legado.app.core.port.SelectionRange

/**
 * [NoteEntryPort] 的 app 侧桥接实现：把端口选区判定接到既有批注弹窗入口。
 *
 * 〔既有实现命中行·查重留痕〕
 * - `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:1593`
 *   `private fun openHighlightNoteDialog(highlight: BookHighlight)`；
 *   `:1598` `showDialogFragment(HighlightNoteDialog(highlight))`；
 *   `:329` `private val noteEntryGate = NoteDialogExitGate()`；
 * - `app/src/main/java/io/legado/app/ui/book/read/HighlightNoteDialog.kt:81`
 *   `override fun onCreateView(...)`；`:217` `private fun dismissOnce(...)`；
 * - `app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt:147`
 *   `fun openHighlightNoteDialog(highlight: BookHighlight)`；`:152`
 *   `showDialogFragment(HighlightNoteDialog(highlight))`。
 *
 * 〔接线口径〕本 Adapter 只做选区 ↔ 弹窗入口的状态映射；不在本件内 show / dismiss Fragment。
 * 绑定点（把禁用 / 提示喂给既有入口）留待调用方改造单按 R3 处理；本件不改既有调用行。
 *
 * 〔未命中显式失败〕跨页选区拆分在既有件无独立选中模型：ReadBookActivity.kt:1646-1647
 * 注释留痕「选中段集合在遗留横排通道无独立选中模型」；端口拆段结果暂无接线槽，
 * 跨页段集透出留 TODO(R3)；不在 Adapter 内自造选区持久化。
 */
class NoteEntryPortAdapter(
    private val onOpen: (SelectionRange) -> NoteEditorState,
) : NoteEntryPort {

    override fun open(range: SelectionRange): NoteEditorState {
        // 回调只转交判定；弹窗开合裁决在上游 Host，Adapter 不拉起 Fragment。
        return onOpen(range)
    }

    /** 映射到入口禁用闸：禁用 = 状态 disabled 为 true；提示文案不并入禁用闸。 */
    fun mappedDisabled(state: NoteEditorState): Boolean = state.disabled

    /** 提示文案透出；`null` = 无提示，对应既有件未暴露的跨页提示槽（TODO 接线）。 */
    fun noticeOf(state: NoteEditorState): String? = state.notice
}
