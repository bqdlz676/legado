package io.legado.app.ui2.searchpage.view

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.searchpage.skeleton.SearchMotion
import io.legado.app.ui2.searchpage.state.SearchHitUi
import io.legado.app.ui2.searchpage.state.highlightRanges
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 命中片段列表：[LazyColumn] 逐行渲染；片段内命中段描暖金底，其余文字取主墨色。
 *
 * 状态与点击后果：
 * - [hits] 为空时列表区只留纸面底色，上层叠加空态 / 骨架组件，本组件不画占位行；
 * - 点击任一条目回调 [onOpen]，由上层跳转对应书籍章节；本组件不持有选中态；
 * - 行入场走 [SearchMotion.hitEnter] 错峰动效；颜色全部取自皮肤色板。
 */
@Composable
fun HitList(
    hits: List<SearchHitUi>,
    onOpen: (SearchHitUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(hits) { index, hit ->
            AnimatedVisibility(
                visible = true,
                enter = SearchMotion.hitEnter(index),
            ) {
                HitRow(hit = hit, onClick = { onOpen(hit) })
            }
        }
    }
}

/** 单行命中：标题行 + 上下文片段；章节名非空时附在标题右侧。 */
@Composable
private fun HitRow(hit: SearchHitUi, onClick: () -> Unit) {
    val spec = LocalSkin.current
    val highlight = Color(spec.palette.gold2).copy(alpha = 0.18f)

    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                text = hit.title,
                style = TextStyle(
                    color = Color(spec.palette.textPrimary),
                    fontSize = 15.sp,
                ),
            )
            if (hit.chapter.isNotBlank()) {
                BasicText(
                    text = hit.chapter,
                    style = TextStyle(
                        color = Color(spec.palette.textTertiary),
                        fontSize = 12.sp,
                    ),
                )
            }
        }
        BasicText(
            text = annotateSnippet(hit, highlight),
            style = TextStyle(
                color = Color(spec.palette.textSecondary),
                fontSize = 13.sp,
                lineHeight = 19.sp,
            ),
        )
    }
}

/** 片段标注：命中区间描暖金底；区间非法（越界 / 反序 / 空段）由 [highlightRanges] 兜空表。 */
private fun annotateSnippet(snippet: String, highlight: Color): AnnotatedString {
    val ranges = highlightRanges(
        SearchHitUi(bookId = "", title = "", snippet = snippet, hitStart = 0, hitEnd = 0, chapter = ""),
    )
    val builder = AnnotatedString.Builder()
    if (ranges.isEmpty()) {
        builder.append(snippet)
        return builder.toAnnotatedString()
    }
    var cursor = 0
    ranges.sortedBy { it.first }.forEach { range ->
        val start = range.first.coerceIn(0, snippet.length)
        val end = (range.last + 1).coerceIn(0, snippet.length)
        if (start > cursor) builder.append(snippet, cursor, start)
        builder.withStyle(background = highlight) { append(snippet, start, end) }
        cursor = end
    }
    if (cursor < snippet.length) builder.append(snippet, cursor, snippet.length)
    return builder.toAnnotatedString()
}
