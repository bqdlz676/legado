package io.legado.app.ui.components.dialog

import io.legado.app.R

import androidx.compose.ui.res.stringResource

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
    val chapterLabel: String = "",
    val startLabel: String = "",
    val endLabel: String = "",
    val toLabel: String = "",
)

@Composable
fun DownloadChoiceDialog(
    state: DownloadChoiceState,
    onStartChange: (String) -> Unit,
    onEndChange: (String) -> Unit,
    onConfirm: (start: String, end: String) -> Unit,
    onCancel: () -> Unit,
) {
    val chapterText = state.chapterLabel.ifBlank { stringResource(R.string.download_choice_chapter) }
    val startHint = state.startLabel.ifBlank { stringResource(R.string.download_choice_start) }
    val endHint = state.endLabel.ifBlank { stringResource(R.string.download_choice_end) }
    val toText = state.toLabel.ifBlank { stringResource(R.string.download_choice_to) }
    DialogPanel {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(
                chapterText,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            DialogTextField(
                hint = startHint,
                value = state.startText,
                onValueChange = onStartChange,
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            BasicText(
                toText,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            DialogTextField(
                hint = endHint,
                value = state.endText,
                onValueChange = onEndChange,
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }

        DialogFooter(
            primaryLabel = stringResource(R.string.ok),
            onPrimary = { onConfirm(state.startText, state.endText) },
            secondaryLabel = stringResource(R.string.cancel),
            onSecondary = onCancel,
        )
    }
}
