package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.contract.ComponentVisualState

/**
 * 书源选择弹窗（旧 `dialog_source_picker` / `SourcePickerDialog` 重写，书源规则族）。
 *
 * 旧宿主行为对照：
 * - 顶部标题「选择书源」+ 搜索框，关键字过滤可用书源；
 * - 列表行展示书源显示名 + 分组，点按回传单本书源并关闭；
 * - 工具栏菜单「切换延迟」打开延迟数值步进盘（旧 `NumberPickerDialog`）；
 * - 加载 / 空数据 / 离线三态各有兜底，不留白屏。
 *
 * 形参纪律：列表快照与搜索词由宿主灌入；不接 DAO / ViewModel / Context。
 */

/** 书源行快照。 */
data class SourcePickerRowUi(
    val key: String,
    val displayName: String,
    val group: String,
)

/** 书源选择状态快照。 */
data class SourcePickerState(
    val query: String,
    val rows: List<SourcePickerRowUi>,
    val loading: Boolean,
    val error: String?,
)

/**
 * @param onQueryChange 搜索关键字变更
 * @param onPick 点选书源（回传行 key）
 * @param onOpenDelayPicker 打开切换延迟步进盘
 * @param onDismiss 关闭弹窗
 */
@Composable
fun SourcePickerDialog(
    state: SourcePickerState,
    onQueryChange: (String) -> Unit,
    onPick: (String) -> Unit,
    onOpenDelayPicker: () -> Unit,
    onDismiss: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = "选择书源", onClose = onDismiss)

        DialogTextField(
            hint = "搜索书源",
            value = state.query,
            onValueChange = onQueryChange,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                state.loading -> BasicText(
                    "加载中…",
                    style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp),
                )

                !state.error.isNullOrBlank() -> InkEmptyState(
                    message = state.error,
                    offline = true,
                    state = ComponentVisualState.OFFLINE,
                    modifier = Modifier.fillMaxWidth(),
                )

                state.rows.isEmpty() -> InkEmptyState(
                    message = "没有可用书源",
                    state = ComponentVisualState.EMPTY,
                    modifier = Modifier.fillMaxWidth(),
                )

                else -> LazyColumn(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(state.rows) { _, row ->
                        SourceRow(row = row, onClick = { onPick(row.key) })
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DialogGhostButton("延迟设置", onClick = onOpenDelayPicker)
            DialogGhostButton("关闭", onClick = onDismiss)
        }
    }
}

@Composable
private fun SourceRow(row: SourcePickerRowUi, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                row.displayName.ifBlank { "未命名书源" },
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            if (row.group.isNotBlank()) {
                BasicText(
                    row.group,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 12.sp,
                    ),
                )
            }
        }
        DialogGhostButton("选择", onClick = onClick)
    }
}
