package io.legado.app.ui.map.hud

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import kotlin.math.cos
import kotlin.math.sin

/**
 * 罗盘 HUD（MAP-HUD-01 独立成层）。
 *
 * 〔分层断言〕纯 Compose 叠加层：不读 3D 渲染帧状态，方位角只取外部传入标量；关闭 3D 层
 * 时本件仍可按入参独立显示，不参与 3D 帧预算。
 *
 * 〔重组口径〕方位角先经 [CompassModel.quantized] 量化，按入参在 [remember] 内记忆：量化
 * 档位不变则复用缓存。刻度角度表、刻度端点表与指针 Path 在组合期按实测画布尺寸 [remember]
 * 预计算；DrawScope 回调只复用既有对象，不再每帧新建 Path / Offset 列表。几何只依赖画布
 * 尺寸，与方位角无关，盘体旋转由 DrawScope rotate 逐帧施加，不烘焙进端点坐标。
 *
 * 〔视觉口径〕盘随方位角反向旋转（刻度盘 -bearing），北向指针固定朝上；色 / 间距 / 线宽全走
 * [ComponentTokens] 既有槽；无 emoji 图标，刻度与指针以 Canvas 矢量形状表达。
 *
 * 〔kill switch〕[visible] 为 false 时不挂载任何节点，容器不占位、不遮地图。
 */
@Composable
internal fun CompassHud(
    bearingDeg: Double,
    visible: Boolean,
    modifier: Modifier = Modifier,
    showTicks: Boolean = true,
) {
    // kill switch：隐藏态直接不挂载。
    if (!visible) return

    // 量化状态：1° 一档；按入参 bearingDeg 记忆量化值，档位不变则复用，规避每帧随相机抖动重绘。
    val quantized = remember(bearingDeg) { CompassModel.quantized(bearingDeg, QUANTIZE_STEP_DEG) }
    val direction = CompassModel.direction(quantized)

    // 预计算刻度：12 格每 30°，正方位（0/90/180/270）为主刻度；角度表只建一次。
    val ticks = remember { precomputedTicks() }

    // 描边宽 px：Dp→px 在组合期按当前密度折算一次，不进 DrawScope 每帧换算。
    val density = LocalDensity.current
    val ringStrokePx = with(density) { ComponentTokens.borderWidth.toPx() }

    // 画布实测 px 尺寸：布局期才确定，经 onSizeChanged 回组合期记忆；首帧未测量时为 Zero。
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    // 静态几何（刻度端点表 + 指针 Path + 复用描边）按实测尺寸与描边宽记忆：尺寸 / 密度不变即
    // 复用缓存，bearing 变化只驱动 [rotate] 角度，不重建几何。
    val geometry = remember(canvasSize, ringStrokePx, ticks) {
        if (canvasSize == IntSize.Zero) {
            null
        } else {
            buildCompassGeometry(
                widthPx = canvasSize.width.toFloat(),
                heightPx = canvasSize.height.toFloat(),
                ringStrokePx = ringStrokePx,
                ticks = ticks,
            )
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            modifier = Modifier
                .size(ComponentTokens.spaceXl.times(3))
                .onSizeChanged { canvasSize = it },
        ) {
            val geo = geometry ?: return@Canvas
            val center = center

            // 刻度盘随方位角反向旋转；指针与外圈朝向保持固定。
            rotate(degrees = -quantized.toFloat(), pivot = center) {
                drawCircle(
                    color = ComponentTokens.colorDivider,
                    radius = size.minDimension / 2f,
                    center = center,
                    style = geo.ringStroke,
                )
                if (showTicks) {
                    geo.segments.forEach { segment ->
                        drawLine(
                            color = if (segment.major) ComponentTokens.brandGoldDeep
                            else ComponentTokens.textTertiary,
                            start = segment.start,
                            end = segment.end,
                            strokeWidth = ringStrokePx,
                        )
                    }
                }
            }

            // 北向指针：固定朝上的暖金三角，不随盘旋转。
            drawPath(geo.pointer, ComponentTokens.brandGold)
        }

        BasicText(
            text = direction.zh,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}

/** 预计算单条刻度线：画布坐标系绝对端点 + 是否主刻度。 */
private data class TickSegment(val start: Offset, val end: Offset, val major: Boolean)

/** 罗盘静态几何：刻度线段表、北向指针 Path 与复用描边，按画布尺寸一次性构建。 */
private class CompassGeometry(
    val segments: List<TickSegment>,
    val pointer: Path,
    val ringStroke: Stroke,
)

/**
 * 构建罗盘静态几何：刻度端点表与指针 Path 只依赖画布 px 尺寸与描边宽，不读方位角。
 *
 * 〔适用条件〕[widthPx] / [heightPx] 为布局期实测 px；首帧未测量时调用方应跳过构建。
 */
private fun buildCompassGeometry(
    widthPx: Float,
    heightPx: Float,
    ringStrokePx: Float,
    ticks: List<TickMark>,
): CompassGeometry {
    val centerX = widthPx / 2f
    val centerY = heightPx / 2f
    val radius = Math.min(widthPx, heightPx) / 2f

    val segments = ticks.map { tick ->
        // 0° 指向正北（画布上方），角度顺时针，故先偏置 -90°。
        val angleRad = Math.toRadians(tick.angleDeg - 90.0)
        val inner = radius - if (tick.major) MAJOR_TICK_INSET else MINOR_TICK_INSET
        val outer = radius - ringStrokePx
        val cos = cos(angleRad)
        val sin = sin(angleRad)
        TickSegment(
            start = Offset(centerX + cos * inner, centerY + sin * inner),
            end = Offset(centerX + cos * outer, centerY + sin * outer),
            major = tick.major,
        )
    }

    val pointer = Path().apply {
        val tipY = centerY - radius + POINTER_INSET
        moveTo(centerX, tipY)
        lineTo(centerX - POINTER_WIDTH / 2f, centerY)
        lineTo(centerX + POINTER_WIDTH / 2f, centerY)
        close()
    }

    return CompassGeometry(
        segments = segments,
        pointer = pointer,
        ringStroke = Stroke(width = ringStrokePx),
    )
}

/** 预计算刻度条目：角度（度，顺时针自正北）+ 是否主刻度。 */
private data class TickMark(val angleDeg: Float, val major: Boolean)

/** 刻度表：12 格，每 30°；0/90/180/270 为主刻度。 */
private fun precomputedTicks(): List<TickMark> = List(TICK_COUNT) { index ->
    val angle = index * TICK_STEP_DEG
    TickMark(angleDeg = angle.toFloat(), major = index % 3 == 0)
}

/** 量化步长（度）：罗盘重组粒度。 */
private const val QUANTIZE_STEP_DEG = 1.0

/** 刻度总数：360 / 30。 */
private const val TICK_COUNT = 12

/** 刻度步长（度）。 */
private const val TICK_STEP_DEG = 30f

/** 主刻度内缩量（px）。 */
private const val MAJOR_TICK_INSET = 7f

/** 次刻度内缩量（px）。 */
private const val MINOR_TICK_INSET = 4f

/** 北向指针尖端距外圈的内缩量（px）。 */
private const val POINTER_INSET = 3f

/** 北向指针底边宽度（px）。 */
private const val POINTER_WIDTH = 14f
