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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkSwitch
import io.legado.app.ui.components.contract.ComponentVisualState

/**
 * 目录规则选择弹窗（旧 `dialog_toc_regex` / `TxtTocRuleDialog` 重写，目录规则族）。
 *
 * 旧宿主行为对照：
 * - 顶部标题 + 搜索框过滤规则；列表行：单选圈 + 规则名 + 示例 + 启用开关 + 编辑 / 删除入口；
 * - 单选命中后「确定」回传该规则的正则 + 替换串（旧 `onTocRegexDialogResult`）；
 * - 工具栏菜单：新增 / 本地导入 / 在线导入 / 扫码 / 恢复默认 / 帮助；新架构这些动作收为
 *   顶部幽灵按钮与回调，具体导入分流由宿主编排层负责；
 * - 拖拽排序在新架构列表槽内不承载，排序回写归宿主规则层。
 *
 * 形参纪律：规则快照与搜索词由宿主灌入；不接 DAO / ViewModel / Context。
 */

/** 目录规则行快照。 */
data class TocRuleRowUi(
    val id: Long,
    val name: String,
    val example: String,
    val enabled: Boolean,
    val selected: Boolean,
)

/** 目录规则选择状态快照。 */
data class TocRulePickerState(
    val query: String,
    val rows: List<TocRuleRowUi>,
    val loading: Boolean,
    val error: String?,
)

/**
 * @param onQueryChange 搜索关键字变更
 * @param onSelect 单选某条规则
 * @param onToggleEnabled 启用开关变更
 * @param onEdit 编辑某条规则
 * @param onDelete 删除某条规则
 * @param onAdd 新增规则
 * @param onImport 导入规则（本地 / 在线分流由宿主定）
 * @param onConfirm 确定所选规则
 * @param onDismiss 关闭弹窗
 */
@Composable
fun TocRulePickerDialog(
    state: TocRulePickerState,
    onQueryChange: (String) -> Unit,
    onSelect: (Long) -> Unit,
    onToggleEnabled: (Long, Boolean) -> Unit,
    onEdit: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onAdd: () -> Unit,
    onImport: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    // 目录规则列表自带 LazyColumn 滚动：关闭面板外壳滚动，避免同轴嵌套滚动在测量期抛无限高约束异常。
    DialogPanel(scrollable = false) {
        DialogHeader(title = "目录规则", onClose = onDismiss)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DialogGhostButton("新增", onClick = onAdd)
            DialogGhostButton("导入", onClick = onImport)
        }

        DialogTextField(
            hint = "搜索规则",
            value = state.query,
            onValueChange = onQueryChange,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 140.dp),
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
                    message = "暂无目录规则",
                    state = ComponentVisualState.EMPTY,
                    modifier = Modifier.fillMaxWidth(),
                )

                else -> LazyColumn(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(state.rows) { _, row ->
                        TocRuleRow(
                            row = row,
                            onSelect = { onSelect(row.id) },
                            onToggleEnabled = { onToggleEnabled(row.id, it) },
                            onEdit = { onEdit(row.id) },
                            onDelete = { onDelete(row.id) },
                        )
                    }
                }
            }
        }

        DialogFooter(
            primaryLabel = "确定",
            onPrimary = onConfirm,
            secondaryLabel = "取消",
            onSecondary = onDismiss,
        )
    }
}

@Composable
private fun TocRuleRow(
    row: TocRuleRowUi,
    onSelect: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(end = 12.dp, start = 4.dp)) {
            BasicText(
                if (row.selected) "●" else "○",
                style = TextStyle(
                    color = if (row.selected) ComponentTokens.brandGold else ComponentTokens.textTertiary,
                    fontSize = 16.sp,
                ),
            )
        }
        Column(Modifier.weight(1f)) {
            BasicText(
                row.name.ifBlank { "未命名规则" },
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            if (row.example.isNotBlank()) {
                BasicText(
                    row.example,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 12.sp,
                    ),
                )
            }
        }
        InkSwitch(checked = row.enabled, onToggle = onToggleEnabled)
        DialogGhostButton("编辑", onClick = onEdit)
        DialogGhostButton("删除", onClick = onDelete)
    }
}
