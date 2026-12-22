package io.legado.app.ui.rss.source.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.rss.ink.rssPaper

/**
 * 落文 · RSS 源调试页（Compose 自绘壳）。
 *
 * 对应旧 `RssSourceDebugActivity` + `RssSourceDebugAdapter`：关键字 / 分类 / 内容页三种调试入口、
 * 调试日志滚动列表、加载态、列表源码 / 内容源码弹窗入口。
 *
 * 兜底：无日志且非加载中 → 空态文案；加载中 → 居中提示，不空白崩屏。
 */
@Composable
fun RssSourceDebugScreen(
    title: String,
    query: String,
    onQueryChange: (String) -> Unit,
    helpOpen: Boolean,
    logs: List<String>,
    loading: Boolean,
    sortLabel: String,
    onSubmit: () -> Unit,
    onMy: () -> Unit,
    onSystem: () -> Unit,
    onSortClick: () -> Unit,
    onSortLongClick: () -> Unit,
    onContent: () -> Unit,
    onShowListSrc: () -> Unit,
    onShowContentSrc: () -> Unit,
    onBack: () -> Unit,
) {
    ToolPageScaffold(
        title = title,
        onBack = onBack,
        actions = listOf(
            ToolAction(label = stringResource(R.string.rss_debug_list_source), onClick = onShowListSrc),
            ToolAction(label = stringResource(R.string.rss_debug_content_source), onClick = onShowContentSrc),
        ),
    ) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            SearchRow(
                query = query,
                onQueryChange = onQueryChange,
                onSubmit = onSubmit,
            )
            Spacer(Modifier.height(12.dp))
            if (helpOpen) {
                HelpPanel(
                    sortLabel = sortLabel,
                    onMy = onMy,
                    onSystem = onSystem,
                    onSortClick = onSortClick,
                    onSortLongClick = onSortLongClick,
                    onContent = onContent,
                )
            } else {
                if (logs.isEmpty() && !loading) {
                    InkEmptyState(message = stringResource(R.string.rss_debug_empty_logs), modifier = Modifier.fillMaxWidth())
                } else {
                    LazyColumn(Modifier.fillMaxWidth()) {
                        items(logs) { line ->
                            LogLine(line)
                        }
                    }
                }
            }
            if (loading) {
                Box(
                    Modifier.fillMaxWidth().padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    DebugText(
                        text = "调试中…",
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 13.sp,
                            fontFamily = InkFonts.composeSansFamily,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchRow(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        androidx.compose.foundation.text.BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f),
            textStyle = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    DebugText(
                        text = "调试搜索>>输入关键字，如：",
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 12.sp,
                            fontFamily = InkFonts.composeSansFamily,
                        ),
                    )
                }
                inner()
            },
        )
        DebugText(
            text = "搜索",
            modifier = Modifier.combinedClickable(onClick = onSubmit),
            style = TextStyle(
                color = ComponentTokens.textAccent,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeSansFamily,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

@Composable
private fun HelpPanel(
    sortLabel: String,
    onMy: () -> Unit,
    onSystem: () -> Unit,
    onSortClick: () -> Unit,
    onSortLongClick: () -> Unit,
    onContent: () -> Unit,
) {
    // 背景归属对齐旧 activity_rss_source_debug.xml：面板根节点挂一次 RSS 壳纸底（rssPaper，
    // 对应旧 @color/background）；内层可点行不叠卡片底，只靠暖金细描边（ComponentTokens.brandGold 派生 45% 透）
    // 与间距分层。归属契约快照见 HelpPanelBackgroundContract.current。
    val panelGap = HelpPanelBackgroundContract.current.childCardGapDp.dp
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rssPaper),
        verticalArrangement = Arrangement.spacedBy(panelGap),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickChip("我的", onMy)
            QuickChip("系统", onSystem)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                // 旧 goldStroke=品牌金 45% 描边；组件库无独立描金槽，由 brandGold 派生 45% 透
                .border(
                    ComponentTokens.borderWidth,
                    ComponentTokens.brandGold.copy(alpha = 0.45f),
                    RoundedCornerShape(ComponentTokens.cardRadius),
                )
                .combinedClickable(onClick = onSortClick, onLongClick = onSortLongClick)
                .padding(12.dp),
        ) {
            DebugText(
                text = sortLabel.ifBlank { "调试分类>>输入分类URL，如：" },
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                // 旧 goldStroke=品牌金 45% 描边；组件库无独立描金槽，由 brandGold 派生 45% 透
                .border(
                    ComponentTokens.borderWidth,
                    ComponentTokens.brandGold.copy(alpha = 0.45f),
                    RoundedCornerShape(ComponentTokens.cardRadius),
                )
                .combinedClickable(onClick = onContent)
                .padding(12.dp),
        ) {
            DebugText(
                text = "调试内容页>>输入内容页URL，如：",
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
        }
    }
}

@Composable
private fun QuickChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .background(ComponentTokens.bgOverlay)
            .combinedClickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        DebugText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}

@Composable
private fun LogLine(line: String) {
    androidx.compose.foundation.text.BasicText(
        text = line,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        style = TextStyle(
            color = ComponentTokens.textSecondary,
            fontSize = 12.sp,
            fontFamily = InkFonts.composeSansFamily,
        ),
    )
}

@Composable
private fun DebugText(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    androidx.compose.foundation.text.BasicText(
        text = text,
        modifier = modifier,
        style = style,
    )
}
