package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
 * 变量设置弹窗（旧 `dialog_variable` / `VariableDialog` 重写）。
 *
 * 旧宿主行为对照：
 * - 标题来自入参；变量名（只读键 `key`）+ 变量值可编辑；注释文案可长按选择；
 * - 保存菜单回传 `key` + 变量值；空值兜底由宿主规则层负责。
 *
 * 形参纪律：只收状态快照与回调；不接 ViewModel / SP / Context。
 */

/** 变量设置状态快照。 */
data class VariableState(
    val title: String,
    val key: String,
    val variable: String,
    val comment: String,
)

/**
 * @param onVariableChange 变量值变更
 * @param onSave 保存变量
 * @param onDismiss 关闭弹窗
 */
@Composable
fun VariableDialog(
    state: VariableState,
    onVariableChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = state.title, onClose = onDismiss)

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DialogTextField(
                hint = "variable",
                value = state.variable,
                onValueChange = onVariableChange,
                label = "变量（键：${state.key}）",
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.comment.isNotBlank()) {
                BasicText(
                    state.comment,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 13.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            DialogGhostButton("关闭", onClick = onDismiss)
            DialogPrimaryButton("保存", onClick = onSave)
        }
    }
}
