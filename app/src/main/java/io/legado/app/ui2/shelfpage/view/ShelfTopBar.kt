package io.legado.app.ui2.shelfpage.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.modifier.frostedGlass

/**
 * 书架顶栏：毛玻璃底衬，左侧标题，右侧导入 / 排序两个线稿图标按钮。
 * 图标用 drawBehind 画简单线条，不引外部图标库；描边色取 strokeStrong。
 * 排序事件口径后续单接入，本件只保留按钮触点，不吞事件。
 */
@Composable
fun ShelfTopBar(
    title: String,
    onImport: () -> Unit,
    onSort: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    Row(
        modifier
            .frostedGlass(cornerRadius = 0.dp)
            .background(Color(spec.palette.surfaceOverlay))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = Color(spec.palette.textPrimary),
                fontWeight = FontWeight(spec.type.displayWeight),
                fontSize = 18.sp * spec.type.scale,
            ),
        )
        Row(Modifier.weight(1f)) { }
        TopBarIcon(description = "导入", onClick = onImport) { color ->
            // 托盘底线
            drawLine(
                color = color,
                start = Offset(size.width * 0.2f, size.height * 0.78f),
                end = Offset(size.width * 0.8f, size.height * 0.78f),
                strokeWidth = STROKE_DP.dp.toPx(),
            )
            // 向下箭头：竖线 + 两翼
            drawLine(
                color = color,
                start = Offset(size.width * 0.5f, size.height * 0.28f),
                end = Offset(size.width * 0.5f, size.height * 0.66f),
                strokeWidth = STROKE_DP.dp.toPx(),
            )
            drawLine(
                color = color,
                start = Offset(size.width * 0.36f, size.height * 0.52f),
                end = Offset(size.width * 0.5f, size.height * 0.66f),
                strokeWidth = STROKE_DP.dp.toPx(),
            )
            drawLine(
                color = color,
                start = Offset(size.width * 0.64f, size.height * 0.52f),
                end = Offset(size.width * 0.5f, size.height * 0.66f),
                strokeWidth = STROKE_DP.dp.toPx(),
            )
        }
        TopBarIcon(description = "排序", onClick = onSort) { color ->
            // 三条横线，右缘配虚线小箭头
            for (row in 0 until 3) {
                val y = size.height * (0.28f + row * 0.22f)
                drawLine(
                    color = color,
                    start = Offset(size.width * 0.2f, y),
                    end = Offset(size.width * 0.68f, y),
                    strokeWidth = STROKE_DP.dp.toPx(),
                )
                drawLine(
                    color = color,
                    start = Offset(size.width * 0.8f, y - 3.dp.toPx()),
                    end = Offset(size.width * 0.8f, y + 3.dp.toPx()),
                    strokeWidth = STROKE_DP.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 3f)),
                )
            }
        }
    }
}

/** 顶栏线稿按钮：28dp 触点，描边色取 strokeStrong；描述供无障碍读取。 */
@Composable
private fun TopBarIcon(
    description: String,
    onClick: () -> Unit,
    draw: DrawScope.(color: Color) -> Unit,
) {
    val spec = LocalSkin.current
    val iconColor = Color(spec.palette.strokeStrong)
    Box(
        Modifier
            .size(28.dp)
            .semantics { contentDescription = description }
            .clickable(onClick = onClick)
            .drawBehind { draw(iconColor) },
        contentAlignment = Alignment.Center,
    ) {
        // 图标线条全部由 drawBehind 绘制，Box 内无组合内容。
    }
}

private const val STROKE_DP = 1.2f
