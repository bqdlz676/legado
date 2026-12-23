package io.legado.app.ui.rss.subscription

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.data.entities.RuleSub
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolGlyphButton
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.components.ToolRow

/**
 * 落文 · 规则订阅（Compose 自绘壳）。
 *
 * 对应旧 `RuleSubActivity` + `RuleSubAdapter`：规则订阅条目列表；
 * 条目点击按类型导入源规则，编辑 / 删除 / 上移 / 下移在条目操作里完成；顶栏新增订阅。
 *
 * 兜底：无订阅 → 空态 + 新增入口。
 */
@Composable
fun RuleSubScreen(
    rules: List<RuleSub>,
    addLabel: String,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (RuleSub) -> Unit,
    onEdit: (RuleSub) -> Unit,
    onDelete: (RuleSub) -> Unit,
    onReorder: (Int, Int) -> Unit,
) {
    ToolPageScaffold(
        title = "规则订阅",
        onBack = onBack,
        actions = listOf(ToolAction(label = addLabel, onClick = onAdd)),
    ) {
        if (rules.isEmpty()) {
            InkEmptyState(message = "暂无规则订阅", modifier = Modifier.fillMaxWidth())
        } else {
            LazyColumn(Modifier.fillMaxWidth()) {
                itemsIndexed(rules, key = { _, item -> item.id }) { index, rule ->
                    RuleSubRow(
                        rule = rule,
                        canMoveUp = index > 0,
                        canMoveDown = index < rules.size - 1,
                        onClick = { onOpen(rule) },
                        onEdit = { onEdit(rule) },
                        onDelete = { onDelete(rule) },
                        onMoveUp = { onReorder(index, index - 1) },
                        onMoveDown = { onReorder(index, index + 1) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RuleSubRow(
    rule: RuleSub,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    ToolRow(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        content = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.text.BasicText(
                            text = typeLabel(rule.type),
                            style = TextStyle(
                                color = ComponentTokens.stoneBlue,
                                fontSize = 12.sp,
                                fontFamily = InkFonts.composeSansFamily,
                            ),
                        )
                        Spacer(Modifier.width(ComponentTokens.spaceXs))
                        androidx.compose.foundation.text.BasicText(
                            text = rule.name.ifBlank { rule.url },
                            style = TextStyle(
                                color = ComponentTokens.textPrimary,
                                fontSize = 15.sp,
                                fontFamily = InkFonts.composeTitleFamily,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                    Spacer(Modifier.height(ComponentTokens.spaceXs))
                    androidx.compose.foundation.text.BasicText(
                        text = rule.url,
                        style = TextStyle(
                            color = ComponentTokens.textSecondary,
                            fontSize = 13.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                    val updateSummary = buildList {
                        if (rule.autoUpdate) add("自动 ${rule.updateInterval}h")
                        if (rule.silentUpdate) add("静默")
                    }.joinToString(" · ")
                    if (updateSummary.isNotEmpty()) {
                        Spacer(Modifier.height(ComponentTokens.spaceXs))
                        androidx.compose.foundation.text.BasicText(
                            text = updateSummary,
                            style = TextStyle(
                                color = ComponentTokens.textTertiary,
                                fontSize = 12.sp,
                                fontFamily = InkFonts.composeSansFamily,
                            ),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                    ToolGlyphButton(label = "↑", contentDescription = "上移", onClick = onMoveUp, enabled = canMoveUp)
                    ToolGlyphButton(label = "↓", contentDescription = "下移", onClick = onMoveDown, enabled = canMoveDown)
                    ToolGlyphButton(label = "✎", contentDescription = "编辑", onClick = onEdit)
                    ToolGlyphButton(label = "删", contentDescription = "删除", onClick = onDelete)
                }
            }
        },
    )
}

private fun typeLabel(type: Int): String = when (type) {
    1 -> "RssSource"
    2 -> "ReplaceRule"
    else -> "BookSource"
}
