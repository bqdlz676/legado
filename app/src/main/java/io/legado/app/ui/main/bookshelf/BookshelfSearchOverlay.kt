// 书架下拉搜索浮层：面板、输入行、结果挂载与清除叉；
// 从 BookshelfScreen.kt 机械拆出，纯搬移未改行为。
package io.legado.app.ui.main.bookshelf

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.main.bookshelf.search.SearchOverlayParams
import io.legado.app.ui.main.search.SearchPageBody
import io.legado.app.ui.main.search.SearchResultItem
import io.legado.app.ui.main.search.SearchTokens
import io.legado.app.ui.main.search.SearchUiState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import io.legado.app.help.voice.AndroidVoiceSearchAdapter
import io.legado.app.utils.toastOnUi
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime

/**
 * D25 · 书架页下拉搜索浮层（F-13）。
 *
 * 触发点：页眉放大镜；收起手势：点遮罩 / 面板下滑超阈值 / 选中结果。
 * 面板分区由 [ShelfSearch.bodyOf] 纯函数推导；历史 / 热门 / 联网结果 / 分页全部复用既有
 * 搜索栈单源（[SearchUiState] 与其 ViewModel），浮层不复制热门三元回落或翻页逻辑。
 * 结果列表自身是 LazyColumn，超面板高度可内部滚动到底并触发加载更多，不再设硬限高裁切。
 */
@Composable
internal fun ShelfSearchOverlay(
    body: ShelfSearch.OverlayBody,
    query: String,
    search: SearchUiState,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
    onPickHistory: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onClearQuery: () -> Unit,
    onOpenItem: (SearchResultItem) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    // 组词态上报：宿主据此推迟自动检索（拼音候选未上屏时不算用户意图）；默认空实现便于预览与旧调用。
    onCompositionChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // 下滑收起阈值：垂直拖拽位移超过 80dp 即关闭，未达阈值回弹（dragY 仅作阈值累计）。
    var dragY by remember { mutableStateOf(0f) }
    // 面板最大高度取外观参数单源的屏高比例；列表区在该高度内滚动，不再用固定 dp 限高裁切条目。
    //
    // 键盘避让：面板高度必须扣掉 IME 高度，否则键盘弹起时结果首条被压在键盘下、只能盲滑；
    // 同时留一个最小高度下限，避免小屏 + 大键盘把面板压成一条缝（下限内仍可滚动，不裁条目）。
    val density = LocalDensity.current
    val imeBottom = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
    val maxPanelHeight = minOf(
        screenHeightDp * SearchOverlayParams.MAX_HEIGHT_RATIO,
        (screenHeightDp - imeBottom)
            .coerceAtLeast(SearchOverlayParams.MIN_HEIGHT_DP.dp),
    )
    // 输入框自动聚焦：浮层一开即可打字，连贯「下拉 → 输入」两步（旧独立页的输入框默认聚焦口径）。
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    // 浮层离组合（点遮罩 / 下滑 / 返回键 / 选书）时清焦点并收键盘：不收会留一个不可见输入框继续吃 IME。
    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        // 半透明墨色遮罩：点按收起浮层。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ShelfTokens.bgOverlay)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onClose() })
                },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxPanelHeight)
                .clip(RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp))
                .background(ShelfTokens.bgSurface)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragY > 80.dp.toPx()) onClose()
                            dragY = 0f
                        },
                        onDragCancel = { dragY = 0f },
                        onVerticalDrag = { _, drag ->
                            dragY = (dragY + drag).coerceIn(0f, size.height.toFloat())
                        },
                    )
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                // 切片-13「居中一个输入框」：输入行按 [SearchTokens.INPUT_MAX_WIDTH_RATIO] 收窄并水平居中；
                // 清空叉随行内，仍贴输入框右侧。比例单源在 SearchTokens，此处不另造宽度。
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .fillMaxWidth(SearchTokens.INPUT_MAX_WIDTH_RATIO),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 用 TextFieldValue 而非 String：只有前者能拿到 composition 区间，从而判断「拼音/手写候选未上屏」。
                // 文本仍由宿主 query 单源持有，本地只暂存光标与组词区间；外部改词（点历史/跨页投词/清空）时同步回填。
                var fieldValue by remember {
                    mutableStateOf(TextFieldValue(query, TextRange(query.length)))
                }
                LaunchedEffect(query) {
                    if (fieldValue.text != query) {
                        fieldValue = TextFieldValue(query, TextRange(query.length.coerceIn(0, query.length)))
                    }
                }
                // 语音搜索接线：平台识别器经适配件接内核降级裁决；文本落回本输入框，
                // 浮层离组合销毁识别器，避免悬空持有宿主。
                val voiceContext = LocalContext.current
                val voiceAdapter = remember {
                    AndroidVoiceSearchAdapter(
                        onQueryText = { text ->
                            fieldValue = TextFieldValue(text, TextRange(text.length))
                            onQueryChange(text)
                        },
                        onOutcome = { outcome ->
                            if (outcome.degradedToText) {
                                voiceContext.toastOnUi(outcome.reason ?: outcome.textHint.orEmpty())
                            }
                        },
                    )
                }
                DisposableEffect(Unit) { onDispose { voiceAdapter.dispose() } }
                BasicTextField(
                    value = fieldValue,
                    onValueChange = { next ->
                        fieldValue = next
                        onCompositionChange(next.composition != null)
                        if (next.text != query) onQueryChange(next.text)
                    },
                    singleLine = true,
                    // 自动聚焦 + IME Search 键提交；输入停顿后另走 [SearchDebounce] 自动检索。
                    // 无障碍：输入框补文本替代，TalkBack 可播报「搜索书籍输入框」。
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .semantics { contentDescription = "搜索书籍输入框" },
                    textStyle = TextStyle(
                        color = ShelfTokens.textPrimary,
                        fontSize = 16.sp,
                        fontFamily = ShelfTokens.serifBody,
                    ),
                    cursorBrush = SolidColor(ShelfTokens.textAccent),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = ImeAction.Search,
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                        onSearch = { onSubmit() },
                    ),
                )
                // 语音入口：无图标资源，以「语音」文字钮陈列；权限 / 设备不可用走内核降级文本路径。
                OverlayVoiceButton(
                    onTap = { voiceAdapter.start(voiceContext, voiceAdapter.hasPermission(voiceContext)) },
                )
                if (query.isNotBlank()) {
                    // 清空走既有搜索栈 ClearQuery 归约：复位关键词与分页态，回到空闲面板。
                    OverlayClearButton(onClear = onClearQuery)
                }
            }
            // 6dp：输入行与结果计数行之间的行内微距，面板通高已被 60% 屏高约束，块间距统一 8dp 会让首条结果被挤下去。
            Spacer(Modifier.height(6.dp))
            BasicText(
                // 引导 / 计数行随收窄后的输入框同宽居中，避免小字贴左缘与框错位。
                modifier = Modifier.align(Alignment.CenterHorizontally),
                text = if (body == ShelfSearch.OverlayBody.RESULTS) {
                    "在本地书卷与书源中匹配 ${search.visibleResults.size} 卷"
                } else {
                    SearchTokens.HINT_GUIDE
                },
                style = TextStyle(
                    color = ShelfTokens.textTertiaryReadable,
                    fontSize = 12.sp,
                    fontFamily = ShelfTokens.serifBody,
                ),
            )
            Spacer(Modifier.height(10.dp))
            Box(modifier = Modifier.weight(1f, fill = false)) {
                // 四档正文归 SearchPageBody 统一挂载：Ready（空闲/结果）/ Loading / Empty / Error；
                // 七分区行为规格仍由 ShelfSearch.bodyOf 与 ShelfOverlayBodyBehaviorTest 锁定。
                SearchPageBody(
                    state = search,
                    query = query,
                    onPickHistory = onPickHistory,
                    onRemoveHistory = onRemoveHistory,
                    onClearHistory = onClearHistory,
                    onOpenItem = onOpenItem,
                    onRetry = onRetry,
                    onLoadMore = onLoadMore,
                    onRetryLoadMore = onRetryLoadMore,
                    onOpenCompare = {},
                    // 空态出口键复用浮层 onClose：与返回键 / 遮罩收起同一条「关浮层 + 清关键词」链路。
                    onClose = onClose,
                )
            }
        }
    }
}

