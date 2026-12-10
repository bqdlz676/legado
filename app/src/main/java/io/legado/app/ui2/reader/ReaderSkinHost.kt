package io.legado.app.ui2.reader

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import io.legado.app.ui2.page.curl.Corner
import io.legado.app.ui2.page.curl.TurnThreshold
import io.legado.app.ui2.page.gesture.PageDragState
import io.legado.app.ui2.page.gesture.pageDrag
import io.legado.app.ui2.page.render.PageCurlCanvas
import io.legado.app.ui2.page.render.foldHighlight
import io.legado.app.ui2.page.render.pageShadow
import io.legado.app.ui2.page.render.pageTexture
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 阅读页新皮宿主（ui2 皮肤栈对老阅读页的接管壳）。
 *
 * 职责边界（2026-12-09 第一刀，删老皮前置条件，不是完整重写）：
 * - 已接管：[SkinProvider] 皮肤注入、[pageTexture] 纸纹、[pageShadow] 页影、
 *   [foldHighlight] 折角高光、[PageCurlCanvas] 翻页曲面壳、拖拽手势裁决（[PageDragState]
 *   + [pageDrag]），裁决成立的页角经 [onTurn] 交回宿主 Activity，由老翻页入口落页；
 * - 留桩：真实页位图快照、翻页补间动画驱动（TurnAnimator 尚未喂帧）、页码 / 页数从阅读模型取值、
 *   点按分区手势。老 View 排版与待考标注链路不在本壳内改动。
 *
 * @param skin 当前皮肤契约；色值一律经 `LocalSkin.current` 取，组件内不硬编码。
 * @param pageIndex 当前页序号（0 基）；当前为占位入参，待阅读模型接入。
 * @param pageCount 章节总页数；当前为占位入参，待阅读模型接入。
 * @param onTurn 翻页裁决成立回调，参数为被翻向的页角；方向映射与落页由外部完成。
 * @param currentPage 当前页位图；为 null 时不画页内容（内容槽留桩）。
 * @param pageContent 页内容 Composable 槽；[currentPage] 为空且本槽非空时绘制。
 */
@Composable
fun ReaderSkinHost(
    skin: SkinSpec,
    pageIndex: Int,
    pageCount: Int,
    onTurn: (Corner) -> Unit,
    modifier: Modifier = Modifier,
    currentPage: ImageBitmap? = null,
    pageContent: @Composable (() -> Unit)? = null,
) {
    val dragState = remember { PageDragState() }

    SkinProvider(skin = skin) {
        val spec = LocalSkin.current
        Box(
            modifier
                .background(Color(spec.palette.paperBase))
                .pageTexture()
                .pageShadow(depth = ReaderSkinHostDefaults.shadowDepth)
                .foldHighlight()
                .pageDrag(
                    state = dragState,
                    threshold = ReaderSkinHostDefaults.threshold,
                    onTurn = onTurn,
                ),
        ) {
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
                    }
                },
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
