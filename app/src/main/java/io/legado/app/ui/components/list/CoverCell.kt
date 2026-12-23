package io.legado.app.ui.components.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.HapticCue
import io.legado.app.ui.components.rememberHapticCueDispatcher
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * 封面 / 图标格族列表项。
 *
 * 归并自旧布局：`item_cover`（横幅封面 + 书源名）、`item_bg_image`（66×88 方形封面格）、
 * `item_rss`（50dp 圆角图标格 + 两行名称）。骨架：图 / 图标 + 名称；变体只改槽位比例与排版。
 */
enum class CoverCellVariant {
    /** 横幅封面：图满宽 100dp，名称居中于下（旧 `item_cover`）。 */
    COVER_BANNER,

    /** 方形封面格：66×88，名称居中于下（旧 `item_bg_image`）。 */
    BG_SQUARE,

    /** 图标格：50dp 圆角图标，名称两行居中（旧 `item_rss`）。 */
    RSS_ICON,
}

/**
 * @param title 封面名 / 图标名。
 * @param imagePainter 封面画笔；null 画占位底衬。
 * @param variant 槽位变体。
 * @param onRow 格子点击。
 */
@Composable
fun CoverCell(
    title: String,
    modifier: Modifier = Modifier,
    imagePainter: Painter? = null,
    variant: CoverCellVariant = CoverCellVariant.COVER_BANNER,
    onRow: () -> Unit = {},
) {
    // J-7 通用触感：封面格轻击档。
    val hapticCue = rememberHapticCueDispatcher()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = {
                hapticCue(HapticCue.TAP)
                onRow()
            })
            // J-11 合并后代：封面图不单独播报，整行由标题文本统一朗读。
            .semantics(mergeDescendants = true) {}
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (variant) {
            CoverCellVariant.COVER_BANNER -> CoverImage(
                painter = imagePainter,
                modifier = Modifier.fillMaxWidth().height(100.dp),
            )

            CoverCellVariant.BG_SQUARE -> CoverImage(
                painter = imagePainter,
                modifier = Modifier.width(66.dp).height(88.dp),
            )

            CoverCellVariant.RSS_ICON -> CoverImage(
                painter = imagePainter,
                modifier = Modifier.size(50.dp),
            )
        }

        BasicText(
            text = title,
            style = TextStyle(
                color = if (variant == CoverCellVariant.RSS_ICON) {
                    ComponentTokens.textSecondary
                } else {
                    ComponentTokens.textPrimary
                },
                fontSize = if (variant == CoverCellVariant.RSS_ICON) 13.sp else 16.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.TITLE),
            ),
            maxLines = if (variant == CoverCellVariant.RSS_ICON) 2 else 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CoverImage(painter: Painter?, modifier: Modifier) {
    if (painter != null) {
        androidx.compose.foundation.Image(
            painter = painter,
            contentDescription = null,
            modifier = modifier,
        )
    } else {
        Box(
            modifier = modifier.background(
                ComponentTokens.bgSurface,
                RoundedCornerShape(ComponentTokens.bubbleRadius),
            ),
        )
    }
}
