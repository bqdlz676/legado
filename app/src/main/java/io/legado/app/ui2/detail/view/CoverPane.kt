package io.legado.app.ui2.detail.view

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.model.SkinSpec
import io.legado.app.ui2.detail.state.BookDetail

/**
 * 封面区：在「就绪」态随详情数据渲染。
 *
 * - [BookDetail.coverUrl] 为空：画皮肤色板纵向渐变的素绢块，块内竖排书名兜底；
 * - [BookDetail.coverUrl] 非空：保留同一素绢占位块。**接线点**：后续在此替换为
 *   图片加载库的 `AsyncImage`（model = coverUrl），加载 / 失败态回落素绢块；
 *   本批不引第三方图片库，故此处不 import 任何图片组件。
 *
 * 点击封面不派发动作（放大预览留待后续图层接线）；取色只走 `LocalSkin.current.palette`，不硬编码。
 */
@Composable
fun CoverPane(detail: BookDetail, modifier: Modifier = Modifier) {
    val spec = LocalSkin.current
    val coverUrl = detail.coverUrl?.trim().orEmpty()

    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(spec.palette.paperRaised),
                        Color(spec.palette.paperSunken),
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (coverUrl.isBlank()) {
            // 无图：素绢块 + 竖排书名。
            VerticalTitle(detail.name, spec, Modifier.size(96.dp).padding(8.dp))
        } else {
            // 有图：接线点见 KDoc；当前先以素绢块兜底，保证无网 / 解码失败不崩。
            VerticalTitle(detail.name, spec, Modifier.size(96.dp).padding(8.dp))
        }
    }
}

/** 竖排书名：逐字一行居中；封面窄高，超长书名取前 8 字，完整书名由头部展示。 */
@Composable
private fun VerticalTitle(text: String, spec: SkinSpec, modifier: Modifier = Modifier) {
    val chars = text.trim().ifBlank { "书" }.take(8).toList()
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
    ) {
        chars.forEach { ch ->
            BasicText(
                text = ch.toString(),
                style = TextStyle(color = Color(spec.palette.textPrimary)),
            )
        }
    }
}
