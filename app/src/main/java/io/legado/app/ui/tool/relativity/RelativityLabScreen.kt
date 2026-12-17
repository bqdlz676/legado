package io.legado.app.ui.tool.relativity

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkDivider

/**
 * 相对论实验室主页（R2 交接单第二节第 4 条）。
 *
 * 页面分区：顶栏 → 双曲线画布（狭义 / 广义 + 临界点呼吸光晕）→ 高度滑杆 → 当前读数 →
 * 锚点快选 → 双钟并排演示 → 晶振 / 相对论分栏 → 四段讲法条。
 * 所有数值回源 [RelativityLabSnapshot]（lab.json / derivation.json / observer_runtime.json），
 * 本页不另算物理量；滑杆拖动只改选高，不取公式复算。
 */
@Composable
fun RelativityLabScreen(data: RelativityLabSnapshot, onBack: () -> Unit) {
    // 默认停在 GPS 锚点高度；锚点缺省回落量程中点。
    val defaultAltitude = data.anchors.firstOrNull { it.id == "gps" }?.altitudeKm
        ?: ((data.altitudeMinKm + data.altitudeMaxKm) / 2.0)
    var altitudeKm by remember { mutableStateOf(defaultAltitude) }

    Column(
        modifier = Modifier.fillMaxSize().background(ComponentTokens.bgPage),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LabTopBar(onBack = onBack)

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RelativityLabCurveChart(data = data, altitudeKm = altitudeKm)

            LabHeightSlider(
                data = data,
                altitudeKm = altitudeKm,
                onAltitude = { altitudeKm = it },
            )

            LabReadoutRow(data = data, altitudeKm = altitudeKm)

            LabAnchorChips(data = data, onSelect = { altitudeKm = it })

            LabDualClockCard(data = data, altitudeKm = altitudeKm)

            LabSeparationCard(data = data)

            LabStageStrip(data = data)
        }
    }
}

/** 顶栏：返回 + 标题；返回触达区外扩到 48dp 下限。 */
@Composable
private fun LabTopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = "‹",
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            ),
            modifier = Modifier
                .clickable(onClick = onBack)
                .size(ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
                .padding(end = 12.dp),
        )
        BasicText(
            text = "相对论实验室",
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 18.sp,
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            ),
        )
    }
}

/** 高度滑杆：200–42000 km，拖动 / 点按回调节点；触达区 ≥48dp。 */
@Composable
private fun LabHeightSlider(
    data: RelativityLabSnapshot,
    altitudeKm: Double,
    onAltitude: (Double) -> Unit,
) {
    var trackWidth by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    val min = data.altitudeMinKm
    val max = data.altitudeMaxKm
    val safeMax = (max - min).coerceAtLeast(1.0)
    val fraction = ((altitudeKm - min) / safeMax).toFloat().coerceIn(0f, 1f)

    fun altitudeFromX(x: Float): Double {
        if (trackWidth <= 0) return altitudeKm
        return min + (x / trackWidth.toFloat()).coerceIn(0f, 1f) * safeMax
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "轨道高度",
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            BasicText(
                text = String.format("%.1f km", altitudeKm),
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
                .onSizeChanged { trackWidth = it.width }
                .pointerInput(min, max) {
                    detectTapGestures { offset ->
                        onAltitude(altitudeFromX(offset.x))
                    }
                }
                .pointerInput(min, max) {
                    detectHorizontalDragGestures { change, _ ->
                        onAltitude(altitudeFromX(change.position.x))
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            // 轨道底线。
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(ComponentTokens.colorDivider),
            )
            // 已选段（暖金）。
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(ComponentTokens.brandGold),
            )
            // 临界点刻度（3189.069 km）。
            if (data.criticalAltitudeKm.isFinite() && data.criticalAltitudeKm in min..max) {
                val criticalFraction = ((data.criticalAltitudeKm - min) / safeMax).toFloat()
                Box(
                    Modifier
                        .padding(start = with(density) { (criticalFraction * trackWidth).toDp() })
                        .size(width = 2.dp, height = 14.dp)
                        .background(ComponentTokens.textAccent),
                )
            }
            // 拇指。
            Box(
                Modifier
                    .padding(start = with(density) { (fraction * trackWidth).toDp() })
                    .size(16.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(ComponentTokens.brandGold),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            BasicText(
                text = String.format("%.0f km", min),
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 11.sp),
            )
            BasicText(
                text = "临界 %.3f km".format(data.criticalAltitudeKm),
                style = TextStyle(color = ComponentTokens.textAccent, fontSize = 11.sp),
            )
            BasicText(
                text = String.format("%.0f km", max),
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 11.sp),
            )
        }
    }
}

