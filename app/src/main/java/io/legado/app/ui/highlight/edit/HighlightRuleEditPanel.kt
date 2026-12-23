package io.legado.app.ui.highlight.edit

import io.legado.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.dialog.DialogCheckRow
import io.legado.app.ui.components.dialog.DialogFooter
import io.legado.app.ui.components.dialog.DialogHeader
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogTextField

/**
 * 高亮规则编辑面板（对应旧 `dialog_highlight_rule_edit.xml`）。
 *
 * 旧链路口径（HighlightRuleEditDialog.kt）：
 * - 表单：名称、分组、关键词 / 正则、作用域；勾选 使用正则 / 作用于正文 / 作用于章节标题；
 * - 「Style」动作打开样式面板；预览行按当前样式渲染样例文字（填充色 / 字色）；
 * - 取消关闭；确定前校验规则有效性，落库归宿主。
 *
 * 规则实体、Room 读写、颜色选择器与样式子弹窗全部归宿主；本组件只收纯展示状态与回调 lambda，
 * 不持 Context / VM / SP / DAO / 位图。
 */

/** 表单快照。 */
data class HighlightRuleEditState(
    val name: String,
    val group: String,
    val pattern: String,
    val isRegex: Boolean,
    val applyToBody: Boolean,
    val applyToTitle: Boolean,
    val scope: String,
    val styleLabel: String,
    val previewText: String,
    val previewFill: Boolean,
    val previewColor: Long,
    val okEnabled: Boolean,
)

/**
 * @param state 表单快照。
 * @param onName 名称变化。
 * @param onGroup 分组变化。
 * @param onPattern 关键词 / 正则变化。
 * @param onScope 作用域变化。
 * @param onRegex 「使用正则」勾选变化。
 * @param onBody 「作用于正文」勾选变化。
 * @param onTitle 「作用于章节标题」勾选变化。
 * @param onOpenStyle 打开样式面板。
 * @param onCancel 取消关闭。
 * @param onOk 确定提交（校验与落库由宿主完成）。
 */
@Composable
fun HighlightRuleEditPanel(
    state: HighlightRuleEditState,
    onName: (String) -> Unit,
    onGroup: (String) -> Unit,
    onPattern: (String) -> Unit,
    onScope: (String) -> Unit,
    onRegex: (Boolean) -> Unit,
    onBody: (Boolean) -> Unit,
    onTitle: (Boolean) -> Unit,
    onOpenStyle: () -> Unit,
    onCancel: () -> Unit,
    onOk: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = stringResource(R.string.highlight_rule_edit_title))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DialogTextField(
                hint = stringResource(R.string.name),
                value = state.name,
                onValueChange = onName,
                singleLine = true,
            )
            DialogTextField(
                hint = stringResource(R.string.highlight_rule_group_optional),
                value = state.group,
                onValueChange = onGroup,
                singleLine = true,
            )
            DialogTextField(
                hint = stringResource(R.string.highlight_rule_pattern_hint),
                value = state.pattern,
                onValueChange = onPattern,
                singleLine = false,
                monospace = true,
            )

            DialogCheckRow(
                label = stringResource(R.string.use_regex),
                checked = state.isRegex,
                onCheckedChange = onRegex,
            )
            DialogCheckRow(
                label = stringResource(R.string.highlight_rule_apply_body),
                checked = state.applyToBody,
                onCheckedChange = onBody,
            )
            DialogCheckRow(
                label = stringResource(R.string.highlight_rule_apply_title),
                checked = state.applyToTitle,
                onCheckedChange = onTitle,
            )

            DialogTextField(
                hint = stringResource(R.string.highlight_rule_scope_hint),
                value = state.scope,
                onValueChange = onScope,
                singleLine = true,
            )

            // 样式动作 + 预览行
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                androidx.compose.foundation.text.BasicText(
                    state.styleLabel,
                    modifier = Modifier
                        .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                        .clickable(onClick = onOpenStyle)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    style = TextStyle(
                        color = ComponentTokens.textAccent,
                        fontSize = 14.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                        .background(
                            if (state.previewFill) Color(state.previewColor)
                            else ComponentTokens.bgSurface,
                        )
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    androidx.compose.foundation.text.BasicText(
                        state.previewText,
                        style = TextStyle(
                            color = ComponentTokens.textPrimary,
                            fontSize = 14.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                }
            }
        }

        DialogFooter(
            primaryLabel = stringResource(R.string.ok),
            onPrimary = onOk,
            secondaryLabel = stringResource(R.string.cancel),
            onSecondary = onCancel,
            enabled = state.okEnabled,
        )
    }
}
