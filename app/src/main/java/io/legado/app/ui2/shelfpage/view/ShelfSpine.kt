package io.legado.app.ui2.shelfpage.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.shelf.spine.spineShadow
import io.legado.app.ui2.shelfpage.state.ShelfBook
import io.legado.app.ui2.shelfpage.state.ShelfSpineTokens
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 竖排书脊（书架视图书籍呈现的书脊分支）。
 *
 * 视觉口径（全部数值取 [ShelfSpineTokens] 单源，组件内不内联 hex / dp / sp）：
 *  - 书名竖排 22sp 墨色 Bold，逐字堆叠；字数按脊高预算动态收口，超长末位省略号截断，不溢出、不重叠；
 *  - 书脊高度 = 屏高 × 0.42（[ShelfSpineTokens.spineHeightDp] 取整）；
 *  - 书脊宽度 = 屏宽 × 0.28（[ShelfSpineTokens.spineWidthDp] 取整，24dp 下限兜底）；
 *  - 书脊上下各一枚暖金点；
 *  - 书脊内缘一道朱砂进度竖线：云灰轨道打底，已读段按阅读进度填充；
 *  - 点按书脊回调 [onClick] 进书；触控命中区按 48dp 最小目标保底。
 *
 * 颜色：墨色 / 朱砂 / 暖金 / 云灰均转发既有 ComponentPalette 常量，不在此新造色值；
 * 脊面底色沿用当前皮肤 paperRaised，双层斜投影复用既有 [spineShadow]。
 */
@Composable
fun ShelfSpine(
    book: ShelfBook,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val configuration = LocalConfiguration.current
    val spineHeightDp = ShelfSpineTokens.spineHeightDp(configuration.screenHeightDp)
    val spineWidthDp = ShelfSpineTokens.spineWidthDp(configuration.screenWidthDp)
    val fontScale = LocalDensity.current.fontScale
    val maxTitleChars = ShelfSpineTokens.maxTitleChars(spineHeightDp, fontScale)
    val title = ShelfSpineTokens.truncateTitle(book.title, maxTitleChars)
    val progress = book.progress.coerceIn(0f, 1f)

    Box(
        modifier
            .width(spineWidthDp.dp)
            .height(spineHeightDp.dp)
            .background(Color(spec.palette.paperRaised))
            .spineShadow()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // 内缘朱砂进度竖线：云灰轨道贯穿，已读朱砂段按进度高度填充
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(vertical = ShelfSpineTokens.GOLD_DOT_MARGIN_DP.dp)
                .width(ShelfSpineTokens.PROGRESS_LINE_WIDTH_DP.toFloat().dp)
                .fillMaxHeight()
                .background(
                    Color(ShelfSpineTokens.trackColor),
                    RoundedCornerShape(50),
                ),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(progress)
                    .background(
                        Color(ShelfSpineTokens.progressColor),
                        RoundedCornerShape(50),
                    ),
            )
        }

        // 上下金点 + 竖排书名
        Column(
            modifier = Modifier.padding(
                horizontal = ShelfSpineTokens.GOLD_DOT_MARGIN_DP.dp,
                vertical = ShelfSpineTokens.GOLD_DOT_MARGIN_DP.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            SpineGoldDot()
            title.forEach { ch ->
                BasicText(
                    text = ch.toString(),
                    style = TextStyle(
                        color = Color(ShelfSpineTokens.titleColor),
                        fontSize = ShelfSpineTokens.TITLE_SP.toFloat().sp,
                        fontWeight = if (ShelfSpineTokens.TITLE_BOLD) FontWeight.Bold else FontWeight.Normal,
                        fontFamily = FontFamily.Serif,
                        lineHeight = ShelfSpineTokens.TITLE_LINE_HEIGHT_SP.toFloat().sp,
                        textAlign = TextAlign.Center,
                    ),
                )
            }
            SpineGoldDot()
        }
    }
}

/** 书脊端头暖金圆点：直径 / 颜色均取 token 单源。 */
@Composable
private fun SpineGoldDot() {
    Box(
        Modifier
            .size(ShelfSpineTokens.GOLD_DOT_DIAMETER_DP.dp)
            .background(
                Color(ShelfSpineTokens.goldDotColor),
                RoundedCornerShape(50),
            ),
    )
}
