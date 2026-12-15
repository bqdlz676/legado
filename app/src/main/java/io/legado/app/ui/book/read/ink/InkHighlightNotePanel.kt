package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.typo.typeface.TypographyTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState

/**
 * 高亮 / 笔记列表面板（对账 N01 列表、N03 批注编辑、N04 删除）。
 *
 * 条目列表来自 [state]（真值在 ReadBook / DAO）；新建入口 [onNew] 依赖选区通道 N05，
 * 当前由当前页快照 provisional 装填；批注编辑行内输入，保存交 [onSaveNote] 回写实体；
 * 删除交 [onDelete]。正文底色 span 挂载依赖引擎排版层，见阻塞清单2。
 */
@Composable
fun InkHighlightNotePanel(
    state: InkHighlightNoteState,
    onNew: () -> Unit,
    onSaveNote: (time: Long, note: String) -> Unit,
    onDelete: (HighlightNoteEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        InkButton(
            text = "新建高亮",
            onClick = onNew,
            modifier = Modifier.fillMaxWidth(),
            variant = InkButtonVariant.SECONDARY,
        )

        if (state.entries.isEmpty()) {
            InkEmptyState(
                message = "本书暂无高亮笔记",
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            state.entries.forEach { entry ->
                HighlightRow(
                    entry = entry,
                    editing = state.editingTime == entry.time,
                    draftNote = state.draftNote,
                    onStartEdit = { state.startEdit(entry) },
                    onDraftChange = { state.updateDraftNote(it) },
                    onSave = { onSaveNote(entry.time, state.draftNote) },
                    onEndEdit = { state.endEdit() },
                    onDelete = { onDelete(entry) },
                )
            }
        }
    }
}

@Composable
private fun HighlightRow(
    entry: HighlightNoteEntry,
    editing: Boolean,
    draftNote: String,
    onStartEdit: () -> Unit,
    onDraftChange: (String) -> Unit,
    onSave: () -> Unit,
    onEndEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            text = entry.bookText,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 13.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            ),
        )
        BasicText(
            text = entry.chapterName.ifBlank { "第 ${entry.chapterIndex + 1} 章" },
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = 12.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            ),
        )

        if (editing) {
            BasicTextField(
                value = draftNote,
                onValueChange = onDraftChange,
                singleLine = false,
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 13.sp,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(
                    text = "保存批注",
                    onClick = onSave,
                    variant = InkButtonVariant.PRIMARY,
                )
                InkButton(
                    text = "取消",
                    onClick = onEndEdit,
                    variant = InkButtonVariant.GHOST,
                )
            }
        } else {
            if (entry.hasNote) {
                BasicText(
                    text = "批注：${entry.note}",
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 13.sp,
                        fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                    ),
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InkButton(
                    text = if (entry.hasNote) "编辑批注" else "添加批注",
                    onClick = onStartEdit,
                    variant = InkButtonVariant.GHOST,
                )
                InkButton(
                    text = "删除",
                    onClick = onDelete,
                    variant = InkButtonVariant.GHOST,
                )
            }
        }
    }
}
