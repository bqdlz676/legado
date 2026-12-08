package io.legado.app.ui2.shelfpage.skeleton

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.shelfpage.state.ShelfEmptyReason
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 空书架线稿：Canvas 极简绘制，墨色取 ink 阶，不引插画资源。
 * 三种成因在同一空架骨架上叠不同标记：
 *  - [ShelfEmptyReason.NoBooks]：架上两笔极淡书脊轮廓；
 *  - [ShelfEmptyReason.NothingMatched]：虚线放大镜；
 *  - [ShelfEmptyReason.ImportNever]：虚线圆 + 向下导入箭头。
 */
@Composable
fun ShelfEmptyIllustration(
    reason: ShelfEmptyReason,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val shelfColor = Color(spec.palette.ink3)
    val markColor = Color(spec.palette.ink4)
    val density = LocalDensity.current
    val stroke = with(density) { 1.2.dp.toPx() }

    Canvas(modifier.size(ILLUSTRATION_DP.dp)) {
        val w = size.width
        val h = size.height
        // 两侧立柱 + 层板，空架骨架三态共用。
        drawLine(shelfColor, Offset(w * 0.15f, h * 0.30f), Offset(w * 0.15f, h * 0.78f), strokeWidth = stroke)
        drawLine(shelfColor, Offset(w * 0.85f, h * 0.30f), Offset(w * 0.85f, h * 0.78f), strokeWidth = stroke)
        drawLine(shelfColor, Offset(w * 0.12f, h * 0.78f), Offset(w * 0.88f, h * 0.78f), strokeWidth = stroke)

        when (reason) {
            ShelfEmptyReason.NoBooks -> {
                // 两笔极淡书脊轮廓，提示「架上还空着」。
                drawRect(
                    color = markColor,
                    topLeft = Offset(w * 0.30f, h * 0.55f),
                    size = Size(w * 0.10f, h * 0.23f),
                    style = Stroke(stroke),
                )
                drawRect(
                    color = markColor,
                    topLeft = Offset(w * 0.50f, h * 0.50f),
                    size = Size(w * 0.10f, h * 0.28f),
                    style = Stroke(stroke),
                )
            }

            ShelfEmptyReason.NothingMatched -> {
                // 放大镜：虚线圆环 + 斜柄。
                val ringCenter = Offset(w * 0.50f, h * 0.44f)
                drawCircle(
                    color = markColor,
                    radius = w * 0.16f,
                    center = ringCenter,
                    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))),
                )
                drawLine(
                    color = markColor,
                    start = Offset(w * 0.61f, h * 0.55f),
                    end = Offset(w * 0.72f, h * 0.66f),
                    strokeWidth = stroke,
                )
            }

            ShelfEmptyReason.ImportNever -> {
                // 虚线圆内向下导入箭头。
                val ringCenter = Offset(w * 0.50f, h * 0.44f)
                drawCircle(
                    color = markColor,
                    radius = w * 0.16f,
                    center = ringCenter,
                    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))),
                )
                drawLine(
                    color = markColor,
                    start = Offset(w * 0.50f, h * 0.34f),
                    end = Offset(w * 0.50f, h * 0.52f),
                    strokeWidth = stroke,
                )
                drawLine(
                    color = markColor,
                    start = Offset(w * 0.42f, h * 0.46f),
                    end = Offset(w * 0.50f, h * 0.54f),
                    strokeWidth = stroke,
                )
                drawLine(
                    color = markColor,
                    start = Offset(w * 0.58f, h * 0.46f),
                    end = Offset(w * 0.50f, h * 0.54f),
                    strokeWidth = stroke,
                )
            }
        }
    }
}

private const val ILLUSTRATION_DP = 140
