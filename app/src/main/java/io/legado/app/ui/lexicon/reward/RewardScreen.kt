package io.legado.app.ui.lexicon.reward

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.components.ToolRow
import io.legado.app.ui.components.toolListArrangement

/**
 * 开放考据（悬赏）列表骨架。
 *
 * 列表行：subject / 域标签 / 终态角标 / 缺口摘要 / 已试·候选源计数·attempts；
 * 出站箱 pending 条目回显「已认领 · 待审」，不按已解展示。筛选：域 chips + 关键词搜索框。
 * 提交表单见 [RewardSubmissionSheet]；数据主控见 [RewardViewModel]。
 */
@Composable
fun RewardScreen(
    state: RewardListState,
    items: List<RewardItem>,
    domains: List<String>,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onDomainChange: (String?) -> Unit,
    onRetry: () -> Unit,
    onOpenSubmit: (RewardItem) -> Unit,
) {
    ToolPageScaffold(title = "开放考据", onBack = onBack) {
        RewardSearchBox(query = state.query, onQueryChange = onQueryChange)
        DomainFilterChips(
            domains = domains,
            selected = state.domain,
            onSelect = onDomainChange,
        )
        when {
            state.loading -> LoadingBody()
            state.error != null -> ErrorBody(state.error ?: "", onRetry)
            items.isEmpty() -> EmptyBody()
            else -> RewardList(
                items = items,
                claimedIds = state.claimedIds,
                onOpenSubmit = onOpenSubmit,
            )
        }
    }
}

@Composable
private fun RewardSearchBox(query: String, onQueryChange: (String) -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = FontFamily.Serif,
            ),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(ComponentTokens.textAccent),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    androidx.compose.foundation.text.BasicText(
                        "搜索词条 / 缺口 / 备注",
                        style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp),
                    )
                }
                inner()
            },
        )
    }
}

@Composable
private fun DomainFilterChips(
    domains: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(label = "全部", active = selected == null) { onSelect(null) }
        domains.forEach { domain ->
            FilterChip(label = domain, active = selected == domain) { onSelect(domain) }
        }
    }
}

@Composable
private fun FilterChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(if (active) ComponentTokens.colorGlow else ComponentTokens.bgSurface)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            label,
            style = TextStyle(
                color = if (active) ComponentTokens.textAccent else ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
    }
}

@Composable
private fun RewardList(
    items: List<RewardItem>,
    claimedIds: Set<String>,
    onOpenSubmit: (RewardItem) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 14.dp),
        verticalArrangement = toolListArrangement,
        contentPadding = PaddingValues(vertical = 12.dp),
    ) {
        items(items, key = { it.ledgerId }) { item ->
            val claimed = item.ledgerId in claimedIds
            ToolRow(onClick = { onOpenSubmit(item) }) {
                Column(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            androidx.compose.foundation.text.BasicText(
                                item.subject,
                                style = TextStyle(
                                    color = ComponentTokens.textPrimary,
                                    fontSize = 15.sp,
                                    fontFamily = FontFamily.Serif,
                                ),
                            )
                            androidx.compose.foundation.text.BasicText(
                                item.domain,
                                style = TextStyle(
                                    color = ComponentTokens.textTertiary,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.SansSerif,
                                ),
                            )
                        }
                        Badge(text = item.badgeText, emphasized = claimed)
                    }
                    if (item.missingFields.isNotBlank()) {
                        androidx.compose.foundation.text.BasicText(
                            item.missingFields,
                            style = TextStyle(
                                color = ComponentTokens.textSecondary,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Serif,
                                lineHeight = 19.sp,
                            ),
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    Row(
                        Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MetaTag("已试 ${item.triedSourceCount}")
                        MetaTag("候选 ${item.nextSourceCount}")
                        MetaTag("attempts ${item.attempts}")
                        if (claimed) {
                            MetaTag("已认领 · 待审", emphasized = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Badge(text: String, emphasized: Boolean = false) {
    Box(
        Modifier
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(if (emphasized) ComponentTokens.colorGlow else ComponentTokens.bgPage)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        androidx.compose.foundation.text.BasicText(
            text,
            style = TextStyle(
                color = if (emphasized) ComponentTokens.textAccent else ComponentTokens.textSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
    }
}

@Composable
private fun MetaTag(text: String, emphasized: Boolean = false) {
    androidx.compose.foundation.text.BasicText(
        text,
        style = TextStyle(
            color = if (emphasized) ComponentTokens.textAccent else ComponentTokens.textTertiary,
            fontSize = 11.sp,
            fontFamily = FontFamily.SansSerif,
        ),
    )
}

@Composable
private fun LoadingBody() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.text.BasicText(
            "载入中…",
            style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp),
        )
    }
}

@Composable
private fun ErrorBody(message: String, onRetry: () -> Unit) {
    InkEmptyState(
        message = message.ifBlank { "悬赏台账读取失败" },
        offline = true,
        actionLabel = "重试",
        onAction = onRetry,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun EmptyBody() {
    InkEmptyState(
        message = "当前筛选下暂无可悬赏条目",
        state = io.legado.app.ui.components.contract.ComponentVisualState.EMPTY,
        modifier = Modifier.fillMaxSize(),
    )
}
