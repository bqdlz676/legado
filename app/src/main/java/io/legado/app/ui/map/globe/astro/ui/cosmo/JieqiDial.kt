package io.legado.app.ui.map.globe.astro.ui.cosmo

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.astro.cosmo.CosmoParams
import io.legado.app.ui.map.globe.astro.cosmo.CosmoState
import io.legado.app.ui.map.globe.astro.cosmo.CosmoWidgetPhase
import io.legado.app.ui.map.globe.astro.cosmo.HOVER_GLOW_SCALE
import io.legado.app.ui.map.globe.astro.cosmo.Jieqi
import io.legado.app.ui.map.globe.astro.layer.CosmoGeometry
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * 节气盘（道相右下拇指区主控；冲突 14 第 1 条）。
 *
 * 〔两套语义不混用〕拖拽过程指针连续跟手（纬度轴连续 φ）；松手吸附到最近节气刻度（离散落点）；
 * 中央轻点回到实时时刻。卦条是刻度件、连续推进，不在本盘内复用吸附规则。
 *
 * 〔规格锚点〕盘径 ≥96dp（§4.2.6）；外圈节气刻字 / 中央名 14sp（字号下限）；中央轻点热区 48dp；
 * 吸附弹簧复用卡片基座弹簧参数（250ms 量级，§4.7.4）；颜色只引 [GlobeTokens] token（§4.3）。
 *
 * 〔四态〕悬停：辉光半径按 [HOVER_GLOW_SCALE] 放大；按下：整体 alpha 降到 0.86
 * 且指针加粗；禁用：alpha 0.38、手势完全不挂（结构保证，不靠回调判空）、语义标注 disabled。
 *
 * @param state 当前道相状态；null = 未入道相，盘体不渲染（零残留，冲突 13）。
 * @param enabled 是否可交互；降级 / 推演只读阶段置 false 时不吃掉任何手势。
 * @param onSnapToJieqi 松手吸附到最近节气刻度后的回调（宿主据此推演时刻）。
 * @param onResetToLive 中央轻点：回到系统实时时刻。
 */
