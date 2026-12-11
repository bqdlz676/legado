package io.legado.app.ui.book.searchContent

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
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
 * 对应旧 `SearchContentActivity` + `SearchContentAdapter`：搜索框 + 范围 / 替换 / 正则开关 +
 * 命中清单 + 计数栏 + 顶 / 底快速滚动 + 停止任务浮钮。条目点击回传阅读页；空结果 / 锚点
 * 不可用走提示行，不允许空白崩屏。
 */
@Composable
fun SearchContentScreen(
    query: String,
    results: List<SearchResult>,
    countText: String,
    loading: Boolean,
    stopVisible: Boolean,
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
            if (results.isEmpty() && !loading) {
                InkEmptyState(message = "", modifier = Modifier.fillMaxWidth())
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
                ) {
                    itemsIndexed(results, key = { index, item ->
                        "${item.chapterIndex}|${item.queryIndexInChapter}|$index"
                    }) { index, result ->
                        ResultRow(
                            result = result,
                            isCurrentChapter = result.chapterIndex == currentChapterIndex,
                            onClick = { onOpenResult(result, index) },
                        )
                    }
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
    val annotated = buildAnnotatedString {
        if (result.chapterTitle.isNotEmpty()) {
            withStyle(
                SpanStyle(
                    color = ComponentTokens.textAccent,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.SansSerif,
                ),
            ) {
                append(result.chapterTitle)
            }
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
            highlightSegments(result.resultText, result.query).forEach { (seg, hit) ->
                withStyle(
                    SpanStyle(
                        color = if (hit) ComponentTokens.textAccent else ComponentTokens.textPrimary,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = if (isCurrentChapter) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                ) {
                    append(seg)
                }
            }
        }
    }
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

private fun highlightSegments(text: String, query: String): List<Pair<String, Boolean>> {
    if (query.isBlank()) return listOf(text to false)
    val lowerText = text.lowercase()
    val needle = query.lowercase()
    val out = mutableListOf<Pair<String, Boolean>>()
    var cursor = 0
    while (cursor < text.length) {
        val hit = lowerText.indexOf(needle, cursor)
        if (hit < 0) {
            out += text.substring(cursor) to false
            break
        }
        if (hit > cursor) out += text.substring(cursor, hit) to false
        out += text.substring(hit, hit + needle.length) to true
        cursor = hit + needle.length
    }
    return out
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
