package io.legado.app.ui.main.search

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens

/**
 * 落文 · 搜索历史 / 热门面板（空闲态展示）
 *
 * - 历史词条可点选回填、可单条删除；右侧「清空历史」。
 * - 热门词条前置暖金小点；历史与热门同时为空时给引导兜底文案，不留白。
 * - 标签底 / 边线 Canvas 自绘，墨触无 ripple，颜色只取 [SearchTokens]。
 */
@Composable
fun SearchHistoryPanel(
    history: List<String>,
    hot: List<String>,
    hotSource: SearchHotSource,
    onPick: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (history.isEmpty() && hot.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp, horizontal = SearchTokens.PAGE_PADDING),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.text.BasicText(
                text = SearchTokens.HINT_GUIDE,
                style = TextStyle(
                    color = SearchTokens.TEXT_TERTIARY,
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                ),
            )
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SearchTokens.PAGE_PADDING),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (history.isNotEmpty()) {
            HistorySection(
                // 读侧按上限截断：迁移遗留的超大历史表不一次铺开，只展示最近 N 条；清理交给下次写入 trimHistory。N-076
                history = history.take(SearchHistoryLimit.MAX),
                onPick = onPick,
                onRemove = onRemove,
                onClear = onClearHistory,
            )
        }
        if (hot.isNotEmpty()) {
            HotSection(hot = hot, source = hotSource, onPick = onPick)
        }
    }
}

@Composable
private fun HistorySection(
    history: List<String>,
    onPick: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitle(SearchTokens.HISTORY_TITLE)
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .searchInkClickable(enabled = true, onClick = onClear)
                    .padding(4.dp),
            ) {
                androidx.compose.foundation.text.BasicText(
                    text = SearchTokens.CLEAR_HISTORY_LABEL,
                    style = TextStyle(
                        color = SearchTokens.TEXT_TERTIARY,
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 12.sp,
                    ),
                )
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(SearchTokens.CHIP_GAP)) {
            history.forEach { key ->
                HistoryChip(
                    text = key,
                    onClick = { onPick(key) },
                    onRemove = { onRemove(key) },
                )
            }
        }
    }
}

@Composable
private fun HotSection(hot: List<String>, source: SearchHotSource, onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(hotTitle(source))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(SearchTokens.CHIP_GAP)) {
            hot.forEach { key ->
                HotChip(text = key, dotColor = hotDot(source), onClick = { onPick(key) })
            }
        }
    }
}

/** 热门行标题按来源档位区分：高频「热门」/ 历史回流「最近搜过」/ 内置精选「猜你想搜」。 */
private fun hotTitle(source: SearchHotSource): String = when (source) {
    SearchHotSource.USAGE -> SearchTokens.HOT_TITLE
    SearchHotSource.HISTORY -> SearchTokens.HOT_TITLE_HISTORY
    SearchHotSource.SEED -> SearchTokens.HOT_TITLE_SEED
    SearchHotSource.EMPTY -> SearchTokens.HOT_TITLE
}

/** 前置点色按来源档位区分：高频暖金 / 历史回流古铜 / 内置精选云灰。 */
private fun hotDot(source: SearchHotSource): Color = when (source) {
    SearchHotSource.USAGE -> SearchTokens.BRAND_GOLD
    SearchHotSource.HISTORY -> SearchTokens.BRAND_COPPER
    SearchHotSource.SEED -> SearchTokens.TEXT_TERTIARY
    SearchHotSource.EMPTY -> SearchTokens.BRAND_GOLD
}

@Composable
private fun SectionTitle(text: String) {
    androidx.compose.foundation.text.BasicText(
        text = text,
        style = TextStyle(
            color = SearchTokens.TEXT_SECONDARY,
            fontFamily = InkFonts.composeTitleFamily,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            fontSize = 14.sp,
            letterSpacing = 0.06.sp,
        ),
    )
}

@Composable
private fun HistoryChip(text: String, onClick: () -> Unit, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(SearchTokens.BG_SURFACE, RoundedCornerShape(ComponentTokens.cardRadius))
            .searchInkClickable(enabled = true, onClick = onClick)
            .padding(horizontal = SearchTokens.CHIP_PADDING_H, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = text,
            style = TextStyle(
                color = SearchTokens.TEXT_PRIMARY,
                fontFamily = InkFonts.composeFamily,
                fontSize = 13.sp,
            ),
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(14.dp)
                .searchInkClickable(enabled = true, onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            ChipCross()
        }
    }
}

@Composable
private fun HotChip(text: String, dotColor: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(SearchTokens.BG_SURFACE, RoundedCornerShape(ComponentTokens.cardRadius))
            .searchInkClickable(enabled = true, onClick = onClick)
            .padding(horizontal = SearchTokens.CHIP_PADDING_H, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(6.dp)) {
            drawCircle(color = dotColor, radius = size.minDimension / 2f)
        }
        Spacer(Modifier.width(6.dp))
        androidx.compose.foundation.text.BasicText(
            text = text,
            style = TextStyle(
                color = SearchTokens.TEXT_SECONDARY,
                fontFamily = InkFonts.composeFamily,
                fontSize = 13.sp,
            ),
        )
    }
}

@Composable
private fun ChipCross() {
    Canvas(Modifier.size(12.dp)) {
        val stroke = 1.2.dp.toPx()
        val pad = 3.dp.toPx()
        drawLine(
            color = SearchTokens.TEXT_TERTIARY,
            start = Offset(pad, pad),
            end = Offset(size.width - pad, size.height - pad),
            strokeWidth = stroke,
        )
        drawLine(
            color = SearchTokens.TEXT_TERTIARY,
            start = Offset(size.width - pad, pad),
            end = Offset(pad, size.height - pad),
            strokeWidth = stroke,
        )
    }
}
