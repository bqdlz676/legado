package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.data.entities.BookHighlight

/**
 * 选区 / 高亮壳层可观察状态（Compose 桥接件）。
 *
 * 真值来源仍是 `ReadBook`（R5）：本件只持有当前选区草稿、正在编辑的高亮引用与
 * 菜单可见性；不复制章文本 / 标题 / 进度镜像。状态变更由 [InkSelectionController]
 * 收口，手势层与绘制层只读本状态。
 *
 * 对照旧面状态：`isTextSelected` / `selectedOnDown` / `editingHighlight`
 * （旧 `ReadView.kt:198,202`；`ReadBookActivity.kt:1530-1544`）。
 */
class InkSelectionState {

    /** 当前选区草稿；null = 未选中。 */
    var draft by mutableStateOf<InkSelectionDraft?>(null)
        private set

    /** 正在编辑的高亮（动作菜单 / 批注弹窗目标）；null = 无编辑目标。 */
    var editingHighlight by mutableStateOf<BookHighlight?>(null)
        private set

    /** 选区动作菜单是否可见。 */
    var menuVisible by mutableStateOf(false)
        private set

    /** 写入选区草稿；null 表示清空选区。 */
    fun openDraft(draft: InkSelectionDraft?) {
        this.draft = draft
        menuVisible = draft != null
    }

    /** 绑定正在编辑的高亮引用。 */
    fun setEditing(highlight: BookHighlight?) {
        editingHighlight = highlight
    }

    /** 清空编辑目标（删除高亮后调用）。 */
    fun clearEditing() {
        editingHighlight = null
    }

    /** 取消选区：清草稿 / 编辑目标 / 菜单（旧 `cancelSelect`，`ReadView.kt:652-658`）。 */
    fun clear() {
        draft = null
        editingHighlight = null
        menuVisible = false
    }
}
