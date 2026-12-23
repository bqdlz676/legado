package io.legado.app.ui2.reading.skeleton

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.reading.state.ReadingViewport
import io.legado.app.ui2.skin.compose.LocalSkin

/** 预览 / 加载用默认版心：与正文版心同量级，保证骨架行数贴合真实分页。 */
private val defaultViewport = ReadingViewport(
    width = 1080,
    height = 1920,
    paddingHorizontal = 48,
    paddingVertical = 64,
    lineSpacing = 1.6f,
)

/** 默认单行高（px），仅用于推算骨架行数；真实行高由正文层字体尺寸回灌。 */
private const val defaultLineHeightPx = 24f

/**
 * 阅读页骨架：按 [ReadingViewport.linesPerPage] 推算行数，逐行画灰条。
 * 灰条取 `paperSunken`，扫光走 [skeletonShimmer]；reduced 动效下扫光静止、灰条仍在。
 */
@Composable
fun ReadingSkeleton(modifier: Modifier = Modifier) {
    val spec = LocalSkin.current
    val rowCount = defaultViewport.linesPerPage(defaultLineHeightPx)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(spec.palette.paperBase)),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        repeat(rowCount) { index ->
            val fraction = when (index % 4) {
                0 -> 1f
                1 -> 0.72f
                2 -> 0.88f
                else -> 0.55f
            }
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(14.dp)
                    .background(
                        Color(spec.palette.paperSunken),
                        RoundedCornerShape(4.dp),
                    )
                    .skeletonShimmer(spec),
            )
        }
    }
}
