package io.legado.app.ui.main.search

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts

/**
 * 落文 · 搜索结果列表（切片-13：纯文本列表，不配图；命中片段朱砂高亮）
 *
 * - 条目：书名（高亮）+ 作者 / 正文片段副行；条目间云灰细线分隔。
 * - 入场 stagger 渐显；墨触无 ripple；[blocking] 时（加载 / 离线 / 失败）不响应点击。
 * - 滚动到底触发 [onLoadMore]；底部脚注区分在途 / 失败可重试 / 已收口三态。
 * - 结果为空时内部兜底引导文案，不允许空白态。
 */
@Composable
fun SearchResultList(
    results: List<SearchResultItem>,
    query: String,
    blocking: Boolean,
    onItemClick: (SearchResultItem) -> Unit,
    modifier: Modifier = Modifier,
    paging: SearchPagingState = SearchPagingState.Idle,
    hasMore: Boolean = true,
    onLoadMore: () -> Unit = {},
    onRetryLoadMore: () -> Unit = {},
    // 长按条目打开换源半屏（与书架长按同一块 SourceCompareSheet）；阻塞态不响应。
    onOpenCompare: (SearchResultItem) -> Unit = {},
    // 快照 / 预览缝：false 时条目跳过 stagger 浮入，首帧即落定；现役宿主默认 true。
    revealEnabled: Boolean = true,
    // 大字体档覆盖缝：null 时按系统字体缩放 `LocalDensity.fontScale >= 2.0f` 落 72dp / 18sp 档；
    // 快照传 true 直接拍大字体档帧，避免依赖设备字体缩放配置。
    largeFont: Boolean? = null,
) {
    if (results.isEmpty()) {
        SearchListFallback(modifier = modifier)
        return
    }

    val large = largeFont ?: (LocalDensity.current.fontScale >= 2.0f)

    val listState = rememberLazyListState()

    // 到底监听：末条内容条目贴底即上报一次；是否真发请求由 ViewModel 守卫
    // （canLoadMore + 去抖 + 在途并发保护），此处连发不会穿透成重复请求。
    // 脚注条目不计入内容条数，短列表首屏可见脚注时不误预取第二页（D1-R5）。
    LaunchedEffect(listState, paging, hasMore) {
        snapshotFlow { listState.layoutInfo }
            .collect { info ->
                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                if (SearchPagingPolicy.bottomReached(info.totalItemsCount, lastVisible, footerCount = 1)) {
                    onLoadMore()
                }
            }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SearchTokens.ROW_GAP),
    ) {
        itemsIndexed(results, key = { _, item -> item.id }) { index, item ->
            val reveal = rememberSearchRevealState(index, enabled = revealEnabled)
            SearchResultRow(
                item = item,
                query = query,
                blocking = blocking,
                large = large,
                onClick = { onItemClick(item) },
                onOpenCompare = { onOpenCompare(item) },
                modifier = Modifier.searchRevealLayer(reveal),
            )
        }
        item(key = "paging-footer") {
            PagingFooter(
                paging = paging,
                onRetry = onRetryLoadMore,
            )
        }
    }
}

