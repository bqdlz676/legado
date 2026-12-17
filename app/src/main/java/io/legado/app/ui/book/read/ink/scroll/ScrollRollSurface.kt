package io.legado.app.ui.book.read.ink.scroll

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.ui.book.read.ink.LocalD20Palette

/**
 * 卷轴模式正文面（切片-09 §3.4）：Compose 薄壳，承载自绘 [ScrollRollView]。
 *
 * 文本复用既有章节口径（标题 + 正文，由控制器出缝现取）；色板走 [LocalD20Palette] 单源，
 * 本层不另取色。几何 / 缩放决策分别在 [ScrollRollGeometry] 与 core 缩放内核内，本层只做 View 装配。
 *
 * @param bodyText 章节正文（竖排扩展清洗后的文本）。
 * @param title 章节标题；null = 无标题列。
 * @param bodySizePx 正文字号 px（控制器按阅读配置 sp 换算口径）。
 */
@Composable
fun ScrollRollSurface(
    bodyText: String,
    title: String?,
    bodySizePx: Float,
    modifier: Modifier = Modifier,
) {
    val palette = LocalD20Palette.current
    AndroidView(
        factory = { ctx -> ScrollRollView(ctx) },
        update = { view ->
            view.bind(bodyText, title, bodySizePx, palette)
        },
        modifier = modifier.fillMaxSize(),
    )
}
