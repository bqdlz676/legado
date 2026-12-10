package io.legado.app.ui2.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.model.ReadBook
import io.legado.app.ui2.page.curl.Corner
import io.legado.app.ui2.page.curl.CurlGeometry
import io.legado.app.ui2.page.curl.TurnThreshold
import io.legado.app.ui2.page.gesture.PageTurnState
import io.legado.app.ui2.page.gesture.TurnDir
import io.legado.app.ui2.page.gesture.TurnZone
import io.legado.app.ui2.page.gesture.pageTurnGesture
import io.legado.app.ui2.page.render.PageCurlCanvas
import io.legado.app.ui2.page.render.foldHighlight
import io.legado.app.ui2.page.render.pageShadow
import io.legado.app.ui2.page.render.pageTexture
import io.legado.app.ui2.reader.overlay.ReaderSettingsOverlay
import io.legado.app.ui2.reader.overlay.ReaderTocOverlay
import io.legado.app.ui2.reader.overlay.ReaderUnresolvedSheetOverlay
import io.legado.app.ui2.reader.unresolved.UnresolvedBridge
import io.legado.app.ui2.reader.paging.ChapterPaginator
import io.legado.app.ui2.reader.paging.PagedPage
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.SkinSpec
import kotlinx.coroutines.launch
import kotlin.math.min

/**
 * 阅读页新皮宿主（ui2 皮肤栈对老阅读页的接管壳）。
 *
 * 职责边界：
 * - 已接管：[SkinProvider] 皮肤注入、[pageTexture] 纸纹、[pageShadow] 页影、
 *   [foldHighlight] 折角高光、拖拽 / 点按手势裁决；
 * - 正文由 [ChapterPaginator] 实算分页，[ReaderBodyPage] 逐行绘制；翻页在本地页序上
 *   同步前进 / 后退，落定后经 [ReaderSkinBridge.persistProgress] 回写进度；
 * - 第五片：真翻页动画。覆盖档（[ReadBookConfig.pageAnim] 0）走卷曲壳层
 *   [PageCurlCanvas]，滑动档（1）走整页横向位移；拖动进度 0→1 由手指位移驱动，
 *   松手按距离 / 速度阈值裁决落页或回弹；三分区点按对齐老皮 ML / MC / MR 语义；
 * - 边界夹取与跨章不自行改 `durChapterIndex`，交宿主 Activity 经 [onTurn] → `keyPage`。
 *
 * @param skin 当前皮肤契约；色值一律经 `LocalSkin.current` 取，组件内不硬编码。
 * @param chapterText 初始章节纯文本（段落以 '\n' 分隔）；快照未回灌前的兜底，空串走空页兜底。
 * @param initialOffset 初始阅读位置（章节内字符偏移，0 基）；快照未回灌前的兜底定位偏移。
 * @param onTurn 翻页裁决成立回调，参数为被翻向的页角；方向映射与落页由外部完成。
 * @param onMenuTap 中点分区回调，唤起老皮菜单（动作语义对齐老皮 action 0）。
 * @param currentPage 当前页位图；为 null 时不画位图槽（内容由正文页或 [pageContent] 供给）。
 * @param pageContent 页内容 Composable 槽；位图为空且本槽非空时绘制，优先于默认正文页。
 */
