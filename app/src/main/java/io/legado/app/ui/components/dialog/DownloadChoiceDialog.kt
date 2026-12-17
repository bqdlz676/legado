package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens

/**
 * 离线缓存章节区间弹窗（对应旧 `dialog_download_choice.xml`）。
 *
 * 旧链路口径（BaseReadBookActivity / AudioPlayActivity / ChangeChapterSourceDialog 三处复用）：
 * - 行内“章节”标签 + 起始章序号输入框（数字，上限 5 位）+ “至” + 结束章序号输入框；
 * - 确定按起止章发起缓存；取消关闭。空值回落规则归宿主。
 *
 * 本组件只收纯展示状态与回调；章节范围解析 / 缓存任务归宿主，组件不碰 DAO / SP。
 */
data class DownloadChoiceState(
    val startText: String,
    val endText: String,
    val chapterLabel: String = "Chapter",
    val startLabel: String = "Start",
    val endLabel: String = "End",
    val toLabel: String = "To",
)

@Composable
fun DownloadChoiceDialog(
    state: DownloadChoiceState,
    onStartChange: (String) -> Unit,
    onEndChange: (String) -> Unit,
    onConfirm: (start: String, end: String) -> Unit,
    onCancel: () -> Unit,
) {
    DialogPanel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(
                state.chapterLabel,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            DialogTextField(
                hint = state.startLabel,
                value = state.startText,
                onValueChange = onStartChange,
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            BasicText(
                state.toLabel,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            DialogTextField(
                hint = state.endLabel,
                value = state.endText,
                onValueChange = onEndChange,
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }

        DialogFooter(
            primaryLabel = "OK",
            onPrimary = { onConfirm(state.startText, state.endText) },
            secondaryLabel = "Cancel",
            onSecondary = onCancel,
        )
    }
}
