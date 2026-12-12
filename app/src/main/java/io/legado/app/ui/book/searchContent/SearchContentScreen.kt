package io.legado.app.ui.book.searchContent

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolGlyphButton

/**
 * 落文 · 书内全文搜索（Compose 自绘壳）。
 *
 * 承接书内全文搜索宿主：搜索框 + 范围 / 替换 / 正则开关 +
 * 命中清单（章节名命中 / 正文命中分列，各带条数）+ 计数栏 + 顶 / 底快速滚动 + 停止任务浮钮。
 * 状态分档：空闲历史面板 / 检索中 / 有命中 / 空结果 / 失败重试；条目点击回传阅读页；
 * 高亮只按真实命中偏移描色，不拼 HTML、不二次回找下标，不允许空白崩屏。
 */
@Composable
fun SearchContentScreen(
    query: String,
    results: List<SearchResult>,
    countText: String,
    loading: Boolean,
    stopVisible: Boolean,
    status: SearchContentStatus,
    message: String,
    history: List<String>,
    scope: ContentSearchScope,
    replaceEnabled: Boolean,
    regexEnabled: Boolean,
    currentChapterIndex: Int,
    onBack: () -> Unit,
    onSubmitQuery: (String) -> Unit,
    onStop: () -> Unit,
    onSetReplace: (Boolean) -> Unit,
    onSetRegex: (Boolean) -> Unit,
    onSelectScope: (ContentSearchScope) -> Unit,
    onOpenResult: (SearchResult, Int) -> Unit,
    onPickHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onRetry: () -> Unit,
    onScrollToTop: () -> Unit,
    onScrollToBottom: () -> Unit,
    listState: LazyListState,
) {
    val context = LocalContext.current
    var field by remember { mutableStateOf(query) }
    LaunchedEffect(query) { if (query != field) field = query }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage),
    ) {
        Column(Modifier.fillMaxSize()) {
            SearchTopBar(
                query = field,
                onQueryChange = { field = it },
                onSubmit = { onSubmitQuery(field.trim()) },
                onBack = onBack,
            )
            ScopeRow(
                scope = scope,
                replaceEnabled = replaceEnabled,
                regexEnabled = regexEnabled,
                onSelectScope = onSelectScope,
                onSetReplace = onSetReplace,
                onSetRegex = onSetRegex,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(if (loading) ComponentTokens.textAccent else ComponentTokens.colorDivider),
            )
            when (status) {
                SearchContentStatus.IDLE -> {
                    if (history.isNotEmpty()) {
                        HistoryPanel(history = history, onPick = onPickHistory, onClear = onClearHistory)
                    } else {
                        InkEmptyState(message = "", modifier = Modifier.fillMaxWidth())
                    }
                }

                SearchContentStatus.EMPTY -> {
                    InkEmptyState(message = message, modifier = Modifier.fillMaxWidth())
                }

                SearchContentStatus.FAILED -> {
                    InkEmptyState(
                        message = message,
                        modifier = Modifier.fillMaxWidth(),
                        offline = true,
                        actionLabel = context.getString(R.string.retry),
                        onAction = onRetry,
                    )
                }

                SearchContentStatus.LOADING, SearchContentStatus.DONE -> {
                    ResultList(
                        results = results,
                        currentChapterIndex = currentChapterIndex,
                        listState = listState,
                        onOpenResult = onOpenResult,
                    )
                }
            }
            BottomBar(
                countText = countText,
                onScrollToTop = onScrollToTop,
                onScrollToBottom = onScrollToBottom,
            )
        }
        if (stopVisible) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .size(48.dp)
                    .clip(RoundedCornerShape(ComponentTokens.chipRadius))
                    .background(ComponentTokens.bgSurface)
                    .clickable(onClick = onStop),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.text.BasicText(
                    text = context.getString(R.string.stop),
                    style = TextStyle(
                        color = ComponentTokens.textAccent,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.SansSerif,
                    ),
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.ResultList(
    results: List<SearchResult>,
    currentChapterIndex: Int,
    listState: LazyListState,
    onOpenResult: (SearchResult, Int) -> Unit,
) {
    // 消息承接行（空结果 / 锚点不可用等提示）不参与分组；章节名命中与正文命中各列一组。
    val titleRows = results.withIndex()
        .filter { it.value.query.isNotBlank() && it.value.isTitleHit }
        .map { Entry(it.index, it.value) }
    val bodyRows = results.withIndex()
        .filter { it.value.query.isNotBlank() && !it.value.isTitleHit }
        .map { Entry(it.index, it.value) }
    val messageRows = results.filter { it.query.isBlank() }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
    ) {
        if (titleRows.isNotEmpty()) {
            item { SectionHeader("章节名命中", titleRows.size) }
            items(titleRows, key = { entry ->
                "${entry.result.chapterIndex}|${entry.result.queryIndexInChapter}|${entry.index}"
            }) { entry ->
                ResultRow(
                    result = entry.result,
                    isCurrentChapter = entry.result.chapterIndex == currentChapterIndex,
                    onClick = { onOpenResult(entry.result, entry.index) },
                )
            }
        }
        if (bodyRows.isNotEmpty()) {
            item { SectionHeader("正文命中", bodyRows.size) }
            items(bodyRows, key = { entry ->
                "${entry.result.chapterIndex}|${entry.result.queryIndexInChapter}|${entry.index}"
            }) { entry ->
                ResultRow(
                    result = entry.result,
                    isCurrentChapter = entry.result.chapterIndex == currentChapterIndex,
                    onClick = { onOpenResult(entry.result, entry.index) },
                )
            }
        }
        if (messageRows.isNotEmpty()) {
            items(messageRows) { result ->
                MessageRow(result.resultText)
            }
        }
    }
}

private data class Entry(val index: Int, val result: SearchResult)

@Composable
private fun SectionHeader(label: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
        Spacer(Modifier.weight(1f))
        androidx.compose.foundation.text.BasicText(
            text = "$count 条",
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = 11.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
    }
}

@Composable
private fun MessageRow(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
    ) {
        androidx.compose.foundation.text.BasicText(
            text = text,
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}

@Composable
private fun HistoryPanel(
    history: List<String>,
    onPick: (String) -> Unit,
    onClear: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(ComponentTokens.spaceSm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.foundation.text.BasicText(
                text = "最近查询",
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.SansSerif,
                ),
            )
            Spacer(Modifier.weight(1f))
            androidx.compose.foundation.text.BasicText(
                text = "清空",
                modifier = Modifier.clickable(onClick = onClear),
                style = TextStyle(
                    color = ComponentTokens.textAccent,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.SansSerif,
                ),
            )
        }
        Spacer(Modifier.height(ComponentTokens.spaceXs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
            verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
        ) {
            history.forEach { word ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(ComponentTokens.chipRadius))
                        .background(ComponentTokens.bgSurface)
                        .clickable { onPick(word) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    androidx.compose.foundation.text.BasicText(
                        text = word,
                        style = TextStyle(
                            color = ComponentTokens.textPrimary,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolGlyphButton(label = "←", contentDescription = "back", onClick = onBack)
        Spacer(Modifier.width(4.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = FontFamily.Serif,
            ),
            cursorBrush = SolidColor(ComponentTokens.textAccent),
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                .background(ComponentTokens.bgSurface)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    androidx.compose.foundation.text.BasicText(
                        text = context.getString(R.string.search),
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 15.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                }
                inner()
            },
        )
        Spacer(Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onSubmit,
                ),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.text.BasicText(
                text = "搜",
                style = TextStyle(
                    color = ComponentTokens.textAccent,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.SansSerif,
                ),
            )
        }
    }
}

@Composable
private fun ScopeRow(
    scope: ContentSearchScope,
    replaceEnabled: Boolean,
    regexEnabled: Boolean,
    onSelectScope: (ContentSearchScope) -> Unit,
    onSetReplace: (Boolean) -> Unit,
    onSetRegex: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ScopeChip(label = context.getString(R.string.content_search_scope_all),
            selected = scope == ContentSearchScope.ALL,
            onClick = { onSelectScope(ContentSearchScope.ALL) })
        ScopeChip(label = context.getString(R.string.content_search_scope_down),
            selected = scope == ContentSearchScope.DOWN,
            onClick = { onSelectScope(ContentSearchScope.DOWN) })
        ScopeChip(label = context.getString(R.string.content_search_scope_up),
            selected = scope == ContentSearchScope.UP,
            onClick = { onSelectScope(ContentSearchScope.UP) })
        ScopeChip(label = context.getString(R.string.replace),
            selected = replaceEnabled,
            onClick = { onSetReplace(!replaceEnabled) })
        ScopeChip(label = context.getString(R.string.regex),
            selected = regexEnabled,
            onClick = { onSetRegex(!regexEnabled) })
    }
}

@Composable
private fun ScopeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.chipRadius))
            .background(if (selected) ComponentTokens.colorGlow else ComponentTokens.bgSurface)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
    ) {
        androidx.compose.foundation.text.BasicText(
            text = label,
            style = TextStyle(
                color = if (selected) ComponentTokens.textAccent else ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
    }
}

@Composable
private fun ResultRow(
    result: SearchResult,
    isCurrentChapter: Boolean,
    onClick: () -> Unit,
) {
    val annotated = buildResultAnnotated(result, isCurrentChapter)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        androidx.compose.foundation.text.BasicText(text = annotated)
    }
}