@Composable
fun JieqiDial(
    state: CosmoState?,
    onSnapToJieqi: (Jieqi.Jieqi) -> Unit,
    onResetToLive: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    if (state == null) return

    // 拖拽中的连续黄经；null = 未拖拽，指针跟随实时 state（连续读数不吸附）。
    var draggedLon by remember { mutableStateOf<Double?>(null) }

    val interaction = rememberCosmoInteraction()
    val phase = rememberCosmoPhase(enabled, interaction)
    val phaseAlpha = phase.alpha()

    val shownLon = draggedLon ?: state.solarLongitudeDeg
    val snapped = CosmoGeometry.snapToJieqi(shownLon)
    val targetDeg = CosmoGeometry.longitudeToDialDeg(shownLon)

    // 吸附回弹：复用卡片基座同一弹簧（250ms 量级），不另造动效时长档（§4.7.4）。
    val animatedDeg by animateFloatAsState(
        targetValue = targetDeg.toFloat(),
        animationSpec = spring(
            dampingRatio = CardTokens.cardSpringDamping,
            stiffness = CardTokens.cardSpringStiffness,
        ),
        label = "jieqiDialPointer",
    )

    // 禁用态不挂任何手势修饰：drag 分支也随之不挂，点击穿透给下层（结构保证）。
    val dragModifier = if (enabled) {
        Modifier.pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { offset ->
                    draggedLon = CosmoGeometry.dialDegToLongitude(dialDegOf(offset, size))
                },
                onDrag = { change, _ ->
                    draggedLon = CosmoGeometry.dialDegToLongitude(dialDegOf(change.position, size))
                },
                onDragEnd = {
                    // 松手吸附：离散落点回调宿主；拖拽连续态清空，指针回到实时 / 吸附落点。
                    onSnapToJieqi(CosmoGeometry.snapToJieqi(draggedLon ?: state.solarLongitudeDeg))
                    draggedLon = null
                },
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .size(CosmoParams.PANEL_MIN_DIAMETER_DP.dp)
            .cosmoInteractive(interaction, enabled, onClick = onResetToLive)
            .then(dragModifier)
            .semantics {
                contentDescription = "节气盘·${snapped.name}·${phase.label()}"
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(CosmoParams.PANEL_MIN_DIAMETER_DP.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = minOf(cx, cy) * 0.82f
            val glowScale = if (phase == CosmoWidgetPhase.HOVER) HOVER_GLOW_SCALE else 1f

            // 辉光底盘：colorGlow 暖金辉光（§4.3 第 2 条直射点同色族）；悬停放大半径、整体 alpha 随四态。
            drawCircle(
                color = Color(GlobeTokens.colorGlow).copy(alpha = phaseAlpha),
                center = Offset(cx, cy),
                radius = radius * glowScale,
            )

            // 外圈环：非当令灰褐描边 2dp（回归线线宽同档 ≤2dp，§4.2.3）。
            drawCircle(
                color = Color(GlobeTokens.textTertiary).copy(
                    alpha = CosmoParams.ANCHOR_ALPHA_DORMANT * phaseAlpha,
                ),
                center = Offset(cx, cy),
                radius = radius,
                style = Stroke(width = 2f),
            )

            // 四正刻度：上夏至、下冬至、左秋分、右春分（冲突 14 第 3 条锚点口径）。
            tickAngles.forEach { deg ->
                val rad = deg * PI / 180.0
                // 角度三角函数全程保留 Double 精度；仅 Offset 坐标终点收窄为 Float，避免节气黄经被截精度。
                val inner = Offset(
                    (cx + radius * 0.70 * sin(rad)).toFloat(),
                    (cy - radius * 0.70 * cos(rad)).toFloat(),
                )
                val outer = Offset(
                    (cx + radius * 0.92 * sin(rad)).toFloat(),
                    (cy - radius * 0.92 * cos(rad)).toFloat(),
                )
                drawLine(
                    color = Color(GlobeTokens.textTertiary).copy(alpha = phaseAlpha),
                    start = inner,
                    end = outer,
                    strokeWidth = 2f,
                )
            }

            // 指针：brandGold 暖金；拖拽连续跟手，松手吸附走弹簧回弹；按下态加粗即时反馈。
            val pointerWidth = if (phase == CosmoWidgetPhase.PRESSED) 3.5f else 2.5f
            val pointerRad = animatedDeg * PI / 180.0
            val pointerEnd = Offset(
                (cx + radius * 0.70 * sin(pointerRad)).toFloat(),
                (cy - radius * 0.70 * cos(pointerRad)).toFloat(),
            )
            drawLine(
                color = Color(GlobeTokens.brandGold).copy(alpha = phaseAlpha),
                start = Offset(cx, cy),
                end = pointerEnd,
                strokeWidth = pointerWidth,
            )
            drawCircle(
                color = Color(GlobeTokens.brandGold).copy(alpha = phaseAlpha),
                center = Offset(cx, cy),
                radius = 4f,
            )
        }

        // 中央节气名 14sp；中央轻点热区整盘 ≥48dp（§4.2.6）。
        BasicText(
            text = snapped.name,
            style = TextStyle(
                color = Color(GlobeTokens.brandGold).copy(alpha = phaseAlpha),
                fontSize = CosmoParams.GUA_LABEL_FONT_SP.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}

/** 指针角 → 盘心极角：0° 盘顶（夏至），顺时针计量；与 [CosmoGeometry.longitudeToDialDeg] 同口径。 */
private fun dialDegOf(offset: Offset, size: IntSize): Double {
    val cx = size.width / 2.0
    val cy = size.height / 2.0
    return atan2(offset.x - cx, cy - offset.y) * 180.0 / PI
}

/** 四正刻度角：上 0°（夏至 90°）、右 90°（春分 0°）、下 180°（冬至 270°）、左 270°（秋分 180°）。 */
private val tickAngles: List<Double> = listOf(0.0, 90.0, 180.0, 270.0)
