package io.legado.app.ci.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.material.FrostPanel
import io.legado.app.ui.components.material.MaterialTokens
import io.legado.app.ui.components.material.WarmGoldGlow
import io.legado.app.ui.components.material.paperGrain
import org.junit.Rule
import org.junit.Test

/**
 * 三层视觉材质 · Part A 快照帧（磨砂毛玻璃 / 暖金辉光 / 纸面颗粒）。
 *
 * 出帧口径：纯展示离屏组合，不起 ViewModel / Room / 网络 / 路由 / Context；材质组件形参只有
 * 配置与内容槽，夹具不接管手势。帧名由 Paparazzi 按 包名_类名_方法名 生成。
 *
 * 帧意图：
 *  - [frostPanelOverStripes]：高饱和彩色竖条背景上盖磨砂面板，证明背后内容是透见并被柔化的，
 *    而不是被一块不透明纯色整块遮住；
 *  - [warmGoldGlowHalo]：暖金辉光单独成帧，三层径向衰减可见，无硬边描边；
 *  - [paperGrainCloseup]：纸面颗粒特写，种子化逐像素噪点可见。
 */
class MaterialSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    @Test
    fun frostPanelOverStripes() {
        paparazzi.snapshot {
            Box(Modifier.fillMaxSize()) {
                // 彩色底：六条高饱和竖条，面板之下必须透出底色，不允许整块不透明盖住。
                Row(Modifier.fillMaxSize()) {
                    stripeColors.forEach { color ->
                        Box(Modifier.weight(1f).fillMaxSize().background(color))
                    }
                }
                FrostPanel(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(220.dp, 140.dp),
                ) {
                    BasicText(
                        text = "磨砂面板",
                        // 正文墨收口组件契约 ComponentTokens.textPrimary，弃用旧静态墨色 token
                        style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp),
                    )
                }
            }
        }
    }

    @Test
    fun warmGoldGlowHalo() {
        paparazzi.snapshot {
            Box(
                Modifier
                    .fillMaxSize()
                    // 绢帛页面底收口组件契约 ComponentTokens.bgPage，弃用旧静态纸色 token
                    .background(ComponentTokens.bgPage)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                WarmGoldGlow(Modifier.size(220.dp)) {
                    BasicText(
                        text = "暖金辉光",
                        // 正文墨收口组件契约 ComponentTokens.textPrimary，弃用旧静态墨色 token
                        style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp),
                    )
                }
            }
        }
    }

    @Test
    fun paperGrainCloseup() {
        paparazzi.snapshot {
            Box(
                Modifier
                    .fillMaxSize()
                    // 绢帛页面底收口组件契约 ComponentTokens.bgPage，弃用旧静态纸色 token
                    .background(ComponentTokens.bgPage)
                    .paperGrain(alpha = MaterialTokens.PAPER_GRAIN_ALPHA),
                contentAlignment = Alignment.TopStart,
            ) {
                Column(Modifier.padding(20.dp)) {
                    BasicText(
                        text = "纸面颗粒特写",
                        // 正文墨收口组件契约 ComponentTokens.textPrimary，弃用旧静态墨色 token
                        style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp),
                    )
                }
            }
        }
    }

    /** 竖条配色：全部回组件 token 单源，不在帧内联裸色值。 */
    private val stripeColors = listOf(
        ComponentTokens.brandGold,
        ComponentTokens.textAccent,
        ComponentTokens.stoneBlue,
        ComponentTokens.brandCopper,
        ComponentTokens.colorLink,
        ComponentTokens.textSecondary,
    )
}
