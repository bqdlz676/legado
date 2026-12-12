package io.legado.app.ui.components.list

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke

/**
 * 列表项自绘字形库。
 *
 * 仓库不引 material-icons 依赖（`app/build.gradle` Compose 块只收 foundation / ui / animation /
 * runtime），所有旧 `ic_*` 矢量图标在此用 Canvas 路径自绘，保证组件层离线可出帧。
 * 线宽 / 圆角按 24dp 槽位归一化，缩放时不漂移。
 */
enum class RowGlyph {
    CLOSE,
    DELETE,
    EDIT,
    MORE,
    CHECK,
    PLAY,
    EXPAND,
    LOCK,
    ARROW,
    FOLDER,
}

/**
 * @param glyph 字形枚举。
 * @param tint 字形颜色；宿主从 [io.legado.app.ui.components.ComponentTokens] 取令牌色。
 * @param modifier 槽位尺寸由宿主约束。
 */
@Composable
fun RowGlyph(
    glyph: RowGlyph,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val stroke = DrawStroke(
            width = size.minDimension * 0.12f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )
        when (glyph) {
            RowGlyph.CLOSE -> {
                val p = Path().apply {
                    moveTo(size.width * 0.25f, size.height * 0.25f)
                    lineTo(size.width * 0.75f, size.height * 0.75f)
                    moveTo(size.width * 0.75f, size.height * 0.25f)
                    lineTo(size.width * 0.25f, size.height * 0.75f)
                }
                drawPath(p, tint, style = stroke)
            }

            RowGlyph.DELETE -> {
                val body = Path().apply {
                    moveTo(size.width * 0.28f, size.height * 0.35f)
                    lineTo(size.width * 0.28f, size.height * 0.78f)
                    lineTo(size.width * 0.72f, size.height * 0.78f)
                    lineTo(size.width * 0.72f, size.height * 0.35f)
                    close()
                }
                drawPath(body, tint, style = stroke)
                val lid = Path().apply {
                    moveTo(size.width * 0.2f, size.height * 0.35f)
                    lineTo(size.width * 0.8f, size.height * 0.35f)
                }
                drawPath(lid, tint, style = stroke)
                val stem = Path().apply {
                    moveTo(size.width * 0.4f, size.height * 0.18f)
                    lineTo(size.width * 0.6f, size.height * 0.18f)
                }
                drawPath(stem, tint, style = stroke)
            }

            RowGlyph.EDIT -> {
                val pencil = Path().apply {
                    moveTo(size.width * 0.22f, size.height * 0.72f)
                    lineTo(size.width * 0.68f, size.height * 0.26f)
                    lineTo(size.width * 0.78f, size.height * 0.36f)
                    lineTo(size.width * 0.32f, size.height * 0.82f)
                    close()
                }
                drawPath(pencil, tint, style = stroke)
            }

            RowGlyph.MORE -> {
                val r = size.minDimension * 0.07f
                listOf(0.22f, 0.5f, 0.78f).forEach { fx ->
                    drawCircle(
                        color = tint,
                        radius = r,
                        center = Offset(size.width * fx, size.height * 0.5f),
                    )
                }
            }

            RowGlyph.CHECK -> {
                val p = Path().apply {
                    moveTo(size.width * 0.18f, size.height * 0.55f)
                    lineTo(size.width * 0.42f, size.height * 0.8f)
                    lineTo(size.width * 0.84f, size.height * 0.28f)
                }
                drawPath(p, tint, style = stroke)
            }

            RowGlyph.PLAY -> {
                val p = Path().apply {
                    moveTo(size.width * 0.32f, size.height * 0.22f)
                    lineTo(size.width * 0.78f, size.height * 0.5f)
                    lineTo(size.width * 0.32f, size.height * 0.78f)
                    close()
                }
                drawPath(p, tint, style = stroke)
            }

            RowGlyph.EXPAND -> {
                val p = Path().apply {
                    moveTo(size.width * 0.28f, size.height * 0.38f)
                    lineTo(size.width * 0.5f, size.height * 0.62f)
                    lineTo(size.width * 0.72f, size.height * 0.38f)
                }
                drawPath(p, tint, style = stroke)
            }

            RowGlyph.LOCK -> {
                val body = Path().apply {
                    moveTo(size.width * 0.28f, size.height * 0.5f)
                    lineTo(size.width * 0.28f, size.height * 0.8f)
                    lineTo(size.width * 0.72f, size.height * 0.8f)
                    lineTo(size.width * 0.72f, size.height * 0.5f)
                    close()
                }
                drawPath(body, tint, style = stroke)
                val shackle = Path().apply {
                    moveTo(size.width * 0.36f, size.height * 0.5f)
                    lineTo(size.width * 0.36f, size.height * 0.34f)
                    arcTo(
                        androidx.compose.ui.geometry.Rect(
                            size.width * 0.36f,
                            size.height * 0.18f,
                            size.width * 0.64f,
                            size.height * 0.4f,
                        ),
                        180f,
                        180f,
                        false,
                    )
                    lineTo(size.width * 0.64f, size.height * 0.5f)
                }
                drawPath(shackle, tint, style = stroke)
            }

            RowGlyph.ARROW -> {
                val p = Path().apply {
                    moveTo(size.width * 0.3f, size.height * 0.28f)
                    lineTo(size.width * 0.68f, size.height * 0.5f)
                    lineTo(size.width * 0.3f, size.height * 0.72f)
                }
                drawPath(p, tint, style = stroke)
            }

            RowGlyph.FOLDER -> {
                val p = Path().apply {
                    moveTo(size.width * 0.2f, size.height * 0.34f)
                    lineTo(size.width * 0.42f, size.height * 0.34f)
                    lineTo(size.width * 0.52f, size.height * 0.46f)
                    lineTo(size.width * 0.8f, size.height * 0.46f)
                    lineTo(size.width * 0.8f, size.height * 0.78f)
                    lineTo(size.width * 0.2f, size.height * 0.78f)
                    close()
                }
                drawPath(p, tint, style = stroke)
            }
        }
    }
}
