package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 编辑器主题切换弹窗（对应旧 `dialog_edit_change_theme.xml`）。
 *
 * 旧链路口径（ChangeThemeDialog.kt）：
 * - 标题“选择主题”；“跟随系统”开关，开启后按系统明暗取档；
 * - 左列四档暗色（莫奈柔光 / 现代深色 / 日光深色 / 渊默如海）；
 * - 右列四档浅色（莫奈亮光 / 现代浅色 / 日光浅色 / 素影清晖）；
 * - 主题序号：偶数落左列 index/2，奇数落右列 (index-1)/2；选择回写主题档并刷新编辑器。
 *
 * 本组件只收纯展示状态与回调；主题持久化 / 明暗判断归宿主，组件不接 SP / Context。
 */
data class ChangeThemeState(
    val title: String,
    val auto: Boolean,
    val selectedIndex: Int,
    val leftLabels: List<String>,
    val rightLabels: List<String>,
)

@Composable
fun EditChangeThemeDialog(
    state: ChangeThemeState,
    onAutoChange: (Boolean) -> Unit,
    onThemeSelect: (Int) -> Unit,
) {
    DialogPanel {
        DialogHeader(title = state.title)

        DialogCheckRow(
            label = "跟随系统",
            checked = state.auto,
            onCheckedChange = onAutoChange,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.leftLabels.forEachIndexed { index, label ->
                    DialogRadioOption(
                        label = label,
                        selected = state.selectedIndex == index * 2,
                        onClick = { onThemeSelect(index * 2) },
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.rightLabels.forEachIndexed { index, label ->
                    DialogRadioOption(
                        label = label,
                        selected = state.selectedIndex == index * 2 + 1,
                        onClick = { onThemeSelect(index * 2 + 1) },
                    )
                }
            }
        }
    }
}