private fun buildResultAnnotated(result: SearchResult, isCurrentChapter: Boolean): AnnotatedString =
    buildAnnotatedString {
        if (result.chapterTitle.isNotEmpty()) {
            // 章节名命中时，书名行也按真实偏移描出命中段；正文命中时书名行整体次级色。
            val titleRange = if (result.isTitleHit) titleHighlightRange(result) else null
            appendHighlighted(
                text = result.chapterTitle,
                range = titleRange,
                baseColor = ComponentTokens.textSecondary,
                hitColor = ComponentTokens.textAccent,
                fontSize = 12.sp,
                fontFamily = FontFamily.SansSerif,
                bold = isCurrentChapter,
            )
            append("\n")
        }
        if (result.query.isBlank()) {
            withStyle(
                SpanStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Serif,
                ),
            ) {
                append(result.resultText)
            }
        } else {
            appendHighlighted(
                text = result.resultText,
                range = result.highlightRange,
                baseColor = ComponentTokens.textPrimary,
                hitColor = ComponentTokens.textAccent,
                fontSize = 13.sp,
                fontFamily = FontFamily.Serif,
                bold = isCurrentChapter,
            )
        }
    }

/** 章节名命中在书名行内的偏移区间；越界回落 null，不回查下标。 */
private fun titleHighlightRange(result: SearchResult): IntRange? {
    val start = result.queryIndexInChapter
    val length = result.queryMatchLength.takeIf { it > 0 } ?: result.query.length
    if (start < 0 || length <= 0) return null
    val end = (start + length).coerceAtMost(result.chapterTitle.length)
    if (end <= start) return null
    return start until end
}

