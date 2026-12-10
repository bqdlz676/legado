package io.legado.app.ui2.reader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import io.legado.app.ui2.page.curl.Corner
import io.legado.app.ui2.page.curl.TurnThreshold
import io.legado.app.ui2.page.gesture.PageDragState
import io.legado.app.ui2.page.gesture.pageDrag
import io.legado.app.ui2.page.render.PageCurlCanvas
import io.legado.app.ui2.page.render.foldHighlight
import io.legado.app.ui2.page.render.pageShadow
import io.legado.app.ui2.page.render.pageTexture
import io.legado.app.ui2.reader.paging.ChapterPaginator
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.SkinSpec
import io.legado.app.ui2.typo.metric.TypeKind
import io.legado.app.ui2.typo.metric.typeFor

/**
 * 阅读页新皮宿主（ui2 皮肤栈对老阅读页的接管壳）。
 *
 * 职责边界（2026-12-11 P0-1 正文分页闭环，删老皮前置条件，不是完整重写）：
 * - 已接管：[SkinProvider] 皮肤注入、[pageTexture] 纸纹、[pageShadow] 页影、
 *   [foldHighlight] 折角高光、[PageCurlCanvas] 翻页曲面壳、拖拽手势裁决（[PageDragState]
 *   + [pageDrag]），裁决成立的页角经 [onTurn] 交回宿主 Activity，由老翻页入口落页；
 * - 本刀新增：章节纯文本经 [ChapterPaginator] 实算分页，页数来自真实分页结果，
 *   当前页由阅读字符偏移 [initialOffset] 初始化，翻页在本地页序上同步前进 / 后退，
 *   正文由 [ReaderBodyPage] 以 Compose 逐行绘制；纸面 / 页影 / 折角层保持不变；
 * - 留桩：真实页位图快照、翻页补间动画驱动（TurnAnimator 尚未喂帧）、页码 / 页数回灌老链路、
 *   点按分区手势。老 View 排版与待考标注链路不在本壳内改动。
 *
 * @param skin 当前皮肤契约；色值一律经 `LocalSkin.current` 取，组件内不硬编码。
 * @param chapterText 当前章节纯文本（段落以 '\n' 分隔）；空串走空页兜底。
 * @param initialOffset 阅读起始位置（章节内字符偏移，0 基）；用于定位初始页。
 * @param onTurn 翻页裁决成立回调，参数为被翻向的页角；方向映射与落页由外部完成。
 * @param currentPage 当前页位图；为 null 时不画位图槽（内容由正文页或 [pageContent] 供给）。
 * @param pageContent 页内容 Composable 槽；位图为空且本槽非空时绘制，优先于默认正文页。
 */
@Composable
fun ReaderSkinHost(
    skin: SkinSpec,
    chapterText: String,
    initialOffset: Int,
    onTurn: (Corner) -> Unit,
    modifier: Modifier = Modifier,
    currentPage: ImageBitmap? = null,
    pageContent: @Composable (() -> Unit)? = null,
) {
    val dragState = remember { PageDragState() }
    val pageState = remember { mutableStateOf(0) }
    val pageCountState = remember { mutableStateOf(0) }

    SkinProvider(skin = skin) {
        val spec = LocalSkin.current
        val density = LocalDensity.current
        val metrics = typeFor(TypeKind.Body, spec)
        val pxMetrics = metrics.toPx(density.density)

        BoxWithConstraints(
            modifier
                .background(Color(spec.palette.paperBase))
                .pageTexture()
                .pageShadow(depth = ReaderSkinHostDefaults.shadowDepth)
                .foldHighlight()
                .pageDrag(
                    state = dragState,
                    threshold = ReaderSkinHostDefaults.threshold,
                    onTurn = { corner ->
                        val pageCount = pageCountState.value
                        if (pageCount > 0) {
                            val delta = when (corner) {
                                Corner.TopRight, Corner.BottomRight -> 1
                                Corner.TopLeft, Corner.BottomLeft -> -1
                            }
                            val current = pageState.value.coerceIn(0, pageCount - 1)
                            pageState.value = (current + delta).coerceIn(0, pageCount - 1)
                        }
                        onTurn(corner)
                    },
                ),
        ) {
            val marginPx = pxMetrics.marginPx
            val marginDp = with(density) { marginPx.toDp() }
            val contentWidthPx = with(density) { (maxWidth - marginDp * 2).toPx() }
            val contentHeightPx = with(density) { (maxHeight - marginDp * 2).toPx() }

            val pages = remember(chapterText, pxMetrics, contentWidthPx, contentHeightPx) {
                ChapterPaginator.paginate(chapterText, pxMetrics, contentWidthPx, contentHeightPx)
            }
            LaunchedEffect(chapterText, pages) {
                pageCountState.value = pages.size
                pageState.value = ChapterPaginator.pageIndexForOffset(pages, initialOffset)
            }

            val safeIndex = pageState.value.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
            val currentPageModel = pages.getOrNull(safeIndex)

            val contentPadding = PaddingValues(
                horizontal = with(density) { marginPx.toDp() },
                vertical = with(density) { marginPx.toDp() },
            )

            PageCurlCanvas(
                curl = null,
                content = {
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
                },
            )

            ReaderPageFooter(
                pageIndex = safeIndex,
                pageCount = pages.size,
                spec = spec,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(contentPadding),
            )
        }
    }
}

/** 宿主壳的本地默认档：阴影深度与翻页裁决阈值；均为纯数值，不读皮肤外配置。 */
object ReaderSkinHostDefaults {

    /** 页影深度 0f..1f，取中浅档，避免把纸面压暗。 */
    const val shadowDepth: Float = 0.35f

    /** 翻页裁决阈值：距离阈值 px，速度阈值 px/事件；任一达标即判翻页。 */
    val threshold: TurnThreshold = TurnThreshold(distance = 56f, velocity = 0.30f)
}
