package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens

/**
 * 通用文本输入弹窗（对应旧 `dialog_edit_text.xml`，被规则 / 配置 / 主题等十余处复用）。
 *
 * 旧链路口径：
 * - 单个 AutoCompleteTextView：初始文本 + 占位提示；可选既有值建议（自动补全下拉）；
 * - 确定回传当前文本；取消关闭。校验 / 落库归各宿主。
 *
 * 本组件只收纯展示状态与回调；建议列表为纯字符串，不接 SP / DAO / Context。
 */
data class EditTextState(
    val title: String,
    val hint: String,
    val initialText: String,
    val suggestions: List<String>,
    val singleLine: Boolean = true,
)

@Composable
fun EditTextDialog(
    state: EditTextState,
    onTextChange: (String) -> Unit,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    DialogPanel {
        if (state.title.isNotBlank()) {
            DialogHeader(title = state.title)
        }

        DialogTextField(
            hint = state.hint,
            value = state.initialText,
            onValueChange = onTextChange,
            singleLine = state.singleLine,
            modifier = Modifier.fillMaxWidth(),
        )

        if (state.suggestions.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                state.suggestions.take(6).forEach { suggestion ->
                    BasicText(
                        suggestion,
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 12.sp,
                            fontFamily = InkFonts.composeSansFamily,
                        ),
                    )
                }
            }
        }

        DialogFooter(
            primaryLabel = "OK",
            onPrimary = { onConfirm(state.initialText) },
            secondaryLabel = "Cancel",
            onSecondary = onDismiss,
        )
    }
}
