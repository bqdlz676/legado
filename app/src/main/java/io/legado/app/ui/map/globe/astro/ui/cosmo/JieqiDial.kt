package io.legado.app.ui.map.globe.astro.ui.cosmo

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.motion.rememberReduceMotion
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
 * @param state 当前道相状态；null = 未入道相，盘体不渲染（零残留，冲突 13）。
 * @param enabled 是否可交互；禁用态不挂拖拽/轻点，手势穿透给底图。
 * @param onSnapToJieqi 松手吸附到最近节气刻度后的回调（宿主据此推演时刻）。
 * @param onResetToLive 中央轻点：回到系统实时时刻。
 */
@Composable
fun JieqiDial(
    state: CosmoState?,
    enabled: Boolean = true,
    onSnapToJieqi: (Jieqi.Jieqi) -> Unit,
    onResetToLive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state == null) return
    val interaction = rememberCosmoInteraction()
    val phase = rememberCosmoPhase(enabled = enabled, source = interaction)
    val hovered = phase == CosmoWidgetPhase.HOVER

    // 拖拽中的连续黄经；null = 未拖拽，指针跟随实时 state（连续读数不吸附）。
    var draggedLon by remember { mutableStateOf<Double?>(null) }

    val shownLon = draggedLon ?: state.solarLongitudeDeg
    val snapped = CosmoGeometry.snapToJieqi(shownLon)
    val targetDeg = CosmoGeometry.longitudeToDialDeg(shownLon)
    val reduceMotion = rememberReduceMotion()

    // 松手吸附回弹：拖拽跟随 / 离纸回弹走浮起档（InkMotion.liftSpring），不另造动效时长档（§4.7.4）。
    val animatedDeg by animateFloatAsState(
        targetValue = targetDeg.toFloat(),
        animationSpec = InkMotion.liftSpring<Float>(reduceMotion),
        label = "jieqiDialPointer",
    )

    Box(
        modifier = modifier
            .size(CosmoParams.PANEL_MIN_DIAMETER_DP.dp)
            .cosmoInteractive(interaction, enabled)
            .alpha(phase.alpha())
            .semantics {
                contentDescription = "节气盘·${snapped.name}·${phase.label()}"
                if (!enabled) disabled()
            }
            .then(
                // 禁用手势只在结构层摘掉：回调里判 enabled 仍会吃掉点击，下层就收不到了。
                if (enabled) {
                    Modifier
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { onResetToLive() })
                        }
                        .pointerInput(Unit) {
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
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(CosmoParams.PANEL_MIN_DIAMETER_DP.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = minOf(cx, cy) * 0.82f

            // 辉光底盘：colorGlow 暖金辉光（§4.3 第 2 条直射点同色族）；悬停时半径放大 HOVER_GLOW_SCALE。
            drawCircle(
                color = Color(GlobeTokens.colorGlow),
                center = Offset(cx, cy),
                radius = if (hovered) radius * HOVER_GLOW_SCALE else radius,
            )

            // 外圈环：非当令灰褐描边 2dp（回归线线宽同档 ≤2dp，§4.2.3）。
            drawCircle(
                color = Color(GlobeTokens.textTertiary).copy(alpha = CosmoParams.ANCHOR_ALPHA_DORMANT),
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
                    color = Color(GlobeTokens.textTertiary),
                    start = inner,
                    end = outer,
                    strokeWidth = 2f,
                )
            }

            // 指针：brandGold 暖金；拖拽连续跟手，松手吸附走弹簧回弹。
            val pointerRad = animatedDeg * PI / 180.0
            val pointerEnd = Offset(
                (cx + radius * 0.70 * sin(pointerRad)).toFloat(),
                (cy - radius * 0.70 * cos(pointerRad)).toFloat(),
            )
            drawLine(
                color = Color(GlobeTokens.brandGold),
                start = Offset(cx, cy),
                end = pointerEnd,
                strokeWidth = 2.5f,
            )
            drawCircle(
                color = Color(GlobeTokens.brandGold),
                center = Offset(cx, cy),
                radius = 4f,
            )
        }

        // 中央节气名 14sp；中央轻点热区整盘 ≥48dp（§4.2.6）。
        BasicText(
            text = snapped.name,
            style = TextStyle(
                color = Color(GlobeTokens.brandGold),
                fontSize = CosmoParams.GUA_LABEL_FONT_SP.sp,
                fontFamily = InkFonts.composeFamily,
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