/** 当前读数三 tile：狭义（朱砂）/ 广义（暖金）/ 净差（墨色）；数值经内核表内插值。 */
@Composable
private fun LabReadoutRow(data: RelativityLabSnapshot, altitudeKm: Double) {
    val sr = data.curve.srAt(altitudeKm)
    val gr = data.curve.grAt(altitudeKm)
    val net = data.curve.netAt(altitudeKm)
    val vOverC = data.curve.speedRatioAt(altitudeKm)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ReadTile(
            label = "狭义 · 动钟变慢",
            value = formatSigned(sr),
            unit = "μs/日",
            accent = ComponentTokens.textAccent,
            modifier = Modifier.weight(1f),
        )
        ReadTile(
            label = "广义 · 引力变快",
            value = formatSigned(gr),
            unit = "μs/日",
            accent = ComponentTokens.brandGold,
            modifier = Modifier.weight(1f),
        )
        ReadTile(
            label = "净钟差",
            value = formatSigned(net),
            unit = "μs/日",
            accent = ComponentTokens.textPrimary,
            modifier = Modifier.weight(1f),
        )
    }

    Spacer(Modifier.height(4.dp))
    BasicText(
        text = "速度比 v/c = ${String.format("%.3e", vOverC)}；数值回源 lab.json 96 点扫描，表内线性插值。",
        style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 11.sp, fontFamily = InkFonts.composeFamily),
    )
}

/** 单枚读数 tile。 */
@Composable
private fun ReadTile(
    label: String,
    value: String,
    unit: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(ComponentSystemParams.RADIUS_CARD_DP.dp))
            .background(ComponentTokens.bgSurface)
            .border(1.dp, ComponentTokens.colorDivider, RoundedCornerShape(ComponentSystemParams.RADIUS_CARD_DP.dp))
            .padding(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicText(
                text = label,
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 12.sp, fontFamily = InkFonts.composeFamily),
            )
            BasicText(
                text = value,
                style = TextStyle(
                    color = accent,
                    fontSize = 17.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            BasicText(
                text = unit,
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 11.sp),
            )
        }
    }
}

/** 三端点锚点快选（ISS / GPS / GEO）；点按滑杆跳到该锚点高度。 */
@Composable
private fun LabAnchorChips(data: RelativityLabSnapshot, onSelect: (Double) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        data.anchors.forEach { anchor ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(ComponentSystemParams.RADIUS_BUTTON_DP.dp))
                    .border(1.dp, ComponentTokens.brandGold, RoundedCornerShape(ComponentSystemParams.RADIUS_BUTTON_DP.dp))
                    .clickable { onSelect(anchor.altitudeKm) }
                    .padding(
                        horizontal = 14.dp,
                        vertical = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp / 2,
                    ),
            ) {
                Column {
                    BasicText(
                        text = anchor.id,
                        style = TextStyle(
                            color = ComponentTokens.textPrimary,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    BasicText(
                        text = String.format("%.0f km", anchor.altitudeKm),
                        style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 11.sp),
                    )
                }
            }
        }
    }
}

/** 四段讲法条：derivation.json 原样搬运，作参照口径，不构成第二套数。 */
@Composable
private fun LabStageStrip(data: RelativityLabSnapshot) {
    if (data.stages.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        InkDivider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            data.stages.forEach { stage ->
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    BasicText(
                        text = stage.symbol,
                        style = TextStyle(
                            color = ComponentTokens.brandGold,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    BasicText(
                        text = stage.title,
                        style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 10.sp, fontFamily = InkFonts.composeFamily),
                    )
                    BasicText(
                        text = "${formatSigned(stage.valueUsPerDay)} μs/日",
                        style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace),
                    )
                }
            }
        }
    }
}

/** 带符号四位小数；零值落 0.0000。 */
internal fun formatSigned(value: Double): String =
    if (!value.isFinite()) "—" else String.format("%+.4f", value)
