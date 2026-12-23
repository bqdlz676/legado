package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
 * 编辑器设置弹窗（对应旧 `dialog_edit_settings.xml`）。
 *
 * 旧链路口径（SettingsDialog.kt）：
 * - 标题“配置”；字号行（点击拉起 9..36 数字选择器，文案为字号串）；
 * - 自动补全开关；
 * - 不可视字符设定区：行首 / 行中 / 行尾 / 空行 / 换行分隔线 / 选中区 六个勾选位；
 * - 勾选变更回写不可视字符位掩码，字号 / 补全即时落配置。
 *
 * 本组件只收纯展示状态与回调；位掩码拼装 / 配置持久化归宿主，组件不接 SP / DAO。
 */
data class EditorFlagsUi(
    val leading: Boolean,
    val inner: Boolean,
    val trailing: Boolean,
    val emptyLine: Boolean,
    val lineSeparator: Boolean,
    val inSelection: Boolean,
)

data class EditSettingsState(
    val title: String,
    val fontSizeLabel: String,
    val autoCompleteChecked: Boolean,
    val flags: EditorFlagsUi,
)

/** 不可视字符勾选位键值（与宿主位掩码位一一对应）。 */
enum class EditorFlagKey {
    LEADING, INNER, TRAILING, EMPTY_LINE, LINE_SEPARATOR, IN_SELECTION
}

@Composable
fun EditSettingsDialog(
    state: EditSettingsState,
    onFontSizeClick: () -> Unit,
    onAutoCompleteChange: (Boolean) -> Unit,
    onFlagChange: (EditorFlagKey, Boolean) -> Unit,
) {
    DialogPanel {
        DialogHeader(title = state.title)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickableNoRipple(onFontSizeClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                "font scale",
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            BasicText(
                state.fontSizeLabel,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
        }

        DialogCheckRow(
            label = "Automatic completion",
            checked = state.autoCompleteChecked,
            onCheckedChange = onAutoCompleteChange,
        )

        DialogSectionLabel("不可视字符设定")

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogCheckRow(
                    label = "行首",
                    checked = state.flags.leading,
                    onCheckedChange = { onFlagChange(EditorFlagKey.LEADING, it) },
                    modifier = Modifier.weight(1f),
                )
                DialogCheckRow(
                    label = "行中",
                    checked = state.flags.inner,
                    onCheckedChange = { onFlagChange(EditorFlagKey.INNER, it) },
                    modifier = Modifier.weight(1f),
                )
                DialogCheckRow(
                    label = "行尾",
                    checked = state.flags.trailing,
                    onCheckedChange = { onFlagChange(EditorFlagKey.TRAILING, it) },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogCheckRow(
                    label = "空行",
                    checked = state.flags.emptyLine,
                    onCheckedChange = { onFlagChange(EditorFlagKey.EMPTY_LINE, it) },
                    modifier = Modifier.weight(1f),
                )
                DialogCheckRow(
                    label = "换行",
                    checked = state.flags.lineSeparator,
                    onCheckedChange = { onFlagChange(EditorFlagKey.LINE_SEPARATOR, it) },
                    modifier = Modifier.weight(1f),
                )
                DialogCheckRow(
                    label = "选中",
                    checked = state.flags.inSelection,
                    onCheckedChange = { onFlagChange(EditorFlagKey.IN_SELECTION, it) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
