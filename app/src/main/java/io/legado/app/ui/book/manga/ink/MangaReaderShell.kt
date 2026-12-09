package io.legado.app.ui.book.manga.ink

import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkIconButton
import io.legado.app.ui.book.read.ink.InkTokens

/**
 * 落文 · 漫画阅读 Compose 新壳（界面层；阅读链路原样保留在 recyclerview / model 包）。
 *
 * 图层自底向上：
 *  1. [AndroidView] 挂载既有引擎根视图（WebtoonFrame → WebtoonRecyclerView），
 *     图片分页 / 缩放 / 横排 / 预加载 / 长按存图全部沿用旧引擎，本层不重写；
 *  2. 兜底画面（章节为空 / 图片失败 / 离线）盖在引擎之上；
 *  3. 顶部书名 · 章节浮层（墨色半透明 + 暖金细线）；
 *  4. 底部页码文案 + 1.5dp 暖金细线进度条；
 *  5. 磨砂目录侧滑面板。
 *
 * 手势铁律：壳层不在引擎视图上叠 tap / drag 检测器——翻页、双击缩放、长按全部由引擎
 * WebtoonFrame / WebtoonRecyclerView 消费；中间点按开合浮层由宿主把
 * `frame.onTouchMiddle` 接到 [MangaShellActions.onToggleMenu]，避免壳层抢滑动 / 缩放手势。
 *
 * @param engineView 宿主创建的引擎根视图（WebtoonFrame），原样挂入，不由本层实例化。
 * @param state 可读状态快照（书名 / 章名 / 页码文案 / 进度 / 兜底分支 / 面板开关行）。
 * @param actions 壳 ↔ 宿主动作桥。
 */
@Composable
fun MangaReaderShell(
    engineView: View,
    state: MangaUiState,
    actions: MangaShellActions,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(InkTokens.BG_PAGE),
    ) {
        // 1) 既有图片分页 / 缩放引擎（底层，逻辑不动）
        AndroidView(
            factory = { engineView },
            modifier = Modifier.fillMaxSize(),
        )

        // 2) 兜底画面：三边界之一成立时压过引擎；正常阅读态不组合。
        if (state.fallback != MangaFallbackKind.NONE) {
            MangaFallbackPanel(
                kind = state.fallback,
                message = state.fallbackMessage,
                retryable = state.fallbackRetryable,
                onRetry = actions::onRetry,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 首屏章节加载等待面：仅在非兜底态 loading 时显示，避免引擎空画布白屏。
        if (state.loading && state.fallback == MangaFallbackKind.NONE) {
            LoadingWash()
        }

        // 3) 顶部浮层：书名 + 当前章节名，墨色半透明底，底部一条暖金细线。
        TopOverlay(
            bookName = state.bookName,
            chapterTitle = state.chapterTitle,
            visible = state.overlayVisible || state.bookName.isNotBlank(),
            downloadRunning = state.downloadRunning,
            onCatalog = actions::onOpenCatalog,
            onCancelDownload = actions::onCancelDownload,
        )

        // 4) 底部浮层：页码 / 章节 / 总进度文案 + 1.5dp 金线进度条；收起态只留金线。
        BottomOverlay(
            infoLabel = state.infoLabel,
            progress = state.progress,
            expanded = state.overlayVisible,
            onSeek = actions::onSeek,
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        // 5) 磨砂目录侧滑面板（遮罩 + 弹簧侧滑）。
        MangaCatalogPanel(
            visible = state.overlayVisible,
            state = state,
            actions = actions,
        )

        // 6) 章节多选批量离线缓存面板；盖在目录面板之上，开合由宿主独立控制。
        MangaDownloadPanel(
            visible = state.downloadPanelVisible,
            state = state,
            onDownload = actions::onDownloadChapters,
            onCancelDownload = actions::onCancelDownload,
            onDismiss = actions::onDismissDownloadPanel,
        )
    }
}

/**
 * 顶部书名浮层：墨色半透明绢面 + 暖金 1.5dp 底线；右侧一枚「目录」墨触入口。
 * 收起时副行（章节名）隐去，只留书名，避免长期遮挡画面。
 * [downloadRunning] 为 true 时目录旁补一枚朱砂细线「取消」入口，仅本书批量缓存在途时出现。
 */
@Composable
private fun TopOverlay(
    bookName: String,
    chapterTitle: String,
    visible: Boolean,
    downloadRunning: Boolean,
    onCatalog: () -> Unit,
    onCancelDownload: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(InkTokens.DURATION_MASK)),
        exit = fadeOut(animationSpec = androidx.compose.animation.core.tween(InkTokens.DURATION_MASK)),
    ) {
        Column(
            modifier = Modifier
                .statusBarsPadding()
                .fillMaxWidth()
                .background(InkTokens.TEXT_PRIMARY.copy(alpha = 0.62f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        text = bookName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = InkFonts.composeTitleFamily,
                            fontSize = 15.sp,
                            color = InkTokens.BG_PAGE,
                        ),
                    )
                    if (chapterTitle.isNotBlank()) {
                        BasicText(
                            text = chapterTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = InkFonts.composeFamily,
                                fontSize = 12.sp,
                                color = InkTokens.BRAND_GOLD,
                            ),
                        )
                    }
                }
                InkIconButton(onClick = onCatalog) {
                    BasicText(
                        text = "目录",
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 13.sp,
                            color = InkTokens.BG_PAGE,
                        ),
                    )
                }
                // 本书批量缓存在途才露出；朱砂细线禁用图标 + 明示文字，不用 Material 组件。
                if (downloadRunning) {
                    InkIconButton(
                        onClick = onCancelDownload,
                        modifier = Modifier.padding(start = 8.dp),
                    ) {
                        CancelGlyph()
                        BasicText(
                            text = "取消",
                            style = TextStyle(
                                fontFamily = InkFonts.composeFamily,
                                fontSize = 13.sp,
                                color = InkTokens.TEXT_ACCENT,
                            ),
                        )
                    }
                }
            }
            // 暖金细线描边：1.5dp，贴浮层底边。
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.5.dp)
                    .background(InkTokens.BRAND_GOLD.copy(alpha = 0.7f)),
            )
        }
    }
}

