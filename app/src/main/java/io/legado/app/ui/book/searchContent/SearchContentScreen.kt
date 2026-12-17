package io.legado.app.ui.book.searchContent

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkDivider
import io.legado.app.ui.components.InkDividerVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkLoadingDots
import io.legado.app.ui.components.ToolGlyphButton
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter

/**
 * 落文 · 书内全文搜索（Compose 自绘壳）。
 *
 * 承接书内全文搜索宿主：搜索框 + 范围 / 替换 / 正则开关 +
 * 命中清单（章节名命中 / 正文命中分列，各带条数）+ 计数栏 + 顶 / 底快速滚动 + 停止任务浮钮。
 * 状态分档：空闲历史面板 / 检索中 / 有命中 / 空结果 / 失败重试；条目点击回传阅读页；
 * 高亮只按真实命中偏移描色，不拼 HTML、不二次回找下标，不允许空白崩屏。
 *
 * 外层视觉口径（R83）：宣纸底 [ComponentTokens.bgPage]；输入条走既有 ToolTextField 笔法，
 * 圆角 [ComponentTokens.buttonRadius]，聚焦暖金 1dp 描边（既有 tween 过渡），右侧清除 glyph；
 * 计数行云灰小字；页脚在途墨豆 [InkLoadingDots]；空态区分「未输入」与「无结果」两档；
 * 范围 / 开关选中态暖金细下划，与 R79 发现页同一语法。条目行内部序位 / 高亮档位一律归
 * [ResultRow] 既有契约，本件外层不改。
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

    // 页面入场 spring：复用仓内既有 rememberSpringEnter 先例（R79 发现页同口径），不另造补间体系。
    val enter = rememberSpringEnter(visible = true)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage)
            .springEnter(enter),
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
            // 顶栏发丝线：云灰细线静态承载；检索在途由中部墨豆与页脚墨豆承接，不再用顶部 2dp 色条。
            InkDivider(variant = InkDividerVariant.CLOUD_LINE)
            Box(Modifier.weight(1f)) {
                when (status) {
                    SearchContentStatus.IDLE -> {
                        if (history.isNotEmpty()) {
                            HistoryPanel(history = history, onPick = onPickHistory, onClear = onClearHistory)
                        } else {
                            // 未输入空态：无历史记录时的引导文案，与「搜过但零命中」的 EMPTY 档区分。
                            InkEmptyState(
                                message = "输入关键词，检索本章与全书",
                                modifier = Modifier.fillMaxWidth(),
                            )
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
                        if (loading && results.isEmpty()) {
                            LoadingBody()
                        } else {
                            ResultList(
                                results = results,
                                currentChapterIndex = currentChapterIndex,
                                listState = listState,
                                onOpenResult = onOpenResult,
                            )
                        }
                    }
                }
            }
            BottomBar(
                countText = countText,
                loading = loading,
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
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
        }
    }
}

/** 首屏在途占位：居中墨豆三点 + 云灰引导字，与页脚加载同一 [InkLoadingDots] 口径。 */
@Composable
private fun LoadingBody() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            InkLoadingDots()
            Spacer(Modifier.height(ComponentTokens.spaceSm))
            androidx.compose.foundation.text.BasicText(
                text = stringResource(R.string.loading),
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}

@Composable
private fun ResultList(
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
            .fillMaxSize()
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
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
        Spacer(Modifier.weight(1f))
        androidx.compose.foundation.text.BasicText(
            text = "$count 条",
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = 11.sp,
                fontFamily = InkFonts.composeSansFamily,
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
                fontFamily = InkFonts.composeFamily,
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
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
            Spacer(Modifier.weight(1f))
            androidx.compose.foundation.text.BasicText(
                text = "清空",
                modifier = Modifier.clickable(onClick = onClear),
                style = TextStyle(
                    color = ComponentTokens.textAccent,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeSansFamily,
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
                            fontFamily = InkFonts.composeFamily,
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
    var focused by remember { mutableStateOf(false) }
    // focus 描边过渡：既有 pressFadeTween 120ms 微过渡，描边透明度随焦点淡入淡出；不挂 Material ripple。
    val focusAlpha by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "searchContentFieldFocus",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = ComponentTokens.spaceSm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolGlyphButton(label = "←", contentDescription = "back", onClick = onBack)
        Spacer(Modifier.width(ComponentTokens.spaceXs))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            cursorBrush = SolidColor(ComponentTokens.textAccent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focused = it.isFocused }
                .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
                .background(ComponentTokens.bgSurface)
                .border(
                    width = ComponentTokens.borderWidth,
                    color = ComponentTokens.brandGold.copy(alpha = focusAlpha),
                    shape = RoundedCornerShape(ComponentTokens.buttonRadius),
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            decorationBox = { inner ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            androidx.compose.foundation.text.BasicText(
                                text = context.getString(R.string.search),
                                style = TextStyle(
                                    color = ComponentTokens.textTertiary,
                                    fontSize = 15.sp,
                                    fontFamily = InkFonts.composeFamily,
                                ),
                            )
                        }
                        inner()
                    }
                    if (query.isNotEmpty()) {
                        ClearGlyph(onClear = { onQueryChange("") })
                    }
                }
            },
        )
        Spacer(Modifier.width(ComponentTokens.spaceXs))
        // 提交钮：既有「搜」朱砂字钮保留，墨触无 ripple。
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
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
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
        }
    }
}

/** 清除叉：输入条右侧清除 glyph，两笔斜线自绘，墨触无 ripple。 */
@Composable
private fun ClearGlyph(onClear: () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClear,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(16.dp)) {
            val stroke = 1.3.dp.toPx()
            val pad = 4.dp.toPx()
            drawLine(
                color = ComponentTokens.textTertiary,
                start = Offset(pad, pad),
                end = Offset(size.width - pad, size.height - pad),
                strokeWidth = stroke,
            )
            drawLine(
                color = ComponentTokens.textTertiary,
                start = Offset(size.width - pad, pad),
                end = Offset(pad, size.height - pad),
                strokeWidth = stroke,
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
    // 选中语法与 R79 发现页分类条同一口径：主字色 + 随文案宽的 1.5dp 暖金细下划，不铺暖金大色块。
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.chipRadius))
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .height(40.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.foundation.text.BasicText(
                text = label,
                style = TextStyle(
                    color = if (selected) ComponentTokens.textPrimary else ComponentTokens.textSecondary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
            Spacer(Modifier.height(3.dp))
            Box(
                Modifier
                    .height(1.5.dp)
                    .fillMaxWidth()
                    .background(if (selected) ComponentTokens.brandGold else Color.Transparent),
            )
        }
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
                fontFamily = InkFonts.composeSansFamily,
                bold = isCurrentChapter,
            )
            append("\n")
        }
        if (result.query.isBlank()) {
            withStyle(
                SpanStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeFamily,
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
                fontFamily = InkFonts.composeFamily,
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
    loading: Boolean,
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
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.weight(1f),
        )
        // 页脚墨豆：检索在途三点暖金依次亮灭；收口 / 空态不挂。
        if (loading) {
            InkLoadingDots(modifier = Modifier.padding(end = ComponentTokens.spaceXs))
        }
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
