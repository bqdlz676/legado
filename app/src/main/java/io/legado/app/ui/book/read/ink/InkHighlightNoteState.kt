package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 高亮 / 笔记壳层状态。
 *
 * 列表真值来自 `ReadBook.highlights` 回灌（实体快照 [HighlightNoteEntry]），壳内不做
 * 第二份持久化；批注草稿与「正在编辑哪一条」为本件持有，落库交控制器回写
 * `ReadBook.updateHighlight`。选区草稿通道待 N05 选择接入（见阻塞清单2）。
 */
class InkHighlightNoteState(initial: List<HighlightNoteEntry> = emptyList()) {

    /** 本书高亮笔记列表；排序由宿主按章序 + 章内位置保证。 */
    var entries by mutableStateOf(initial)
        private set

    /** 正在编辑批注的条目主键（时间戳）；null = 未进入批注编辑。 */
    var editingTime by mutableStateOf<Long?>(null)
        private set

    /** 批注编辑草稿；进入编辑时回填原批注，保存时归一后回写。 */
    var draftNote by mutableStateOf("")
        private set

    /** 全量回灌列表；保留当前编辑位（条目仍在时）。 */
    fun replace(rows: List<HighlightNoteEntry>) {
        entries = rows
        if (editingTime != null && rows.none { it.time == editingTime }) {
            editingTime = null
            draftNote = ""
        }
    }

    /** 单条删除后从列表剔除；编辑位随之复位。 */
    fun delete(time: Long) {
        entries = entries.filterNot { it.time == time }
        if (editingTime == time) {
            editingTime = null
            draftNote = ""
        }
    }

    /** 进入某条批注编辑：回填原批注到草稿。 */
    fun startEdit(entry: HighlightNoteEntry) {
        editingTime = entry.time
        draftNote = entry.note
    }

    /** 批注草稿更新（输入过程态，未落库）。 */
    fun updateDraftNote(note: String) {
        draftNote = note
    }

    /** 批注回写完成：更新列表快照并退出编辑。 */
    fun applyNote(time: Long, note: String) {
        val normalized = InkHighlightNoteCore.normalizeNote(note)
        entries = entries.map {
            if (it.time == time) InkHighlightNoteCore.withNote(it, normalized) else it
        }
        editingTime = null
        draftNote = ""
    }

    /** 退出批注编辑，草稿清零。 */
    fun endEdit() {
        editingTime = null
        draftNote = ""
    }
}
