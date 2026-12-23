package io.legado.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.legado.app.R

/**
 * 通用骨架屏占位件（长列表 / 卡片首屏加载复用）。
 *
 * 为什么抽公共件：此前骨架只画在 [InkCard] 私有函数内，书架 / 发现 / 搜索 / 源管理等长列表
 * 没有统一骨架占位；本件把标题条 / 副文条 / 圆点行几何收口，复用件与真实条目同几何，避免
 * 加载完成后布局跳动。底色取 [ComponentTokens.skeletonShade]，不铺实灰破坏纸感。
 */

/** 骨架单条文本条：[fraction] 占宽比、[barHeight] 条高。 */
@Composable
fun SkeletonBar(
    fraction: Float,
    barHeight: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth(fraction)
            .height(barHeight)
            .clip(RoundedCornerShape(6.dp))
            .background(ComponentTokens.skeletonShade),
    )
}

/** 卡片骨架：两行文本条 + 加载圆点行（几何对齐原 InkCard 私有骨架）。 */
@Composable
fun CardSkeleton(
    modifier: Modifier = Modifier,
    withDotsRow: Boolean = true,
) {
    val loadingDesc = stringResource(R.string.loading)
    Column(
        modifier = modifier.semantics { stateDescription = loadingDesc },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SkeletonBar(fraction = 0.6f, barHeight = 16.dp)
        SkeletonBar(fraction = 0.85f, barHeight = 12.dp)
        if (withDotsRow) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                InkLoadingDots()
                Spacer(Modifier.width(8.dp))
                SkeletonBar(fraction = 0.25f, barHeight = 12.dp)
            }
        }
    }
}

/** 列表行骨架：左侧封面槽 + 右侧两行文本条。 */
@Composable
fun ListSkeletonRow(
    modifier: Modifier = Modifier,
    coverWidth: androidx.compose.ui.unit.Dp = 60.dp,
    coverHeight: androidx.compose.ui.unit.Dp = 84.dp,
) {
    val loadingDesc = stringResource(R.string.loading)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { stateDescription = loadingDesc },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(coverWidth)
                .height(coverHeight)
                .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                .background(ComponentTokens.skeletonShade),
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SkeletonBar(fraction = 0.7f, barHeight = 16.dp)
            SkeletonBar(fraction = 0.45f, barHeight = 12.dp)
        }
    }
}
