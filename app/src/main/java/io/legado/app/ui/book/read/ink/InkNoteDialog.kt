package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens

/**
 * 批注（笔记）编辑对话框（选中段链路配套面）。
 *
 * 行为口径对齐基线《取证.md》：
 *  - 摘录（`bookText`）只读展示，最多 [EXCERPT_MAX_LINES] 行高、可滚动；
 *  - 备注（`note`）上限取内核真值 [InkHighlightCore.MAX_NOTE_LENGTH]（1000），输入侧按
 *    UTF-16 code unit 截断，不自定数字；
 *  - 保存：回写备注后关闭；清空备注：以空串保存（**不是删除高亮**，记录保留）；取消：仅关闭、不落库；
 *  - 真删除走编辑菜单「删除」（`InkSelectionController.delete` → `ReadBook.removeHighlight`），文案别混。
 *  - 无编辑目标（`editingHighlight == null`）时不渲染任何内容。
 *
 * 颜色一律取 [InkTokens]，不硬编码色值；未使用实验性 API；空值断言、异常捕获与
 * 容错包裹三类写法均未使用。
 *
 * @param host 选区宿主（真值在 `ReadBook`，本件只读快照 + 转发命令）。
 * @param onDismiss 关闭回调；保存 / 删除 / 取消三条离开路径都经它收尾。
 */
@Composable
fun InkNoteDialog(
    host: InkSelectionHost,
    onDismiss: () -> Unit,
) {
    val h = host.editingHighlight
    if (h == null) return

    // 目标切换时重置草稿；初始值按内核上限收口（对齐旧 Dialog 进编辑器即截断口径）。
    // 键带 bookText：同毫秒落库的两条记录（批量导入 / 脚本写库）不会串备注（W16-B POISON-06）。
    var noteText by remember(h.time, h.bookText) {
        mutableStateOf(
            InkHighlightCore.clampNote(h.bookText, h.note).second,
        )
    }
    val noteAtLimit = noteText.length >= InkHighlightCore.MAX_NOTE_LENGTH

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(InkTokens.BG_SURFACE)
            // IME 弹出时整块上移：否则输入框与「保存」被键盘遮住（横屏 320dp 高时必被裁出屏外）。
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            // 横屏 / 大字号下总高可超屏，给纵向滚动兜底，保证操作行始终可达。
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 摘录：只读，最多 4 行高；超长在摘录容器内滚动。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = EXCERPT_MAX_HEIGHT)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SectionLabel("摘录")
            BasicText(
                text = h.bookText,
                style = TextStyle(
                    color = InkTokens.TEXT_SECONDARY,
                    fontSize = ComponentTokens.fontSize14,
                    fontFamily = InkFonts.composeFamily,
                ),
                maxLines = EXCERPT_MAX_LINES,
            )
        }

        // 备注：可编辑多行；计数常驻，达上限转强调色。
        SectionLabel("批注")
        BasicTextField(
            value = noteText,
            onValueChange = { raw ->
                noteText = if (raw.length > InkHighlightCore.MAX_NOTE_LENGTH) {
                    raw.substring(0, InkHighlightCore.MAX_NOTE_LENGTH)
                } else {
                    raw
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            textStyle = TextStyle(
                color = InkTokens.TEXT_PRIMARY,
                fontSize = ComponentTokens.fontSize15,
                fontFamily = InkFonts.composeFamily,
            ),
            maxLines = NOTE_MAX_LINES,
            singleLine = false,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            BasicText(
                text = "${noteText.length}/${InkHighlightCore.MAX_NOTE_LENGTH}",
                style = TextStyle(
                    color = if (noteAtLimit) InkTokens.TEXT_ACCENT else InkTokens.TEXT_TERTIARY,
                    fontSize = ComponentTokens.fontSize12,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }

        // 操作行：取消 / 清空备注 / 保存。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DialogAction("取消", onClick = onDismiss)
            Spacer(Modifier.width(8.dp))
            DialogAction(
                label = "清空备注",
                danger = true,
                onClick = {
                    host.saveNote("")
                    onDismiss()
                },
            )
            Spacer(Modifier.width(8.dp))
            DialogAction(
                label = "保存",
                primary = true,
                onClick = {
                    host.saveNote(noteText)
                    onDismiss()
                },
            )
        }
    }
}

/** 区块小标题（摘录 / 批注），三级墨色。 */
@Composable
private fun SectionLabel(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            color = InkTokens.TEXT_TERTIARY,
            fontSize = ComponentTokens.fontSize13,
            fontFamily = InkFonts.composeFamily,
        ),
    )
}

/**
 * 对话框操作按钮：本件不引 material 主题，沿用选区层的自绘触底文案口径。
 *
 * @param primary 主按钮（保存），主墨色。
 * @param danger 危险操作（清空备注），强调红墨色。
 */
@Composable
private fun DialogAction(
    label: String,
    primary: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val contentColor = when {
        danger -> InkTokens.TEXT_ACCENT
        primary -> InkTokens.TEXT_PRIMARY
        else -> InkTokens.TEXT_SECONDARY
    }
    // 改前：按钮命中区即文案内边距（14dp 横 / 9dp 纵），视觉高约 34.8dp；
    // 改后：外层命中区最小 48dp × 48dp（Material 无障碍最小触控目标），内层文案保留原内边距。
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            style = TextStyle(
                color = contentColor,
                fontSize = ComponentTokens.fontSize14,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

/** 摘录展示最大行数（只读，超出在摘录容器内滚动）。 */
private const val EXCERPT_MAX_LINES = 4

/** 摘录容器高度上限：4 行 × 约 21sp 行高，留行距余量。 */
private val EXCERPT_MAX_HEIGHT = 84.dp

/** 备注编辑框最大行数（多行短评，不承载长文写作）。 */
private const val NOTE_MAX_LINES = 6
