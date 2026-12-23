package io.legado.app.ui.components.dialog

import io.legado.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens

/**
 * 书签编辑弹窗（对应旧 `dialog_bookmark.xml`）。
 *
 * 旧链路口径（BookmarkDialog.kt）：
 * - 顶栏标题“书签”；章节名展示行；
 * - 正文摘录输入框（hint：Content）；备注输入框（hint：Remarks section）；
 * - 删除入口仅在编辑既有书签（editPos ≥ 0）时可见；取消关闭；确定回写摘录与备注并落库。
 *
 * 本组件只收纯展示状态与回调；书签实体与 DAO 落库归宿主。
 */
data class BookmarkState(
    val chapterName: String,
    val bookText: String,
    val noteContent: String,
    val isEditing: Boolean,
)

@Composable
fun BookmarkDialog(
    state: BookmarkState,
    onBookTextChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = stringResource(R.string.bookmark))

        if (state.chapterName.isNotBlank()) {
            BasicText(
                state.chapterName,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DialogTextField(
                hint = stringResource(R.string.content),
                value = state.bookText,
                onValueChange = onBookTextChange,
                singleLine = false,
            )
            DialogTextField(
                hint = stringResource(R.string.highlight_note),
                value = state.noteContent,
                onValueChange = onContentChange,
                singleLine = false,
            )
        }

        DialogFooter(
            primaryLabel = stringResource(R.string.ok),
            onPrimary = onSave,
            secondaryLabel = stringResource(R.string.cancel),
            onSecondary = onCancel,
            dangerLabel = if (state.isEditing) stringResource(R.string.delete) else null,
            onDanger = if (state.isEditing) onDelete else null,
        )
    }
}
