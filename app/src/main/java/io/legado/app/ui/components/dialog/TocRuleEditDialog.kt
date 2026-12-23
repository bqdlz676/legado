package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 目录规则编辑弹窗（旧 `dialog_toc_regex_edit` / `TxtTocRuleEditDialog` 重写，目录规则族）。
 *
 * 旧宿主行为对照：
 * - 四个字段：规则名、正则表达式、替换 / JS 串、示例；
 * - 菜单：保存、复制规则（JSON 进剪贴板）、粘贴规则（剪贴板解析回填）；
 * - 名称非空 + 正则可编译校验由宿主规则层负责，本组件只回传字段快照。
 *
 * 形参纪律：只收表单快照与回调；不接剪贴板 / DAO / Context。
 */

/** 目录规则编辑状态快照。 */
data class TocRuleEditState(
    val name: String,
    val regex: String,
    val replacement: String,
    val example: String,
)

/**
 * @param onNameChange 规则名变更
 * @param onRegexChange 正则变更
 * @param onReplacementChange 替换 / JS 串变更
 * @param onExampleChange 示例变更
 * @param onSave 保存规则
 * @param onCopy 复制规则到剪贴板
 * @param onPaste 从剪贴板粘贴回填
 * @param onDismiss 关闭弹窗
 */
@Composable
fun TocRuleEditDialog(
    state: TocRuleEditState,
    onNameChange: (String) -> Unit,
    onRegexChange: (String) -> Unit,
    onReplacementChange: (String) -> Unit,
    onExampleChange: (String) -> Unit,
    onSave: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onDismiss: () -> Unit,
) {
    // 规则表单自带纵向滚动：关闭面板外壳滚动，避免同轴嵌套滚动在测量期抛无限高约束异常。
    DialogPanel(scrollable = false) {
        DialogHeader(title = "编辑目录规则", onClose = onDismiss)

        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DialogTextField(
                hint = "名称",
                value = state.name,
                onValueChange = onNameChange,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            DialogTextField(
                hint = "正则",
                value = state.regex,
                onValueChange = onRegexChange,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            DialogTextField(
                hint = "替换 / JS",
                value = state.replacement,
                onValueChange = onReplacementChange,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            DialogTextField(
                hint = "示例",
                value = state.example,
                onValueChange = onExampleChange,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            DialogGhostButton("粘贴", onClick = onPaste)
            DialogGhostButton("复制", onClick = onCopy)
            DialogPrimaryButton("保存", onClick = onSave)
        }
    }
}