@Composable
private fun SearchResultRow(
    item: SearchResultItem,
    query: String,
    blocking: Boolean,
    large: Boolean,
    onClick: () -> Unit,
    onOpenCompare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val annotatedTitle = remember(item.title, query) { highlightedTitle(item.title, query) }
    val annotatedSecondary = remember(item.author, item.snippet, query) {
        annotatedSecondaryLine(item.author, item.snippet, query)
    }
    val titleSegments = remember(item.title, query) { SearchHighlight.split(item.title, query) }
    var titleLayout: TextLayoutResult? by remember { mutableStateOf(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            // 结果条高下限：1x 档 56dp（规格 U8）；2.0x 档 72dp（规格 R-V-247），按字体缩放因子分档。
            .heightIn(
                min = if (large) {
                    SearchTokens.RESULT_ROW_MIN_HEIGHT_LARGE
                } else {
                    SearchTokens.RESULT_ROW_MIN_HEIGHT
                },
            )
            .searchInkClickable(enabled = !blocking, onClick = onClick)
            // B-11：读屏名称合并书名 / 作者 / 回源书源，角色按钮；不单独念徽记副本。
            .semantics {
                contentDescription = listOf(item.title, item.author, item.originName)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                role = Role.Button
            }
            // 长按打开换源半屏；阻塞态（加载 / 离线 / 失败）不响应，与点按同一禁用口径。
            .pointerInput(item.id, blocking) {
                detectTapGestures(onLongPress = { if (!blocking) onOpenCompare() })
            }
            .padding(vertical = 10.dp, horizontal = SearchTokens.PAGE_PADDING),
    ) {
        androidx.compose.foundation.text.BasicText(
            text = annotatedTitle,
            style = androidx.compose.ui.text.TextStyle(
                color = SearchTokens.TEXT_PRIMARY,
                fontFamily = InkFonts.composeTitleFamily,
                // 结果标题：1x 档 text14；2.0x 档同步抬到 18sp（规格 R-V-248 字阶全档同步放大）。
                fontSize = if (large) {
                    SearchTokens.RESULT_TITLE_FONT_SIZE_SP_LARGE.sp
                } else {
                    SearchTokens.RESULT_TITLE_FONT_SIZE_SP.sp
                },
            ),
            onTextLayout = { titleLayout = it },
            // 命中段暖金 30% 底 + 4dp 圆角：SpanStyle 不支持片段级圆角裁切，
            // 这里按文本布局测量逐段 drawBehind 画圆角底（规格 R-V-1473，圆角 tagRadius 4dp）。
            modifier = Modifier.drawBehind {
                val layout = titleLayout ?: return@drawBehind
                var cursor = 0
                titleSegments.forEach { seg ->
                    val start = cursor
                    val end = start + seg.text.length
                    cursor = end
                    if (!seg.highlighted || seg.text.isEmpty()) return@forEach
                    val bounds = (start until end).map { layout.getBoundingBox(it) }
                    val rect = Rect(
                        left = bounds.minOf { it.left },
                        top = bounds.minOf { it.top },
                        right = bounds.maxOf { it.right },
                        bottom = bounds.maxOf { it.bottom },
                    )
                    drawRoundRect(
                        color = SearchTokens.COLOR_GLOW,
                        topLeft = rect.topLeft,
                        size = rect.size,
                        cornerRadius = CornerRadius(4.dp.toPx()),
                    )
                }
            },
        )

        val author = item.author.trim()
        val snippet = item.snippet.trim()
        val origin = item.originName.trim()
        if (author.isNotEmpty() || snippet.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            androidx.compose.foundation.text.BasicText(
                text = annotatedSecondary,
                style = androidx.compose.ui.text.TextStyle(
                    color = SearchTokens.TEXT_SECONDARY,
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 12.sp,
                ),
                maxLines = 2,
            )
        }
        // B-7：回源书源徽记，副行下方窄字；多源结果可直接辨认出处，留空自隐。
        if (origin.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.text.BasicText(
                    text = origin,
                    style = androidx.compose.ui.text.TextStyle(
                        color = SearchTokens.TEXT_TERTIARY,
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 10.sp,
                    ),
                    maxLines = 1,
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        // 条目间云灰细线（自绘，不用 Material divider）。
        Canvas(Modifier.fillMaxWidth().height(SearchTokens.INPUT_BORDER_WIDTH)) {
            drawLine(
                color = SearchTokens.COLOR_DIVIDER,
                start = androidx.compose.ui.geometry.Offset(0f, 0f),
                end = androidx.compose.ui.geometry.Offset(size.width, 0f),
                strokeWidth = SearchTokens.INPUT_BORDER_WIDTH.toPx(),
            )
        }
    }
}

/**
 * 书名高亮：命中片段朱砂字（底色与 4dp 圆角由条目 `drawBehind` 按布局测量绘制，
 * 规格 U8：底色 warmGold @30%、圆角 tagRadius 4dp），其余墨色；查询为空时整段墨色。
 */
private fun highlightedTitle(title: String, query: String): AnnotatedString =
    buildAnnotatedString {
        SearchHighlight.split(title, query).forEach { seg ->
            if (seg.highlighted) {
                withStyle(SpanStyle(color = SearchTokens.TEXT_ACCENT)) { append(seg.text) }
            } else {
                withStyle(SpanStyle(color = SearchTokens.TEXT_PRIMARY)) { append(seg.text) }
            }
        }
    }

/**
 * 副行（作者 · 正文片段）注解串：普通段茶褐，命中片段朱砂，分隔符云灰。
 *
 * 切片-13：匹配文字片段用朱砂高亮——正文片段里的命中句同样截出来着色，
 * 不只书名行高亮；查询为空时整段普通茶褐。分段口径复用 [SearchHighlight.split]，
 * 不自造匹配算法。
 */
private fun annotatedSecondaryLine(author: String, snippet: String, query: String): AnnotatedString =
    buildAnnotatedString {
        val parts = listOf(author.trim(), snippet.trim()).filter { it.isNotEmpty() }
        parts.forEachIndexed { index, part ->
            if (index > 0) {
                withStyle(SpanStyle(color = SearchTokens.TEXT_TERTIARY)) { append(" · ") }
            }
            SearchHighlight.split(part, query).forEach { seg ->
                val color = if (seg.highlighted) {
                    SearchTokens.TEXT_ACCENT
                } else {
                    SearchTokens.TEXT_SECONDARY
                }
                withStyle(SpanStyle(color = color)) { append(seg.text) }
            }
        }
    }

/** 列表底部分页脚注：在途 / 失败可重试 / 已收口三态可区分；空闲态不渲染。 */
@Composable
private fun PagingFooter(
    paging: SearchPagingState,
    onRetry: () -> Unit,
) {
    when (paging) {
        is SearchPagingState.LoadingMore -> PagingHintColumn(
            dots = true,
            text = SearchTokens.LOAD_MORE_HINT,
            color = SearchTokens.TEXT_SECONDARY,
        )

        is SearchPagingState.LoadMoreError -> PagingErrorColumn(
            message = paging.message.ifBlank { SearchTokens.ERROR_MESSAGE },
            onRetry = onRetry,
        )

        SearchPagingState.Ended -> PagingHintColumn(
            dots = false,
            text = SearchTokens.LOAD_MORE_END,
            color = SearchTokens.TEXT_TERTIARY,
        )

        SearchPagingState.Idle -> Unit
    }
}

/** 在途 / 收口脚注：可选三点加载 + 一行云灰或茶褐提示。 */
@Composable
private fun PagingHintColumn(dots: Boolean, text: String, color: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (dots) {
            SearchLoadingDots()
            Spacer(Modifier.height(8.dp))
        }
        androidx.compose.foundation.text.BasicText(
            text = text,
            style = androidx.compose.ui.text.TextStyle(
                color = color,
                fontFamily = InkFonts.composeFamily,
                fontSize = 12.sp,
            ),
        )
    }
}

/** 失败脚注：朱砂提示 + 可点重试；墨触无 ripple，颜色只取 token。 */
@Composable
private fun PagingErrorColumn(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = message,
            style = androidx.compose.ui.text.TextStyle(
                color = SearchTokens.TEXT_ACCENT,
                fontFamily = InkFonts.composeFamily,
                fontSize = 12.sp,
            ),
        )
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .searchInkClickable(enabled = true, onClick = onRetry)
                .padding(horizontal = 18.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.text.BasicText(
                text = SearchTokens.RETRY_LABEL,
                style = androidx.compose.ui.text.TextStyle(
                    color = SearchTokens.TEXT_ACCENT,
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                ),
            )
        }
    }
}

/** 列表空兜底：非空白引导文案（正常无结果态由整页 Empty 接管，这里只防数据穿空）。 */
@Composable
private fun SearchListFallback(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp, horizontal = SearchTokens.PAGE_PADDING),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = SearchTokens.HINT_GUIDE,
            style = androidx.compose.ui.text.TextStyle(
                color = SearchTokens.TEXT_TERTIARY,
                fontFamily = InkFonts.composeFamily,
                fontSize = 13.sp,
            ),
        )
    }
}
