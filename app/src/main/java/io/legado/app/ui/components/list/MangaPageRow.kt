package io.legado.app.ui.components.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens

/**
 * 漫画页族列表项。
 *
 * 归并自旧布局：`item_book_manga_page`（整页图片 + 加载 / 失败重试覆盖层）、
 * `item_book_manga_edge`（96dp 章节首尾提示横幅）。骨架：图面槽位 + 状态覆盖层。
 */
enum class MangaPageState {
    LOADING,
    CONTENT,
    ERROR,
}

enum class MangaVariant {
    /** 整页漫画图（旧 `item_book_manga_page`）。 */
    PAGE,

    /** 章节首尾横幅（旧 `item_book_manga_edge`）。 */
    EDGE,
}

/**
 * @param imagePainter 页图画笔；null 画占位底衬。
 * @param state 页图状态：加载中 / 已出图 / 失败。
 * @param progress 加载百分比 0..100；null 不画百分比。
 * @param edgeLabel 横幅文案（EDGE 用）。
 * @param variant 页 / 横幅变体。
 * @param onRetry 失败重试回调。
 */
@Composable
fun MangaPageRow(
    modifier: Modifier = Modifier,
    imagePainter: Painter? = null,
    state: MangaPageState = MangaPageState.LOADING,
    progress: Int? = null,
    edgeLabel: String? = null,
    variant: MangaVariant = MangaVariant.PAGE,
    onRetry: () -> Unit = {},
) {
    when (variant) {
        MangaVariant.PAGE -> MangaPage(
            imagePainter = imagePainter,
            state = state,
            progress = progress,
            modifier = modifier,
            onRetry = onRetry,
        )

        MangaVariant.EDGE -> MangaEdge(
            label = edgeLabel.orEmpty(),
            modifier = modifier,
        )
    }
}

@Composable
private fun MangaPage(
    imagePainter: Painter?,
    state: MangaPageState,
    progress: Int?,
    modifier: Modifier,
    onRetry: () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(ComponentTokens.bgPage),
        contentAlignment = Alignment.Center,
    ) {
        if (imagePainter != null && state == MangaPageState.CONTENT) {
            androidx.compose.foundation.Image(
                painter = imagePainter,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }

        when (state) {
            MangaPageState.LOADING -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    Modifier
                        .size(36.dp)
                        .background(ComponentTokens.bgSurface, RoundedCornerShape(18.dp)),
                )
                if (progress != null) {
                    BasicText(
                        text = "$progress%",
                        style = TextStyle(
                            color = ComponentTokens.textSecondary,
                            fontSize = 14.sp,
                            fontFamily = FontFamily.SansSerif,
                        ),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }

            MangaPageState.ERROR -> BasicText(
                text = "重新加载",
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 18.sp,
                    fontFamily = FontFamily.SansSerif,
                    textAlign = TextAlign.Center,
                ),
                modifier = Modifier
                    .clickable(onClick = onRetry)
                    .padding(12.dp),
            )

            MangaPageState.CONTENT -> Unit
        }
    }
}

@Composable
private fun MangaEdge(label: String, modifier: Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(96.dp)
            .background(ComponentTokens.bgSurface),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color.White,
                fontSize = 15.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
        )
    }
}
