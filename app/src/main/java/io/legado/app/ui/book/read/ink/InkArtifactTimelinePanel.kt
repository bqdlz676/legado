package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens

/**
 * 名物年代时间轴面板：按年代顺序聚合在册名物，同年代成组、跨代分组可折叠展开。
 *
 * 与既有干支 / 节气 / 星宿三槽位上下共存，互不占用；年代待考条目收为尾组并显式标注，
 * 不落空白态。槽位缺失（名物池为空）落「名物目录待载」兜底行。
 */
@Composable
internal fun ArtifactEraTimelinePanel(groups: List<EraTimelineGroup>, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(InkTokens.BG_SURFACE, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            text = "名物年代",
            style = TextStyle(
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = ComponentTokens.fontSize13,
                color = InkTokens.TEXT_PRIMARY,
            ),
        )

        if (groups.isEmpty()) {
            BasicText(
                text = "名物目录待载",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = ComponentTokens.fontSize12,
                    color = InkTokens.TEXT_TERTIARY,
                ),
            )
            return
        }

        val expanded = remember { mutableStateMapOf<String, Boolean>() }
        groups.forEach { group ->
            val key = group.label + (group.startYear?.toString() ?: "-")
            val open = expanded[key] ?: group.pending.not()
            EraGroupRow(
                group = group,
                open = open,
                onToggle = { expanded[key] = !open },
            )
        }
    }
}

@Composable
private fun EraGroupRow(
    group: EraTimelineGroup,
    open: Boolean,
    onToggle: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = group.label,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = ComponentTokens.fontSize14,
                        color = InkTokens.TEXT_PRIMARY,
                    ),
                )
                val range = rangeText(group.startYear, group.endYear)
                if (range.isNotBlank()) {
                    BasicText(
                        text = "　$range",
                        style = TextStyle(
                            fontFamily = InkFonts.composeNumberFamily,
                            fontSize = ComponentTokens.fontSize11,
                            color = InkTokens.TEXT_SECONDARY,
                        ),
                    )
                }
            }
            BasicText(
                text = "${group.items.size} 条 · ${if (open) "收起" else "展开"}",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = ComponentTokens.fontSize11,
                    color = InkTokens.TEXT_TERTIARY,
                ),
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        if (open) {
            group.items.forEach { item ->
                EraItemRow(item)
            }
        }
    }
}

@Composable
private fun EraItemRow(item: ArtifactEraItem) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, top = 2.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = item.name,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = ComponentTokens.fontSize13,
                    color = InkTokens.TEXT_PRIMARY,
                ),
            )
            BasicText(
                text = "　${confidenceText(item)}",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = ComponentTokens.fontSize10,
                    color = InkTokens.TEXT_TERTIARY,
                ),
            )
        }
        BasicText(
            text = item.sourceRef,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ComponentTokens.fontSize11,
                color = InkTokens.TEXT_SECONDARY,
            ),
        )
        item.notes.forEach { note ->
            BasicText(
                text = note,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = ComponentTokens.fontSize10,
                    color = InkTokens.TEXT_TERTIARY,
                ),
            )
        }
        item.crossCheck?.note?.let { note ->
            BasicText(
                text = note,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = ComponentTokens.fontSize10,
                    color = InkTokens.TEXT_TERTIARY,
                ),
            )
        }
    }
}

private fun confidenceText(item: ArtifactEraItem): String = when (item.confidence) {
    EraConfidence.DIRECT -> "正文期相"
    EraConfidence.REIGN -> "年号纪年"
    EraConfidence.DOCUMENT -> "文献出处"
    EraConfidence.PENDING -> "待考"
}

private fun rangeText(start: Int?, end: Int?): String {
    if (start == null || end == null) return ""
    return "${yearText(start)} – ${yearText(end)}"
}

private fun yearText(year: Int): String = when {
    year > 0 -> "公元$year"
    year < 0 -> "前${-year}"
    else -> "0"
}
