package io.legado.app.ui.map.globe.host

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.map.globe.GlobeTokens

/**
 * 图层开关 chips 陈列（契约 211 / F-12 的可见入口，D45 之后从 [GlobeScreenHost] 下沉）。
 *
 * 〔职责〕只读 [toggles] 真源、点击翻层，按接线状态拼读屏语义；不把开关状态复制进本地
 * remember——切视图 / 重组都不会出现「chip 说开着、快照里已经关掉」的双真值。
 *
 * 〔不负责〕不画球、不读快照层门、不决定图标与配色之外的视图；开关真源在
 * [GlobeHostController.layerToggles]，本件不持有状态、不做二次确认弹窗。
 *
 * 〔视觉口径〕开：brandGold 字；关：textTertiary 再乘 [DISABLED_CHIP_ALPHA]（与挂件禁用态同档，
 * 不新增色号）。每条热区高 48dp（§4.7.5 下限），间距 8dp；点击立即翻层。
 *
 * 适用条件：[MapLayer.RIVER] / [MapLayer.CONTOUR] / [MapLayer.SATELLITE] 三层的像素归零要等
 * 快照 layerMask 字段（已登记共享层请求）；在那之前这三条 chip 仍可翻，状态与快照一致，
 * 只是画面差异要等 field 落地才可见——不做假接线（点了什么都不变比没有开关更糟，所以 chip 文字
 * 明确带「未接线」语义）。
 *
 * 〔大气 / 云层〕可见性门已进快照（atmosVisible / cloudVisible），两枚 chip 可点：点击翻同一开关真源，
 * 下一帧 apply 投影进快照，EarthGlobePass 渲染门读到；图标取 [GlobeLayerIcons] 映射。
 */
@Composable
internal fun GlobeLayerChipRow(
    toggles: MapLayerToggles,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MapLayer.entries.forEach { layer ->
            val on = toggles.isOn(layer)
            // 已接像素归零 / 可见性门的层：疆域 / 城池 / 行军路线 / 大气 / 云层；河流 / 等高线 / 卫星底图仍待快照 layerMask。
            val wired = layer == MapLayer.POWER || layer == MapLayer.CITY || layer == MapLayer.ROUTE ||
                layer == MapLayer.ATMOSPHERE || layer == MapLayer.CLOUD
            val iconRes = GlobeLayerIcons.iconFor(layer)
            Box(
                modifier = Modifier
                    // 同壳顶栏口径：热区只设下限，字号放大时让它长高而不是裁字。
                    .heightIn(min = 48.dp)
                    .pointerInput(layer, on) { detectTapGestures { toggles.toggle(layer) } }
                    .semantics {
                        contentDescription = "图层${layer.label}·${if (on) "开" else "关"}" +
                            when {
                                wired -> ""
                                else -> "·未接线"
                            }
                    },
                contentAlignment = Alignment.Center,
            ) {
                // 色弱可辨：开态额外压一条 2dp 暖金下划线（形状线索），关态无线；
                // 只靠 brandGold / textTertiary 两种色相区分，红绿色弱用户看不出差别。
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (iconRes != null) {
                        Image(
                            painter = painterResource(iconRes),
                            colorFilter = ColorFilter.tint(
                                Color(if (on) GlobeTokens.brandGold else GlobeTokens.textTertiary)
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    BasicText(
                        text = layer.label,
                        style = TextStyle(
                            color = if (on) {
                                Color(GlobeTokens.brandGold)
                            } else {
                                Color(GlobeTokens.textTertiary).copy(alpha = DISABLED_CHIP_ALPHA)
                            },
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                    Box(
                        Modifier
                            .width(if (on) 16.dp else 0.dp)
                            .height(2.dp)
                            .background(if (on) Color(GlobeTokens.brandGold) else Color.Transparent),
                    )
                }
            }
        }
    }
}

/** 关态 chip 的 alpha：与挂件禁用态同一档（0.38），二十处开关看起来才是一套东西。 */
private const val DISABLED_CHIP_ALPHA: Float = 0.38f
