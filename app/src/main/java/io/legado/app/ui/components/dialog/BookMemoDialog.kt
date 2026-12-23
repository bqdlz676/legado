package io.legado.app.ui.components.dialog

import io.legado.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens

/**
 * 书籍备忘录弹窗（对应旧 `dialog_book_memo.xml`）。
 *
 * 旧链路口径（BookMemoDialog.kt）：
 * - 标题“备忘录”；更新时间行（无备忘时隐藏）；
 * - 阅读态：Markdown 正文滚动展示，空文案走空态兜底；
 * - 编辑态：多行编辑器；草稿随输入回传；
 * - 左下按钮：编辑态取消编辑 / 阅读态清空备忘（二次确认归宿主）；
 * - 右下按钮：编辑态保存 / 阅读态进入编辑；保存与落库归宿主。
 *
 * 本组件只收纯展示状态与回调；Markdown 渲染 / DAO 读写不进组件。
 */
data class BookMemoState(
    val title: String,
    val updatedLabel: String,
    val content: String,
    val draft: String,
    val editing: Boolean,
    val loaded: Boolean,
    val saving: Boolean,
    val hasContent: Boolean,
    val emptyMessage: String = "",
)

@Composable
fun BookMemoDialog(
    state: BookMemoState,
    onClose: () -> Unit,
    onEdit: () -> Unit,
    onSave: (String) -> Unit,
    onCancelEdit: () -> Unit,
    onClear: () -> Unit,
    onDraftChange: (String) -> Unit,
) {
    val emptyText = state.emptyMessage.ifBlank { stringResource(R.string.book_memo_empty) }
    // 备忘正文自带纵向滚动：关闭面板外壳滚动，避免同轴嵌套滚动在测量期抛无限高约束异常。
    DialogPanel(scrollable = false) {
        DialogHeader(title = state.title, onClose = onClose)

        if (state.updatedLabel.isNotBlank()) {
            BasicText(
                state.updatedLabel,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
        }

        if (state.editing) {
            DialogTextField(
                hint = stringResource(R.string.book_memo_hint),
                value = state.draft,
                onValueChange = onDraftChange,
                singleLine = false,
                enabled = !state.saving,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp),
            )
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                BasicText(
                    if (state.hasContent) state.content else emptyText,
                    style = TextStyle(
                        color = if (state.hasContent) ComponentTokens.textPrimary else ComponentTokens.textTertiary,
                        fontSize = 16.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }

        DialogFooter(
            primaryLabel = if (state.editing) stringResource(R.string.book_memo_save) else stringResource(R.string.edit),
            onPrimary = { if (state.editing) onSave(state.draft) else onEdit() },
            secondaryLabel = if (state.editing) stringResource(R.string.cancel) else stringResource(R.string.clear),
            onSecondary = { if (state.editing) onCancelEdit() else onClear() },
            enabled = state.loaded && !state.saving,
        )
    }
}
