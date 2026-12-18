package io.legado.app.ui.map.hud

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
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
 * 〔重组口径〕方位角先经 [CompassModel.quantized] 量化，由 [derivedStateOf] 派生：只有量化
 * 档位变化才触发重组；刻度数组在 [remember] 内预计算，绘制回调里不分配新对象。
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

    // 量化状态：1° 一档；量化值不变则不重组，规避每帧随相机抖动重绘。
    val quantized by remember {
        derivedStateOf { CompassModel.quantized(bearingDeg, QUANTIZE_STEP_DEG) }
    }
    val direction = CompassModel.direction(quantized)

    // 预计算刻度：12 格每 30°，正方位（0/90/180/270）为主刻度；数组只建一次。
    val ticks = remember { precomputedTicks() }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            modifier = Modifier.size(ComponentTokens.spaceXl.times(3)),
        ) {
            val center = center
            val radius = size.minDimension / 2f
            val ringStroke = ComponentTokens.borderWidth.toPx()

            // 刻度盘随方位角反向旋转；指针与外圈朝向保持固定。
            rotate(degrees = -quantized.toFloat(), pivot = center) {
                drawCircle(
                    color = ComponentTokens.colorDivider,
                    radius = radius,
                    center = center,
                    style = Stroke(width = ringStroke),
                )
                if (showTicks) {
                    ticks.forEach { tick ->
                        // 0° 指向正北（画布上方），角度顺时针，故先偏置 -90°。
                        val angleRad = Math.toRadians(tick.angleDeg - 90.0)
                        val inner = radius - if (tick.major) MAJOR_TICK_INSET else MINOR_TICK_INSET
                        val outer = radius - ringStroke
                        val start = Offset(
                            center.x + cos(angleRad) * inner,
                            center.y + sin(angleRad) * inner,
                        )
                        val end = Offset(
                            center.x + cos(angleRad) * outer,
                            center.y + sin(angleRad) * outer,
                        )
                        drawLine(
                            color = if (tick.major) ComponentTokens.brandGoldDeep
                            else ComponentTokens.textTertiary,
                            start = start,
                            end = end,
                            strokeWidth = ringStroke,
                        )
                    }
                }
            }

            // 北向指针：固定朝上的暖金三角，不随盘旋转。
            val tipY = center.y - radius + POINTER_INSET
            val pointerPath = Path().apply {
                moveTo(center.x, tipY)
                lineTo(center.x - POINTER_WIDTH / 2f, center.y)
                lineTo(center.x + POINTER_WIDTH / 2f, center.y)
                close()
            }
            drawPath(pointerPath, ComponentTokens.brandGold)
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
