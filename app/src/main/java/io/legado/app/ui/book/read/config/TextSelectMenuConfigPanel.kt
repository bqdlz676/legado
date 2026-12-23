package io.legado.app.ui.book.read.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.dialog.DialogCheckRow
import io.legado.app.ui.components.dialog.DialogGhostButton
import io.legado.app.ui.components.dialog.DialogHeader
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogPrimaryButton
import io.legado.app.ui.components.dialog.DialogSectionLabel

/**
 * 划词菜单自定义面板（Compose 承接件，对应旧 `TextSelectMenuConfigDialog.kt`）。
 *
 * 旧链路口径：常用栏（bar）与更多菜单（more）两组条目；勾掉常用栏条目即移入更多，
 * 勾回更多条目即回到常用栏；跨区移动由箭头 / 勾选触发；重置回默认分组。落盘
 * `TextSelectMenuConfig(bar, more)` 后回调宿主刷新划词菜单。条目键位沿用旧持久化格式。
 *
 * 面板不持 Context / VM / SP / DAO；条目快照与落盘回调归壳层 `TextSelectMenuConfigDialog`。
 * 拖拽排序手势在 Compose 列表层的承接挂账见回执 §3.3。
 */

/** 划词菜单条目快照。[inBar] true 表示落在常用栏，false 落在更多菜单。 */
data class TextSelectEntryUi(
    val key: String,
    val label: String,
    val inBar: Boolean,
)

@Composable
fun TextSelectMenuConfigPanel(
    title: String,
    bar: List<TextSelectEntryUi>,
    more: List<TextSelectEntryUi>,
    onToggle: (TextSelectEntryUi) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 菜单列表自带纵向滚动：关闭面板外壳滚动，避免同轴嵌套滚动在测量期抛无限高约束异常。
    DialogPanel(modifier = modifier, scrollable = false) {
        DialogHeader(title = title, onClose = onDismiss)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DialogGhostButton(text = "重置", onClick = onReset)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DialogSectionLabel("常用栏")
            bar.forEach { entry ->
                DialogCheckRow(
                    label = entry.label,
                    checked = entry.inBar,
                    onCheckedChange = { onToggle(entry) },
                )
            }
            DialogSectionLabel("更多菜单")
            more.forEach { entry ->
                DialogCheckRow(
                    label = entry.label,
                    checked = !entry.inBar,
                    onCheckedChange = { onToggle(entry) },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            DialogPrimaryButton(text = "关闭", onClick = onDismiss)
        }
    }
}