@Composable
fun ReaderSkinHost(
    skin: SkinSpec,
    chapterText: String,
    initialOffset: Int,
    onTurn: (Corner) -> Unit,
    onMenuTap: () -> Unit,
    modifier: Modifier = Modifier,
    currentPage: ImageBitmap? = null,
    pageContent: @Composable (() -> Unit)? = null,
) {
    val turn = remember { PageTurnState() }
    val animatable = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var pendingDir by remember { mutableStateOf<TurnDir?>(null) }

    val pageState = remember { mutableStateOf(0) }
    val pageCountState = remember { mutableStateOf(0) }
    val pagesState = remember { mutableStateOf<List<PagedPage>>(emptyList()) }

    val activeSpec = ReaderSkinBridge.activeSkin
    SkinProvider(skin = activeSpec) {
        val spec = LocalSkin.current
        val motion = spec.motion
        val density = LocalDensity.current
        // 排版配置版本号：字号 / 行距 / 边距改动后自增，读取以触发宿主壳重组与分页重算。
        val configVersion = ReaderSkinBridge.configVersion
        val metrics = ReaderSkinPrefs.readerMetrics(spec)
        val pxMetrics = metrics.toPx(density.density)

        val snapshot = ReaderSkinBridge.snapshot
        val effectiveText = snapshot.text.ifEmpty { chapterText }
        val effectiveOffset = if (snapshot.text.isEmpty()) initialOffset else snapshot.offset

        // 翻页方式：0 覆盖卷曲 / 1 整页滑动；其余老皮动画档回落覆盖。
        val animMode = ReaderSkinPrefs.readPageAnim()

        BoxWithConstraints(
            modifier
                .background(Color(spec.palette.paperBase))
                .pageTexture()
                .pageShadow(depth = ReaderSkinHostDefaults.shadowDepth)
                .foldHighlight()
                .pageTurnGesture(
                    state = turn,
                    threshold = ReaderSkinHostDefaults.threshold,
                    onSettle = { dir ->
                        pendingDir = dir
                        scope.launch {
                            animatable.animateTo(
                                1f,
                                tween(
                                    durationMillis = if (motion.reduced) 0 else motion.durationMedium,
                                    easing = FastOutSlowInEasing,
                                ),
                            )
                            commitTurn(dir)
                            pendingDir = null
                            animatable.snapTo(0f)
                        }
                    },
                    onRebound = {
                        scope.launch {
                            animatable.animateTo(
                                0f,
                                tween(
                                    durationMillis = if (motion.reduced) 0 else motion.durationMedium,
                                    easing = FastOutSlowInEasing,
                                ),
                            )
                        }
                    },
                    onTap = { zone ->
                        when (zone) {
                            TurnZone.PREV -> commitTurn(TurnDir.PREV)
                            TurnZone.MENU -> onMenuTap()
                            TurnZone.NEXT -> commitTurn(TurnDir.NEXT)
                        }
                    },
                ),
        ) {
            val marginPx = pxMetrics.marginPx
            val marginDp = with(density) { marginPx.toDp() }
            val contentWidthPx = with(density) { (maxWidth - marginDp * 2).toPx() }
            val contentHeightPx = with(density) { (maxHeight - marginDp * 2).toPx() }

            val pages = remember(effectiveText, pxMetrics, contentWidthPx, contentHeightPx, configVersion) {
                ChapterPaginator.paginate(effectiveText, pxMetrics, contentWidthPx, contentHeightPx)
            }
            LaunchedEffect(snapshot, pages) {
                pagesState.value = pages
                pageCountState.value = pages.size
                pageState.value = ChapterPaginator.pageIndexForOffset(pages, effectiveOffset)
            }

            val safeIndex = pageState.value.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
            val currentPageModel = pages.getOrNull(safeIndex)

            val contentPadding = PaddingValues(
                horizontal = with(density) { marginPx.toDp() },
                vertical = with(density) { marginPx.toDp() },
            )

            // 动画进度：拖拽中跟手指，落页 / 回弹补间跟 Animatable；idle 停在 0，无每帧重绘。
            val progress = if (turn.dragging) turn.progress else animatable.value
            val dir = turn.dir ?: pendingDir ?: TurnDir.NEXT
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }

            val targetIndex = safeIndex + if (dir == TurnDir.NEXT) 1 else -1
            val targetModel = pages.getOrNull(targetIndex)

            val bodyContent: @Composable () -> Unit = {
                when {
                    currentPage != null -> Image(
                        bitmap = currentPage,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                    )

                    pageContent != null -> pageContent()

                    currentPageModel != null -> ReaderBodyPage(
                        page = currentPageModel,
                        metrics = metrics,
                        spec = spec,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(contentPadding),
                    )
                }
            }

            Box(Modifier.fillMaxSize()) {
                // 背层：翻向的目标页（越界留纸面）。
                Box(Modifier.fillMaxSize()) {
                    targetModel?.let { target ->
                        ReaderBodyPage(
                            page = target,
                            metrics = metrics,
                            spec = spec,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(contentPadding),
                        )
                    }
                }

                // 面层：当前页，按翻页方式做位移或卷曲。
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            when (animMode) {
                                ReaderSkinHostDefaults.ANIM_SLIDE -> {
                                    val sign = if (dir == TurnDir.NEXT) -1f else 1f
                                    translationX = sign * progress * size.width
                                }

                                else -> {
                                    // 覆盖档：卷曲壳层在 PageCurlCanvas 内做透视倾斜。
                                }
                            }
                        },
                ) {
                    if (animMode == ReaderSkinHostDefaults.ANIM_SLIDE) {
                        Box(Modifier.fillMaxSize()) { bodyContent() }
                    } else {
                        PageCurlCanvas(
                            curl = curlGeometry(progress, dir, widthPx, heightPx),
                            content = bodyContent,
                        )
                    }
                }
            }

            ReaderPageFooter(
                pageIndex = safeIndex,
                pageCount = pages.size,
                spec = spec,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(contentPadding),
            )

            ReaderHostTopBar(
                onOpenToc = { ReaderSkinBridge.openToc() },
                onOpenSettings = { ReaderSkinBridge.openSettings() },
                modifier = Modifier.align(Alignment.TopStart),
            )

            when (ReaderSkinBridge.overlay) {
                ReaderOverlayKind.Toc -> ReaderTocOverlay(
                    currentChapterIndex = ReadBook.durChapterIndex,
                    onPick = { index ->
                        ReaderSkinBridge.openChapter(index)
                        ReaderSkinBridge.closeOverlay()
                    },
                    onClose = { ReaderSkinBridge.closeOverlay() },
                    modifier = Modifier.fillMaxSize(),
                )

                ReaderOverlayKind.Settings -> ReaderSettingsOverlay(
                    onClose = { ReaderSkinBridge.closeOverlay() },
                    modifier = Modifier.fillMaxSize(),
                )

                ReaderOverlayKind.None -> Unit
            }

            UnresolvedBridge.unresolvedRequest?.let { request ->
                ReaderUnresolvedSheetOverlay(
                    request = request,
                    onClose = { UnresolvedBridge.closeSheet() },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    /**
     * 落页：本地页序 ±1 夹取后回写页首偏移，再把页角交回宿主老翻页入口。
     * 边界（首 / 末页）本地不越界；是否跨章由老皮 `keyPage` 裁决。
     */
    fun commitTurn(dir: TurnDir) {
        val pageCount = pagesState.value.size
        if (pageCount == 0) {
            onTurn(cornerOf(dir))
            return
        }
        val delta = if (dir == TurnDir.NEXT) 1 else -1
        val current = pageState.value.coerceIn(0, pageCount - 1)
        val next = (current + delta).coerceIn(0, pageCount - 1)
        pageState.value = next
        pagesState.value.getOrNull(next)?.let {
            ReaderSkinBridge.persistProgress(it.start)
        }
        onTurn(cornerOf(dir))
    }
}

/** 方向 → 页角：NEXT 右上，PREV 左上。 */
private fun cornerOf(dir: TurnDir): Corner =
    if (dir == TurnDir.NEXT) Corner.TopRight else Corner.TopLeft

/**
 * 由翻页进度构造卷曲几何：进度 0 平页，进度 1 卷到 45° 上限；
 * 卷起半径按短边线性增长，锚点贴顶边，方向取被翻向的页角。
 */
private fun curlGeometry(progress: Float, dir: TurnDir, width: Float, height: Float): CurlGeometry {
    val t = progress.coerceIn(0f, 1f)
    val corner = if (dir == TurnDir.NEXT) Corner.TopRight else Corner.TopLeft
    val reach = min(width, height).coerceAtLeast(0f)
    val anchorX = if (corner == Corner.TopRight) width else 0f
    return CurlGeometry(
        corner = corner,
        anchorX = anchorX,
        anchorY = 0f,
        radius = t * reach,
        angle = CurlGeometry.MAX_ANGLE * t,
    )
}

/**
 * 宿主壳顶栏：目录 / 设置两键唤起对应浮层。
 * 按钮取皮肤色板文字色；不承接返回、搜索等老皮菜单动作。
 */
@Composable
private fun ReaderHostTopBar(
    onOpenToc: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    Row(
        modifier = modifier
            .background(Color(spec.palette.paperSunken))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BasicText(
            text = "目录",
            style = TextStyle(color = Color(spec.palette.textPrimary)),
            modifier = Modifier.clickable(onClick = onOpenToc),
        )
        BasicText(
            text = "设置",
            style = TextStyle(color = Color(spec.palette.textPrimary)),
            modifier = Modifier.clickable(onClick = onOpenSettings),
        )
    }
}

/** 宿主壳的本地默认档：阴影深度、翻页裁决阈值与翻页方式档位常量；均为纯数值。 */
object ReaderSkinHostDefaults {

    /** 页影深度 0f..1f，取中浅档，避免把纸面压暗。 */
    const val shadowDepth: Float = 0.35f

    /** 翻页裁决阈值：距离阈值 px，速度阈值 px/事件；任一达标即判翻页。 */
    val threshold: TurnThreshold = TurnThreshold(distance = 56f, velocity = 0.30f)

    /** 滑动档：整页横向位移（与老皮 PageAnim 1 对应）。 */
    const val ANIM_SLIDE: Int = 1
}
