package io.legado.app.ui.book.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.main.search.SearchTokens
import io.legado.app.ui.main.search.SourceCompareEntry
import io.legado.app.ui.main.search.SourceCompareFormat
import io.legado.app.ui.main.search.SourceCompareSheetState
import io.legado.app.ui.main.search.SourceFailureEntry
import io.legado.app.ui.main.search.searchInkClickable

/**
 * 落文 · 换源底部半屏（同书多源并排比较）
 *
 * - 磨砂遮罩点击关闭；半屏绢帛面自底部浮起，顶部圆角 + 拖拽柄。
 * - 每行一个候选源：源名 / 章节数 / 最新章节 / 最后更新时间 / 完整度 / 本轮实测耗时；
 *   推荐源暖金标记，选中行暖金描边点；点行即切（[onPick] 回传条目）。
 * - 颜色只取 [SearchTokens]；墨触无 ripple，不引 MaterialTheme。无源候选时给兜底文案，不留白。
 *
 * 数据来源：[SourceCompareSheetState] 由主控从本轮累积远程书目归集，测速耗时为结果层实测值；
 * 本组件只做展示与点选，不直接查 DAO / 网络。
 */
@Composable
fun SourceCompareSheet(
    state: SourceCompareSheetState,
    onPick: (SourceCompareEntry) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        // 磨砂遮罩：点击关闭半屏，不穿透到结果列表。
        Box(
            Modifier
                .fillMaxSize()
                .background(SearchTokens.BG_OVERLAY)
                .searchInkClickable(enabled = true, onClick = onDismiss),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .clip(RoundedCornerShape(topStart = SearchTokens.SHEET_TOP_RADIUS, topEnd = SearchTokens.SHEET_TOP_RADIUS))
                .background(SearchTokens.BG_SURFACE)
                .padding(bottom = SearchTokens.PAGE_PADDING),
        ) {
            // 拖拽柄
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 10.dp)
                    .size(width = SearchTokens.SHEET_HANDLE_WIDTH, height = SearchTokens.SHEET_HANDLE_HEIGHT)
                    .background(SearchTokens.COLOR_DIVIDER, RoundedCornerShape(2.dp)),
            )

            Spacer(Modifier.height(12.dp))

            // 标题行：书名 + 候选源计数副文。
            Column(Modifier.padding(horizontal = SearchTokens.PAGE_PADDING)) {
                BasicText(
                    text = state.title.ifBlank { SearchTokens.SOURCE_SHEET_TITLE },
                    style = TextStyle(
                        color = SearchTokens.TEXT_PRIMARY,
                        fontFamily = InkFonts.composeTitleFamily,
                        fontSize = 16.sp,
                    ),
                )
                Spacer(Modifier.height(2.dp))
                BasicText(
                    text = "${state.entries.size} 个可用来源",
                    style = TextStyle(
                        color = SearchTokens.TEXT_SECONDARY,
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 12.sp,
                    ),
                )
            }

            Spacer(Modifier.height(10.dp))

            if (state.entries.isEmpty()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = SearchTokens.SOURCE_SHEET_EMPTY,
                        style = TextStyle(
                            color = SearchTokens.TEXT_TERTIARY,
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 13.sp,
                        ),
                    )
                }
            } else {
                state.entries.forEach { entry ->
                    SourceCompareRow(
                        entry = entry,
                        recommended = entry.sourceKey == state.recommendedKey,
                        selected = entry.sourceKey == state.selectedKey,
                        onClick = { onPick(entry) },
                    )
                }
            }

            // 逐源未响应清单：本轮启用但未回源的源单列一区，云灰置底；无源候选时也挂在空态之下，
            // 让「哪些源没响应」在换源面板上可见，不留黑箱。
            if (state.failedSources.isNotEmpty()) {
                SourceFailureSection(state.failedSources)
            }
        }
    }
}

