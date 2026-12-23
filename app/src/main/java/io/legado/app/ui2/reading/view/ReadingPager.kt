package io.legado.app.ui2.reading.view

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.reading.state.ReadingViewport
import io.legado.app.ui2.skin.compose.LocalSkin
import kotlin.math.ceil

/** 正文基准字号（sp）；行高 = 基准字号 × 皮肤行高倍率 [SkinType.lineHeight]。 */
private const val baseFontSp = 18f

/**
 * 正文分页器：按 [ReadingViewport.linesPerPage] 把段落列表切片分页，内部维护当前页。
 * 页码指示钉在右下角，文字 `textTertiary`、alpha 0.6；段落为空时给一行兜底占位，不留白。
 *
 * [initialPage] 为帧覆盖预留的首屏页下标：默认 0，既有调用点逐条行为不变；
 * 运行时翻页仍由内部状态自管，不对外暴露页号双向绑定。
 */
@Composable
fun ReadingPager(
    paragraphs: List<String>,
    viewport: ReadingViewport,
    modifier: Modifier = Modifier,
    initialPage: Int = 0,
) {
    val spec = LocalSkin.current
    val density = LocalDensity.current
    val lineHeightPx = with(density) { (baseFontSp * spec.type.lineHeight).sp.toPx() }
    val perPage = viewport.linesPerPage(lineHeightPx).coerceAtLeast(1)
    val pageCount = if (paragraphs.isEmpty()) 1 else ceil(paragraphs.size / perPage.toFloat()).toInt()

    var page by remember { mutableStateOf(initialPage) }
    val currentPage = page.coerceIn(0, pageCount - 1)
    val start = currentPage * perPage
    val slice = paragraphs.subList(start, minOf(start + perPage, paragraphs.size))

    val paddingHorizontalDp = with(density) { viewport.paddingHorizontal.toDp() }
    val paddingVerticalDp = with(density) { viewport.paddingVertical.toDp() }

    Box(
        modifier
            .fillMaxSize()
            .background(Color(spec.palette.paperBase))
            .padding(
                PaddingValues(
                    horizontal = paddingHorizontalDp,
                    vertical = paddingVerticalDp,
                ),
            ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (slice.isEmpty()) {
                BasicText(
                    text = "本章暂无正文，换一章看看。",
                    style = TextStyle(color = Color(spec.palette.textTertiary)),
                )
            } else {
                slice.forEach { paragraph ->
                    BasicText(
                        text = paragraph,
                        style = TextStyle(
                            color = Color(spec.palette.textPrimary),
                            lineHeight = (baseFontSp * spec.type.lineHeight).sp,
                        ),
                    )
                }
            }
        }

        BasicText(
            text = "第 ${currentPage + 1} / $pageCount 页",
            style = TextStyle(
                color = Color(spec.palette.textTertiary).copy(alpha = 0.6f),
            ),
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
}