private fun AnnotatedString.Builder.appendHighlighted(
    text: String,
    range: IntRange?,
    baseColor: Color,
    hitColor: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontFamily: FontFamily,
    bold: Boolean,
) {
    val baseStyle = SpanStyle(
        color = baseColor,
        fontSize = fontSize,
        fontFamily = fontFamily,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
    )
    val hitStyle = SpanStyle(
        color = hitColor,
        fontSize = fontSize,
        fontFamily = fontFamily,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
    )
    if (range == null || range.first < 0 || range.last >= text.length) {
        withStyle(baseStyle) { append(text) }
        return
    }
    val hitStart = range.first
    val hitEnd = range.last + 1
    if (hitStart > 0) withStyle(baseStyle) { append(text.substring(0, hitStart)) }
    withStyle(hitStyle) { append(text.substring(hitStart, hitEnd)) }
    if (hitEnd < text.length) withStyle(baseStyle) { append(text.substring(hitEnd)) }
}

@Composable
private fun BottomBar(
    countText: String,
    onScrollToTop: () -> Unit,
    onScrollToBottom: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .background(ComponentTokens.bgSurface)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = countText,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Serif,
            ),
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(36.dp)
                .clickable(onClick = onScrollToTop),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.text.BasicText(
                text = "↑",
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 16.sp),
            )
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clickable(onClick = onScrollToBottom),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.text.BasicText(
                text = "↓",
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 16.sp),
            )
        }
    }
}