/**
 * 底部浮层：展开时左侧页码文案、右侧进度金线；收起态退成一条 1.5dp 暖金细线压在底部。
 * 进度线非圆角粗条：Canvas 画 1.5dp 直线，已读段古铜加深，朱砂点浮线上。
 */
@Composable
private fun BottomOverlay(
    infoLabel: String,
    progress: Float,
    expanded: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clamped = progress.coerceIn(0f, 1f)
    var trackWidth by remember { mutableStateOf(1f) }

    Column(modifier = modifier.fillMaxWidth()) {
        AnimatedVisibility(visible = expanded) {
            Row(
                modifier = Modifier
                    .navigationBarsPadding()
                    .fillMaxWidth()
                    .background(InkTokens.BG_SURFACE.copy(alpha = 0.92f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    text = infoLabel,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 12.sp,
                        color = InkTokens.TEXT_SECONDARY,
                    ),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .background(InkTokens.BG_SURFACE.copy(alpha = if (expanded) 0.92f else 0f))
                .pointerInput(expanded) {
                    detectTapGestures { offset ->
                        val fraction = if (trackWidth > 0f) {
                            (offset.x / trackWidth).coerceIn(0f, 1f)
                        } else 0f
                        onSeek(fraction)
                    }
                },
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                trackWidth = size.width
                val cy = size.height / 2f
                val lineH = 1.5.dp.toPx()
                // 蚕丝金线轨道
                drawLine(
                    color = InkTokens.BRAND_GOLD,
                    start = Offset(0f, cy),
                    end = Offset(size.width, cy),
                    strokeWidth = lineH,
                )
                // 已读段古铜加深
                drawLine(
                    color = InkTokens.BRAND_COPPER,
                    start = Offset(0f, cy),
                    end = Offset(size.width * clamped, cy),
                    strokeWidth = lineH,
                )
            }
        }
    }
}

/**
 * 首屏等待面：绢帛底 + 居中一枚暖金呼吸点 + 「加载中」小字。
 * 仅承载章节加载等待；单图加载态由引擎 ViewHolder 内部兜底，不重复画一层。
 */
@Composable
private fun LoadingWash() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(InkTokens.BG_PAGE),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Canvas(modifier = Modifier.size(16.dp)) {
                drawCircle(
                    color = InkTokens.BRAND_GOLD,
                    radius = 5.dp.toPx(),
                    center = Offset(size.width / 2f, size.height / 2f),
                )
            }
            BasicText(
                text = "加载中",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = 13.sp,
                    color = InkTokens.TEXT_SECONDARY,
                ),
            )
        }
    }
}

/** 取消下载朱砂细线图标：细描边圆 + 斜杠，纯 Canvas 自绘，不引入 Material 图标。 */
@Composable
private fun CancelGlyph() {
    Canvas(modifier = Modifier.size(13.dp)) {
        val stroke = 1.2.dp.toPx()
        val r = size.minDimension / 2f - stroke / 2f
        drawCircle(
            color = InkTokens.TEXT_ACCENT,
            radius = r,
            style = androidx.compose.ui.graphics.drawscope.Stroke,
            strokeWidth = stroke,
        )
        // 斜杠右上 → 左下，细线表中止
        drawLine(
            color = InkTokens.TEXT_ACCENT,
            start = Offset(size.width * 0.70f, size.height * 0.30f),
            end = Offset(size.width * 0.30f, size.height * 0.70f),
            strokeWidth = stroke,
        )
    }
}
