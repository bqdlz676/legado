package io.legado.app.ui2.detail.view

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.detail.state.BookDetail
import io.legado.app.ui2.detail.state.readStatusLabel
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 书籍头部：在「就绪」态渲染书名、作者、阅读状态徽标与自绘进度条。
 *
 * - 书名空白时回落「未命名书籍」，作者空白时回落「佚名」，不留空字段；
 * - 徽标取描金细边 + 浮起纸面，文案由 [readStatusLabel] 三态全分支映射；
 * - 进度条为自绘 Canvas 细线：底槽 `paperSunken`，已读段 `gold2`，
 *   前缘压一颗 `glowWarm` 暖金高光圆；进度由 [BookDetail.progressPercent] 夹取到 0f..1f。
 *
 * 头部不可点击；点击行为统一由 [DetailActions] 派发。
 */
@Composable
fun DetailHeader(detail: BookDetail, modifier: Modifier = Modifier) {
    val spec = LocalSkin.current
    val progress = detail.progressPercent()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(
                text = detail.name.ifBlank { "未命名书籍" },
                style = TextStyle(
                    color = Color(spec.palette.textPrimary),
                    fontSize = 20.sp,
                    fontWeight = FontWeight(spec.type.displayWeight),
                ),
                modifier = Modifier.weight(1f, fill = false),
            )
            StatusBadge(readStatusLabel(detail.status))
        }

        BasicText(
            text = detail.author.ifBlank { "佚名" },
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 14.sp),
        )

        ProgressLine(progress)
    }
}

/** 状态徽标：浮起纸面 + 描金细边，文字取 textSecondary。 */
@Composable
private fun StatusBadge(label: String) {
    val spec = LocalSkin.current
    Box(
        Modifier
            .background(Color(spec.palette.paperRaised), RoundedCornerShape(8.dp))
            .border(1.dp, Color(spec.palette.gold1), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 12.sp),
        )
    }
}

/** 进度细线：底槽通栏，已读段按比例填充，前缘暖金高光；reduced 动效下静态绘制不跑动画。 */
@Composable
private fun ProgressLine(progress: Float) {
    val spec = LocalSkin.current
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(6.dp),
    ) {
        val track = Color(spec.palette.paperSunken)
        val fill = Color(spec.palette.gold2)
        val highlight = Color(spec.palette.glowWarm)
        drawRect(track)
        val fillWidth = size.width * progress.coerceIn(0f, 1f)
        if (fillWidth > 0f) {
            drawRect(
                fill,
                topLeft = Offset(0f, 0f),
                size = Size(fillWidth, size.height),
            )
        }
        if (fillWidth > size.height) {
            drawCircle(
                highlight,
                radius = size.height / 2f,
                center = Offset(fillWidth, size.height / 2f),
            )
        }
    }
}
