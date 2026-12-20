package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.compare.CompareOption
import io.legado.app.core.compare.CompareSelector
import io.legado.app.core.compare.ParallelAlignment
import io.legado.app.core.compare.ParallelEntry
import io.legado.app.core.compare.ParallelSegment
import io.legado.app.core.compare.CompareTokens
import io.legado.app.model.ReadBook
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.typo.typeface.TypographyTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 目录装载中兜底文案；段落装载中兜底文案。 */
private const val COMPARE_CATALOG_LOADING_COPY = "对照目录读取中…"
private const val COMPARE_SEGMENTS_LOADING_COPY = "对照段落读取中…"

/**
 * 对照双列阅读 overlay 宿主（Compose 并排面板）。
 *
 * 规格 :68–:70：左列原书墨色正文、右列对照书石青色正文，两侧各持独立列表状态，
 * 左翻左、右翻右互不串位；顶部横向滚动选择器切换右列对照书；右列异文句压朱砂 8%
 * 高亮，长按浮出异文气泡。
 *
 * 分层口径：目录 / 段落解析、异文判定、选择器命中、独立翻页决策全在 core 纯函数；
 * 本件只做组合态装配与渲染。资产缺件、无同章对照、段落为空均落明确兜底文案，不白屏不崩。
 *
 * @param sourceBook 当前原书标识；留空时回退 [ReadBook] 当前书名解析对照书目。
 */
@Composable
fun CompareOverlayHost(
    sourceBook: String = "",
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val loader = remember { ParallelAssetLoader(context) }
    // 目录 / 段落移到 IO 异步装载：组合期主线程不读 assets；Loading 期间出读取中兜底，
    // 读取失败由 loader 收敛为空表，回落既有「本章无可对照 / 暂无正文」空态，不白屏不崩。
    var catalogLoading by remember { mutableStateOf(true) }
    var catalog by remember { mutableStateOf<List<ParallelEntry>>(emptyList()) }
    LaunchedEffect(Unit) {
        catalog = withContext(Dispatchers.IO) { loader.loadCatalog() }
        catalogLoading = false
    }
    val resolvedSource = sourceBook.ifBlank { ReadBook.book?.name.orEmpty() }
    val options = remember(catalog, resolvedSource) {
        CompareSelector.options(catalog, resolvedSource)
    }

    var selectedId by remember(options) { mutableStateOf(options.firstOrNull()?.id) }
    LaunchedEffect(options) {
        if (options.none { it.id == selectedId }) {
            selectedId = options.firstOrNull()?.id
        }
    }
    val selected = options.firstOrNull { it.id == selectedId }

    var segmentsLoading by remember(selected?.id) { mutableStateOf(false) }
    var segments by remember(selected?.id) { mutableStateOf<List<ParallelSegment>>(emptyList()) }
    LaunchedEffect(selected?.id) {
        val current = selected
        if (current == null) {
            segments = emptyList()
            segmentsLoading = false
            return@LaunchedEffect
        }
        segmentsLoading = true
        segments = withContext(Dispatchers.IO) { loader.loadSegments(current.id) }
        segmentsLoading = false
    }

    // 两侧各持独立列表状态：滚动位置互不相干；翻页夹取决策见 core CompareScrollState。
    val leftListState = rememberLazyListState()
    val rightListState = rememberLazyListState()

    var bubble by remember { mutableStateOf<String?>(null) }

    val inkColor = Color(CompareTokens.SOURCE_INK_COLOR)
    val stoneColor = Color(CompareTokens.COMPARE_STONE_BLUE_COLOR)
    val highlightColor = Color(CompareTokens.DIVERGENCE_HIGHLIGHT_COLOR)
        .copy(alpha = CompareTokens.DIVERGENCE_HIGHLIGHT_ALPHA)

    Column(modifier = modifier.fillMaxWidth()) {
        CompareSelectorRow(
            options = options,
            selectedId = selected?.id,
            onSelect = { id ->
                selectedId = id
                bubble = null
            },
        )

        when {
            catalogLoading -> CompareFallback(COMPARE_CATALOG_LOADING_COPY)
            options.isEmpty() -> CompareFallback(CompareTokens.NO_COMPARE_COPY)
            segmentsLoading -> CompareFallback(COMPARE_SEGMENTS_LOADING_COPY)
            segments.isEmpty() -> CompareFallback(CompareTokens.EMPTY_CHAPTER_COPY)
            else -> Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CompareColumn(
                    listState = leftListState,
                    segments = segments,
                    textColor = inkColor,
                    highlightColor = highlightColor,
                    isRightColumn = false,
                    onLongPress = null,
                )
                CompareColumn(
                    listState = rightListState,
                    segments = segments,
                    textColor = stoneColor,
                    highlightColor = highlightColor,
                    isRightColumn = true,
                    onLongPress = { seg ->
                        bubble = ParallelAlignment.annotation(
                            selected?.compareBook.orEmpty(),
                            seg.compareText,
                        )
                    },
                )
            }
        }

        bubble?.let { note -> CompareBubble(note) }
    }
}

/** 顶部横向滚动对照书选择器：当前章可对照书名横排，点选切换右列。 */
@Composable
private fun CompareSelectorRow(
    options: List<CompareOption>,
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = CompareTokens.SELECTOR_TITLE,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = ComponentTokens.fontSize13,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            ),
        )
        options.forEach { option ->
            CompareChip(
                title = option.title,
                selected = option.id == selectedId,
                onClick = { onSelect(option.id) },
            )
        }
    }
}

/** 选择器单条书目钮：选中态暖金描边，未选次级墨调。 */
@Composable
private fun CompareChip(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .background(
                if (selected) ComponentTokens.brandGold.copy(alpha = 0.16f)
                else ComponentTokens.bgSurface,
                RoundedCornerShape(14.dp),
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = if (selected) ComponentTokens.brandGoldDeep else ComponentTokens.textSecondary,
                fontSize = ComponentTokens.fontSize13,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            ),
        )
    }
}

/** 单列正文槽位：左列底本墨色，右列对照石青；仅右列异文句上高亮并挂长按气泡。 */
@Composable
private fun RowScope.CompareColumn(
    listState: LazyListState,
    segments: List<ParallelSegment>,
    textColor: Color,
    highlightColor: Color,
    isRightColumn: Boolean,
    onLongPress: ((ParallelSegment) -> Unit)?,
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().weight(1f),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(segments) { segment ->
            val highlighted = isRightColumn && segment.divergent
            val background = if (highlighted) highlightColor else Color.Transparent
            val longClick: (() -> Unit)? = if (highlighted && onLongPress != null) {
                { onLongPress.invoke(segment) }
            } else {
                null
            }
            BasicText(
                text = if (isRightColumn) segment.compareText else segment.sourceText,
                style = TextStyle(
                    color = textColor,
                    fontSize = ComponentTokens.fontSize15,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(background, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                        onLongClick = longClick,
                    ),
            )
        }
    }
}

/** 兜底态文案：无对照 / 空章时居中次级墨色，不白屏。 */
@Composable
private fun CompareFallback(copy: String) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = copy,
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = ComponentTokens.fontSize14,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            ),
        )
    }
}

/** 异文气泡：小字浮层，文案由 core 纯函数按对照书名 + 异文原句拼装。 */
@Composable
private fun CompareBubble(note: String) {
    if (note.isBlank()) return
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .background(ComponentTokens.bgSurface, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        BasicText(
            text = note,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = ComponentTokens.fontSize12,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            ),
        )
    }
}
