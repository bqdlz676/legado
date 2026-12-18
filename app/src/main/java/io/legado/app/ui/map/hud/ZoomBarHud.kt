package io.legado.app.ui.map.hud

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.motion.contract.springSpecFor
import kotlin.math.roundToInt

/**
 * 缩放条 HUD（MAP-HUD-01 独立成层 / MAP-LOD-01 标签层级显隐）。
 *
 * 〔分层断言〕纯 Compose 叠加层：不读 3D 渲染帧数据，档位 / 夹取 / LOD 标签全部由
 * [ZoomBarModel] 纯 JVM 口径给出；关闭 3D 层时本件仍可按入参独立显示（断言①），不参与 3D
 * 帧预算（断言②）。
 *
 * 〔kill switch〕显隐由外部 [visible] 控制；入参非法时模型回落默认全域，本件不抛异常、不遮地图。
 *
 * 〔交互口径〕放大 / 缩小各一件触控按钮，热区高不低于全站最小触控档；轨道点按可直达档位；
 * 按压反馈走 PRESS 弹簧档（[springSpecFor]），reduce-motion 下弹簧退瞬时档。无 emoji 图标，
 * 加减以排印字符表达。
 *
 * 预留：图例 LegendHud、罗盘 CompassHud 不在本批，槽位与预算见 [HudControlBudget]。
 */
@Composable
internal fun ZoomBarHud(
    zoom: Int,
    visible: Boolean,
    modifier: Modifier = Modifier,
    minZoom: Int = ZoomBarModel.MIN_ZOOM,
    maxZoom: Int = ZoomBarModel.MAX_ZOOM,
    reduceMotion: Boolean = false,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomTo: (Int) -> Unit,
) {
    // kill switch：外部隐藏即不挂载节点，不占位、不遮地图。
    if (!visible) return

    val clamped = ZoomBarModel.clampZoom(zoom, minZoom, maxZoom)
    val fraction = ZoomBarModel.fraction(clamped, minZoom, maxZoom)
    val lodLabel = ZoomBarModel.lodLabel(clamped)

    Column(
        modifier = modifier
            .width(ComponentTokens.spaceXl.times(3))
            .background(
                color = ComponentTokens.bgSurface,
                shape = RoundedCornerShape(ComponentTokens.pillRadius),
            )
            .padding(ComponentTokens.spaceXs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
    ) {
        ZoomControlButton(
            glyph = ZOOM_OUT_GLYPH,
            description = "地图缩小一档",
            reduceMotion = reduceMotion,
            onClick = onZoomOut,
        )

        // LOD 标签按层级显隐：模型返回 null 时不挂载标签节点。
        if (lodLabel != null) {
            BasicText(
                text = lodLabel,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
        }

        // 档位轨道：金漆进度 + 茶褐余段；点按位置换算目标档位，回调给壳层。
        Box(
            Modifier
                .fillMaxWidth()
                .height(ComponentTokens.thumbRadius.times(2))
                .pointerInput(minZoom, maxZoom) {
                    detectTapGestures { offset ->
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val fractionTap = (offset.x / width).coerceIn(0f, 1f)
                        val target = (minZoom + fractionTap * (maxZoom - minZoom)).roundToInt()
                        onZoomTo(ZoomBarModel.clampZoom(target, minZoom, maxZoom))
                    }
                },
        ) {
            Row(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .weight(maxOf(fraction, 0f))
                        .background(ComponentTokens.brandGold),
                )
                Box(
                    Modifier
                        .weight(maxOf(1f - fraction, 0f))
                        .background(ComponentTokens.colorDivider),
                )
            }
        }

        ZoomControlButton(
            glyph = ZOOM_IN_GLYPH,
            description = "地图放大一档",
            reduceMotion = reduceMotion,
            onClick = onZoomIn,
        )
    }
}

/**
 * 缩放条单按钮：按压 / 悬停反馈走组件库 accentOverlay 透明度档，缩放回弹走 PRESS 弹簧。
 * 热区高取全站最小触控档 48dp（既有地图 chips / 底栏同口径，组件库暂无对应间距槽）。
 */
@Composable
private fun ZoomControlButton(
    glyph: String,
    description: String,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    var hovered by remember { mutableStateOf(false) }
    val overlayAlpha = ComponentTokens.accentOverlay(pressed, hovered)
    val spec = springSpecFor(MOTION_PRESS, reduceMotion)
    val scale by animateFloatAsState(
        targetValue = if (pressed) PRESSED_SCALE else 1f,
        animationSpec = spring(dampingRatio = spec.dampingRatio, stiffness = spec.stiffness),
        label = "zoom-control-scale",
    )

    Box(
        modifier = Modifier
            .heightIn(min = MinTouchDp)
            .background(
                color = ComponentTokens.brandGold.copy(alpha = overlayAlpha),
                shape = RoundedCornerShape(ComponentTokens.chipRadius),
            )
            .pointerInput(onClick) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            PointerEventType.Enter -> hovered = true
                            PointerEventType.Exit -> {
                                hovered = false
                                pressed = false
                            }
                            PointerEventType.Press -> pressed = true
                            PointerEventType.Release -> {
                                if (pressed) {
                                    pressed = false
                                    onClick()
                                }
                            }
                            else -> pressed = false
                        }
                    }
                }
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = glyph,
            style = TextStyle(
                // 浅底上金色文字取 R60 加深金变体（brandGoldDeep），对比度 4.99:1 达 4.5:1 档；
                // 纯金 brandGold 只用于形状装饰与按压覆盖层，不当文字色。
                color = ComponentTokens.brandGoldDeep,
                fontSize = 16.sp,
                fontFamily = FontFamily.Serif,
            ),
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        )
    }
}

/** 最小触控档 48dp：全站既有 a11y 口径，组件库暂未提供对应尺寸槽。 */
private val MinTouchDp = 48.dp

/** 按下缩放倍率：克制档，不做大尺寸压动。 */
private const val PRESSED_SCALE = 0.97f

/** 缩小排印字符（U+2212 减号，非 emoji）。 */
private const val ZOOM_OUT_GLYPH = "−"

/** 放大排印字符（加号，非 emoji）。 */
private const val ZOOM_IN_GLYPH = "+"

/** 按压反馈动效档名：回 MotionSpec PRESS 单源。 */
private const val MOTION_PRESS = "PRESS"
