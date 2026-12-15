package io.legado.app.ui.map.globe.host

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.map.globe.GlobeTokens

/**
 * 图层开关六项 chips（契约 211 / F-12 的可见入口）——从 [GlobeScreenHost] 下沉独立成文。
 *
 * 〔承接哪一段〕原宿主内私有 [LayerChipRow] 组件与其关态 alpha 常量；宿主只在装配位置
 * 调一行 `LayerChipRow(toggles = host.layerToggles, modifier = …)`，开关状态仍由
 * [GlobeHostController.layerToggles] 持有，不在 chips 内复制状态。
 *
 * 〔为什么从宿主下沉〕D45 拆分基线机检把壳层职责限定为帧节拍 / 手势 / 顶栏闭环 / Sheet 挂载；
 * chips 是只读开关状态的纯展示子件，与壳层职责可干净切分，按同一拆分口径单列文件，避免
 * 专题与子件逻辑重新塞回宿主导致基线回潮。
 *
 * 〔视觉口径〕开：brandGold 字；关：textTertiary 再乘 0.38（与挂件禁用态同档，不新增色号）。
 * 每条热区高 48dp（§4.7.5 下限），间距 8dp；点击立即翻层，无二次确认——图层是可视化开关，
 * 不该有确认弹窗。
 *
 * 适用条件：[MapLayer.CONTOUR] / [MapLayer.SATELLITE] / [MapLayer.RIVER] 三层的像素归零要等
 * 快照 layerMask 字段（已登记共享层请求）；在那之前这三条 chip 仍可翻，状态与快照一致，
 * 只是画面差异要等 field 落地才可见——不做假接线（点了什么都不变比没有开关更糟，所以 chip 文字
 * 明确带「待接线」语义）。
 */
@Composable
internal fun LayerChipRow(
    toggles: MapLayerToggles,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MapLayer.entries.forEach { layer ->
            val on = toggles.isOn(layer)
            val wired = layer == MapLayer.POWER || layer == MapLayer.CITY || layer == MapLayer.ROUTE
            Box(
                modifier = Modifier
                    // 同壳顶栏口径：热区只设下限，字号放大时让它长高而不是裁字。
                    .heightIn(min = 48.dp)
                    .pointerInput(layer, on) { detectTapGestures { toggles.toggle(layer) } }
                    .semantics {
                        contentDescription = "图层${layer.label}·${if (on) "开" else "关"}" +
                            if (wired) "" else "·未接线"
                    },
                contentAlignment = Alignment.Center,
            ) {
                // 色弱可辨：开态额外压一条 2dp 暖金下划线（形状线索），关态无线；
                // 只靠 brandGold / textTertiary 两种色相区分，红绿色弱用户看不出差别。
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
internal const val DISABLED_CHIP_ALPHA: Float = 0.38f