/** 浮层语音钮：「语音」文字槽位，墨触无 ripple；读屏描述「语音搜索」。 */
@Composable
private fun OverlayVoiceButton(onTap: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(28.dp)
            .semantics { contentDescription = "语音搜索" }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onTap() })
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = "语音",
            style = TextStyle(
                color = ShelfTokens.textTertiaryReadable,
                fontSize = 14.sp,
                fontFamily = ShelfTokens.serifBody,
            ),
        )
    }
}

/** 浮层清除叉：两笔斜线自绘，墨触无 ripple；图标型按钮补读屏描述「清空搜索词」。 */
@Composable
private fun OverlayClearButton(onClear: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(28.dp)
            .semantics { contentDescription = "清空搜索词" }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onClear() })
            },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(16.dp)) {
            val stroke = 1.3.dp.toPx()
            val pad = 4.dp.toPx()
            drawLine(
                color = ShelfTokens.textTertiaryReadable,
                start = androidx.compose.ui.geometry.Offset(pad, pad),
                end = androidx.compose.ui.geometry.Offset(size.width - pad, size.height - pad),
                strokeWidth = stroke,
            )
            drawLine(
                color = ShelfTokens.textTertiaryReadable,
                start = androidx.compose.ui.geometry.Offset(pad, size.height - pad),
                end = androidx.compose.ui.geometry.Offset(size.width - pad, pad),
                strokeWidth = stroke,
            )
        }
    }
}
