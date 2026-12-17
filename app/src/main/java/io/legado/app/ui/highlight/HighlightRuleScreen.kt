package io.legado.app.ui.highlight

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.data.entities.HighlightRule
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkSwitch
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.components.ToolRow

/**
 * 落文 · 高亮规则管理页（Compose 自绘壳）。
 *
 * 对应旧 `HighlightRuleActivity` + `HighlightRuleAdapter`：规则列表、行内启停 / 编辑 / 置顶置底 /
 * 删除、批量多选栏（全选 / 取消 / 启用 / 停用 / 置顶 / 置底 / 导出 / 分享 / 删除）、顶部新增 /
 * 导入 / 导出 / 分组管理 / 分组过滤、空态兜底。
 *
 * 选择态由宿主持有 uuid 集合；本屏只渲染快照与回调，不复制规则数据状态。
 */
@Composable
fun HighlightRuleScreen(
    rules: List<HighlightRule>,
    selection: List<HighlightRule>,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onImportLocal: () -> Unit,
    onExportAll: () -> Unit,
    onGroupManage: () -> Unit,
    onGroupFilter: () -> Unit,
    onToggleSelect: (HighlightRule, Boolean) -> Unit,
    onSelectAll: () -> Unit,
    onRevertSelection: () -> Unit,
    onSwitch: (HighlightRule, Boolean) -> Unit,
    onEdit: (HighlightRule) -> Unit,
    onTop: (HighlightRule) -> Unit,
    onBottom: (HighlightRule) -> Unit,
    onDelete: (HighlightRule) -> Unit,
    onEnableSelection: () -> Unit,
    onDisableSelection: () -> Unit,
    onTopSelection: () -> Unit,
    onBottomSelection: () -> Unit,
    onExportSelection: () -> Unit,
    onShareSelection: () -> Unit,
    onDeleteSelection: () -> Unit,
) {
    ToolPageScaffold(
        title = "Highlight rules",
        onBack = onBack,
        actions = listOf(
            ToolAction(label = "新增", onClick = onAdd),
            ToolAction(label = "导入", onClick = onImportLocal),
            ToolAction(label = "导出", onClick = onExportAll),
            ToolAction(label = "分组", onClick = onGroupManage),
            ToolAction(label = "过滤", onClick = onGroupFilter),
        ),
    ) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            if (selection.isNotEmpty()) {
                SelectionBar(
                    selectionSize = selection.size,
                    totalSize = rules.size,
                    onSelectAll = onSelectAll,
                    onRevert = onRevertSelection,
                    onEnable = onEnableSelection,
                    onDisable = onDisableSelection,
                    onTop = onTopSelection,
                    onBottom = onBottomSelection,
                    onExport = onExportSelection,
                    onShare = onShareSelection,
                    onDelete = onDeleteSelection,
                )
                Spacer(Modifier.height(8.dp))
            }
            if (rules.isEmpty()) {
                InkEmptyState(message = "No highlight rules", modifier = Modifier.fillMaxWidth())
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(rules, key = { it.uuid }) { rule ->
                        val selected = selection.any { it.uuid == rule.uuid }
                        RuleRow(
                            rule = rule,
                            selected = selected,
                            onToggleSelect = { onToggleSelect(rule, it) },
                            onSwitch = { onSwitch(rule, it) },
                            onEdit = { onEdit(rule) },
                            onTop = { onTop(rule) },
                            onBottom = { onBottom(rule) },
                            onDelete = { onDelete(rule) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionBar(
    selectionSize: Int,
    totalSize: Int,
    onSelectAll: () -> Unit,
    onRevert: () -> Unit,
    onEnable: () -> Unit,
    onDisable: () -> Unit,
    onTop: () -> Unit,
    onBottom: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = "已选 $selectionSize / 共 $totalSize",
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
            Spacer(Modifier.weight(1f))
            BarAction("全选", onSelectAll)
            Spacer(Modifier.width(8.dp))
            BarAction("取消", onRevert)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BarAction("启用", onEnable)
            BarAction("停用", onDisable)
            BarAction("置顶", onTop)
            BarAction("置底", onBottom)
            BarAction("导出", onExport)
            BarAction("分享", onShare)
            BarAction("删除", onDelete, danger = true)
        }
    }
}

@Composable
private fun RuleRow(
    rule: HighlightRule,
    selected: Boolean,
    onToggleSelect: (Boolean) -> Unit,
    onSwitch: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onTop: () -> Unit,
    onBottom: () -> Unit,
    onDelete: () -> Unit,
) {
    ToolRow(
        onClick = { onToggleSelect(!selected) },
        selected = selected,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    text = rule.displayLabel(),
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
            InkSwitch(checked = rule.isEnabled, onToggle = onSwitch)
            Spacer(Modifier.width(8.dp))
            BarAction("编辑", onEdit)
            BarAction("置顶", onTop)
            BarAction("置底", onBottom)
            BarAction("删除", onDelete, danger = true)
        }
    }
}

@Composable
private fun BarAction(label: String, onClick: () -> Unit, danger: Boolean = false) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(ComponentTokens.bgOverlay)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                // R78：遮罩浅纸背板上朱砂 1.61 / 茶褐 2.43 均不达 3.0；前景改深墨（遮罩浅纸 5.55）。
                color = ComponentTokens.textPrimary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

@Composable
private fun BasicText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    androidx.compose.foundation.text.BasicText(
        text = text,
        modifier = modifier,
        style = style,
    )
}

private fun HighlightRule.displayLabel(): String {
    val group = group
    return if (group.isNullOrBlank()) getDisplayName() else "[$group] ${getDisplayName()}"
}
