package io.legado.app.ui.components.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens

/**
 * 规则订阅编辑弹窗（旧 `dialog_rule_sub_edit` / `RuleSubActivity` 内 Alert 表单重写，书源规则族）。
 *
 * 旧宿主行为对照：
 * - 类型下拉：BookSource / RssSource / ReplaceRule（旧 `@array/rule_type`）；
 * - 名称、Url 两个文本字段；
 * - 自动更新勾选；勾选后静默更新勾选与更新间隔（小时）才可用；未勾时间隔置 0；
 * - 确认时回传整表，Url 为空 / 重复校验由宿主规则层负责。
 *
 * 形参纪律：只收表单快照与回调；不读 SP / DAO / Context。
 */

/** 规则订阅编辑状态快照。 */
data class RuleSubEditState(
    val typeIndex: Int,
    val typeOptions: List<String>,
    val name: String,
    val url: String,
    val autoUpdate: Boolean,
    val silentUpdate: Boolean,
    val updateInterval: String,
)

/**
 * @param onTypeChange 类型档位变更
 * @param onNameChange 名称变更
 * @param onUrlChange Url 变更
 * @param onAutoUpdateChange 自动更新勾选变更
 * @param onSilentUpdateChange 静默更新勾选变更
 * @param onIntervalChange 更新间隔变更
 * @param onSave 确认保存
 * @param onDismiss 关闭弹窗
 */
@Composable
fun RuleSubEditDialog(
    state: RuleSubEditState,
    onTypeChange: (Int) -> Unit,
    onNameChange: (String) -> Unit,
    onUrlChange: (String) -> Unit,
    onAutoUpdateChange: (Boolean) -> Unit,
    onSilentUpdateChange: (Boolean) -> Unit,
    onIntervalChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = "规则订阅", onClose = onDismiss)

        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                "类型",
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier.padding(end = 12.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.typeOptions.forEachIndexed { index, label ->
                    TypeChip(
                        label = label,
                        selected = state.typeIndex == index,
                        onClick = { onTypeChange(index) },
                    )
                }
            }
        }

        DialogTextField(
            hint = "名称",
            value = state.name,
            onValueChange = onNameChange,
            label = "名称",
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        DialogTextField(
            hint = "Url",
            value = state.url,
            onValueChange = onUrlChange,
            label = "Url",
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        DialogCheckRow(
            label = "自动更新",
            checked = state.autoUpdate,
            onCheckedChange = onAutoUpdateChange,
        )
        DialogCheckRow(
            label = "静默更新",
            checked = state.silentUpdate,
            enabled = state.autoUpdate,
            onCheckedChange = onSilentUpdateChange,
        )
        DialogTextField(
            hint = "24",
            value = state.updateInterval,
            onValueChange = onIntervalChange,
            label = "更新间隔（小时）",
            enabled = state.autoUpdate,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        DialogFooter(
            primaryLabel = "保存",
            onPrimary = onSave,
            secondaryLabel = "取消",
            onSecondary = onDismiss,
        )
    }
}

@Composable
private fun TypeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .clip(shape)
            .clickable(onClick = onClick)
            .background(if (selected) ComponentTokens.brandGold else ComponentTokens.bgSurface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            label,
            style = TextStyle(
                // R78：金底标签取深墨（金底 8.06），去掉纸白压金底（2.01 不达标）；未选同为正文墨。
                color = ComponentTokens.textPrimary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}
