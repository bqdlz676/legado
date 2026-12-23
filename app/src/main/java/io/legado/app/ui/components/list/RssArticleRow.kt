package io.legado.app.ui.components.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.HapticCue
import io.legado.app.ui.components.rememberHapticCueDispatcher
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * RSS 文章族列表项。
 *
 * 归并自旧布局：`item_rss_article`（左右图文）、`item_rss_article_1`~`item_rss_article_4`
 * （上图下文四档密度变体）。五件骨架同源：封面图 + 标题 + 发布日期；差异只在图位、图高、
 * 标题字号字重与是否套卡片描边，由 [RssArticleVariant] 枚举区分，不铺五个组件。
 */
enum class RssArticleVariant {
    /** 左文右图：图 110×68 靠右（旧 `item_rss_article`）。 */
    SIDE_IMAGE,

    /** 上图下文 · 高图 220dp（旧 `item_rss_article_1`）。 */
    TOP_IMAGE_COMPACT,

    /** 上图下文 · 更高图 272dp 带描边（旧 `item_rss_article_2`）。 */
    TOP_IMAGE_TALL,

    /** 卡片上图下文 · 描边卡、标题多行文（旧 `item_rss_article_3`）。 */
    CARD_TOP_IMAGE,

    /** 上图下文 · 短图 182dp 带描边（旧 `item_rss_article_4`）。 */
    TOP_IMAGE_SHORT,
}

/**
 * @param title 文章标题。
 * @param pubDate 发布日期文案。
 * @param imagePainter 封面画笔；null 画占位底衬，宿主离线兜底不抛异常。
 * @param variant 密度变体。
 * @param onRow 条目点击。
 */
@Composable
fun RssArticleRow(
    title: String,
    modifier: Modifier = Modifier,
    pubDate: String = "",
    imagePainter: Painter? = null,
    variant: RssArticleVariant = RssArticleVariant.SIDE_IMAGE,
    onRow: () -> Unit = {},
) {
    when (variant) {
        RssArticleVariant.SIDE_IMAGE -> SideImageArticle(
            title = title,
            pubDate = pubDate,
            imagePainter = imagePainter,
            modifier = modifier,
            onRow = onRow,
        )

        else -> TopImageArticle(
            title = title,
            pubDate = pubDate,
            imagePainter = imagePainter,
            variant = variant,
            modifier = modifier,
            onRow = onRow,
        )
    }
}

@Composable
private fun SideImageArticle(
    title: String,
    pubDate: String,
    imagePainter: Painter?,
    modifier: Modifier,
    onRow: () -> Unit,
) {
    // J-7 通用触感：RSS 文章行轻击档。
    val hapticCue = rememberHapticCueDispatcher()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = {
                hapticCue(HapticCue.TAP)
                onRow()
            })
            // J-11 合并后代：缩略图不单独播报，整行由标题 / 摘要统一朗读。
            .semantics(mergeDescendants = true) {}
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.TITLE),
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (pubDate.isNotEmpty()) {
                BasicText(
                    text = pubDate,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
                        fontStyle = FontStyle.Italic,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.width(16.dp))
        ArticleImage(
            painter = imagePainter,
            height = 68.dp,
            modifier = Modifier.width(110.dp),
        )
    }
}

@Composable
private fun TopImageArticle(
    title: String,
    pubDate: String,
    imagePainter: Painter?,
    variant: RssArticleVariant,
    modifier: Modifier,
    onRow: () -> Unit,
) {
    val imageHeight = when (variant) {
        RssArticleVariant.TOP_IMAGE_COMPACT -> 220.dp
        RssArticleVariant.TOP_IMAGE_TALL -> 272.dp
        RssArticleVariant.TOP_IMAGE_SHORT -> 182.dp
        RssArticleVariant.CARD_TOP_IMAGE -> 160.dp
        else -> 220.dp
    }
    val titleSize = when (variant) {
        RssArticleVariant.TOP_IMAGE_COMPACT -> 15.sp
        RssArticleVariant.CARD_TOP_IMAGE -> 13.sp
        else -> 13.sp
    }
    val bordered = variant == RssArticleVariant.TOP_IMAGE_TALL ||
        variant == RssArticleVariant.TOP_IMAGE_SHORT ||
        variant == RssArticleVariant.CARD_TOP_IMAGE

    // J-7 通用触感：上图下文文章行轻击档。
    val hapticCue = rememberHapticCueDispatcher()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (variant == RssArticleVariant.CARD_TOP_IMAGE) ComponentTokens.bgSurface
                else androidx.compose.ui.graphics.Color.Transparent,
                RoundedCornerShape(ComponentTokens.cardRadius),
            )
            .clickable(onClick = {
                hapticCue(HapticCue.TAP)
                onRow()
            })
            .padding(horizontal = if (bordered) 4.dp else 12.dp, vertical = 8.dp),
    ) {
        ArticleImage(
            painter = imagePainter,
            height = imageHeight,
            modifier = Modifier.fillMaxWidth(),
        )

        BasicText(
            text = title,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = titleSize,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.TITLE),
                fontWeight = if (variant == RssArticleVariant.CARD_TOP_IMAGE) FontWeight.Bold else FontWeight.Normal,
            ),
            maxLines = if (variant == RssArticleVariant.CARD_TOP_IMAGE) 9 else 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp, start = 6.dp, end = 6.dp),
        )

        if (pubDate.isNotEmpty()) {
            BasicText(
                text = pubDate,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.LABEL),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp, start = 6.dp, end = 6.dp, bottom = 12.dp),
            )
        }
    }
}

@Composable
private fun ArticleImage(
    painter: Painter?,
    height: androidx.compose.ui.unit.Dp,
    modifier: Modifier,
) {
    if (painter != null) {
        androidx.compose.foundation.Image(
            painter = painter,
            contentDescription = null,
            modifier = modifier.height(height),
        )
    } else {
        Box(
            modifier = modifier
                .height(height)
                .background(ComponentTokens.bgSurface, RoundedCornerShape(ComponentTokens.bubbleRadius)),
        )
    }
}