/** 单个候选源行：源名 + 推荐标记；章节 / 更新时间 / 最新章节副行；右侧耗时与完整度。 */
@Composable
private fun SourceCompareRow(
    entry: SourceCompareEntry,
    recommended: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SearchTokens.SHEET_ROW_MIN_HEIGHT)
            .searchInkClickable(enabled = true, onClick = onClick)
            .padding(horizontal = SearchTokens.PAGE_PADDING, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = entry.sourceName.ifBlank { entry.sourceKey },
                    style = TextStyle(
                        color = SearchTokens.TEXT_PRIMARY,
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 15.sp,
                    ),
                )
                if (recommended) {
                    Spacer(Modifier.width(8.dp))
                    BasicText(
                        text = SearchTokens.SOURCE_SHEET_RECOMMENDED,
                        style = TextStyle(
                            color = SearchTokens.BRAND_GOLD,
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 11.sp,
                        ),
                    )
                }
                if (entry.current) {
                    Spacer(Modifier.width(8.dp))
                    BasicText(
                        text = SearchTokens.SOURCE_SHEET_CURRENT,
                        style = TextStyle(
                            color = SearchTokens.TEXT_SECONDARY,
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 11.sp,
                        ),
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            val meta = listOf(
                SourceCompareFormat.chapterLabel(entry.chapterCount),
                SourceCompareFormat.updateLabel(entry.updateTime),
            ).joinToString(" · ")
            BasicText(
                text = meta,
                style = TextStyle(
                    color = SearchTokens.TEXT_SECONDARY,
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 12.sp,
                ),
                maxLines = 1,
            )

            val latest = entry.latestChapter?.trim().orEmpty()
            if (latest.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                BasicText(
                    text = latest,
                    style = TextStyle(
                        color = SearchTokens.TEXT_TERTIARY,
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 11.sp,
                    ),
                    maxLines = 1,
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(horizontalAlignment = Alignment.End) {
            BasicText(
                text = SourceCompareFormat.elapsedLabel(entry.elapsedMs),
                style = TextStyle(
                    color = if (entry.arrived) SearchTokens.BRAND_GOLD else SearchTokens.TEXT_TERTIARY,
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 12.sp,
                ),
            )
            Spacer(Modifier.height(4.dp))
            CompletenessDots(score = entry.completeness)
        }
    }
}

/** 完整度三点：按 0..3 分别点亮；未回源 / 低分熄灭，颜色取云灰与暖金。 */
@Composable
private fun CompletenessDots(score: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(3) { index ->
            val lit = index < score
            Box(
                Modifier
                    .size(6.dp)
                    .background(
                        if (lit) SearchTokens.BRAND_GOLD else SearchTokens.COLOR_DIVIDER,
                        RoundedCornerShape(3.dp),
                    ),
            )
        }
    }
}

/**
 * 逐源未响应分区：启用但本轮未回源的书源单列。
 *
 * 行内不可点（无副本可回）；源名云灰，右侧原因文案置底。清单条数已在结果层按
 * [SourceFailureList.MAX_SHOWN] 截断，标题如实显示本屏列出的条数。
 */
@Composable
private fun SourceFailureSection(failures: List<SourceFailureEntry>) {
    Spacer(Modifier.height(12.dp))
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = SearchTokens.PAGE_PADDING),
    ) {
        BasicText(
            text = "${SearchTokens.SOURCE_SHEET_FAILED_TITLE}（${failures.size}）",
            style = TextStyle(
                color = SearchTokens.TEXT_TERTIARY,
                fontFamily = InkFonts.composeFamily,
                fontSize = 12.sp,
            ),
        )
    }
    failures.forEach { failure ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SearchTokens.PAGE_PADDING, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = failure.sourceName,
                style = TextStyle(
                    color = SearchTokens.TEXT_TERTIARY,
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                ),
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            BasicText(
                text = failure.reason,
                style = TextStyle(
                    color = SearchTokens.TEXT_TERTIARY,
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 11.sp,
                ),
            )
        }
    }
}
