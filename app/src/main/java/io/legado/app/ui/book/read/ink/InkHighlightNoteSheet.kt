package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.data.entities.BookHighlight

/**
 * 批注（摘录 + 备注）编辑半屏。
 *
 * 对照旧 `HighlightNoteDialog`（旧 `HighlightNoteDialog.kt:81-187`）：
 *  - 章节名只读；摘录 / 备注两段可编辑；
 *  - 摘录上限 [InkHighlightCore.MAX_BOOK_TEXT_LENGTH]、备注上限
 *    [InkHighlightCore.MAX_NOTE_LENGTH]，进编辑器即截断；
 *  - 确定 → 截断后回写；删除 → 删高亮；取消 / 下滑 / 遮罩 → 仅关闭不写库。
 *
 * 本组件只编辑本地草稿状态，回写由控制器 `saveNote / delete` 收口，菜单层不落库。
 */
@Composable
fun InkHighlightNoteSheet(
    target: BookHighlight?,
    onConfirm: (bookText: String, note: String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (target == null) return
    var bookText by remember {
        mutableStateOf(
            InkHighlightCore.clampLength(target.bookText, InkHighlightCore.MAX_BOOK_TEXT_LENGTH),
        )
    }
    var note by remember {
        mutableStateOf(
            InkHighlightCore.clampLength(target.note, InkHighlightCore.MAX_NOTE_LENGTH),
        )
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
    ) {
        if (target.chapterName.isNotBlank()) {
            androidx.compose.ui.text.BasicText(
                text = target.chapterName,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        BasicTextField(
            value = bookText,
            onValueChange = { raw ->
                bookText = InkHighlightCore.clampLength(raw, InkHighlightCore.MAX_BOOK_TEXT_LENGTH)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            maxLines = 4,
        )
        BasicTextField(
            value = note,
            onValueChange = { raw ->
                note = InkHighlightCore.clampLength(raw, InkHighlightCore.MAX_NOTE_LENGTH)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            maxLines = 4,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
        ) {
            Spacer(Modifier.weight(1f))
            SheetActionButton("删除", onClick = onDelete)
            Spacer(Modifier.width(8.dp))
            SheetActionButton("取消", onClick = onDismiss)
            Spacer(Modifier.width(8.dp))
            SheetActionButton("确定") { onConfirm(bookText, note) }
        }
    }
}

/** 半屏动作按钮：壳层统一按钮样式由 InkButton 通道承担，此处只留可点击条目位。 */
@Composable
internal fun SheetActionButton(
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .clickable(onClick = onClick),
    ) {
        androidx.compose.ui.text.BasicText(label)
    }
}
