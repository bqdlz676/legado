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
 * 阅读菜单自定义面板（Compose 承接件，对应旧 `ReaderMenuConfigDialog.kt`）。
 *
 * 旧链路口径：一级菜单（primary）与更多菜单（more）两组条目勾选；勾掉一级条目即移入更多，
 * 勾回更多条目即回到一级；全选 / 清空 / 重置；落盘 `ReaderMenuConfig(primary, more)` 后
 * 回调宿主刷新菜单。分组顺序、条目键位与旧持久化格式一致，不另造键位表。
 *
 * 面板不持 Context / VM / SP / DAO；条目快照与落盘回调归壳层 `ReaderMenuConfigDialog`。
 * 拖拽排序与滑动多选手势在 Compose 列表层的承接挂账见回执 §3.2。
 */

/** 阅读菜单条目快照。[inPrimary] true 表示落在一级菜单，false 落在更多菜单。 */
data class ReaderMenuEntryUi(
    val key: String,
    val label: String,
    val inPrimary: Boolean,
)

@Composable
fun ReaderMenuConfigPanel(
    title: String,
    primary: List<ReaderMenuEntryUi>,
    more: List<ReaderMenuEntryUi>,
    onToggle: (ReaderMenuEntryUi) -> Unit,
    onSelectAll: () -> Unit,
    onClearAll: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DialogPanel(modifier = modifier) {
        DialogHeader(title = title, onClose = onDismiss)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DialogGhostButton(text = "全选", onClick = onSelectAll)
            DialogGhostButton(text = "清空", onClick = onClearAll)
            DialogGhostButton(text = "重置", onClick = onReset)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DialogSectionLabel("一级菜单")
            primary.forEach { entry ->
                DialogCheckRow(
                    label = entry.label,
                    checked = entry.inPrimary,
                    onCheckedChange = { onToggle(entry) },
                )
            }
            DialogSectionLabel("更多菜单")
            more.forEach { entry ->
                DialogCheckRow(
                    label = entry.label,
                    checked = !entry.inPrimary,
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
