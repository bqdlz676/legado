package io.legado.app.ci.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicText
import androidx.compose.animation.core.SpringSpec
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.material.BackdropFrostPanel
import io.legado.app.ui.components.material.FrostPanel
import io.legado.app.ui.components.motion.InkMotion
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 效果层闭合 · Part A 快照帧（EF）。
 *
 * 出帧口径：纯展示离屏组合，不起 ViewModel / Room / 网络 / 路由 / Context；夹具不接管手势。
 * 帧名由 Paparazzi 按 包名_类名_方法名 生成。
 *
 * 磨砂三帧：
 *  - [frostCardOverStripes]：卡片面 surface 磨砂（[FrostPanel]）压在高饱和竖条背板上；
 *  - [frostPanelBackdropCopy]：[BackdropFrostPanel] 显式 backdrop 槽，背景副本在面板形状内被
 *    高斯柔化，前景文字独立图层保持锐利；
 *  - [frostFullscreenSurface]：满幅背板磨砂，backdrop 槽铺满整面，内容居中。
 *
 * spring 三档：[InkMotion.pressSpring] / [InkMotion.revealSpring] / [InkMotion.sheetSpring]
 * 各取 t=0.5 中段值喂镜像件，断言中段严格落在 (0,1)，证明曲线存在中间态而非首尾硬切。
 *
 * 快照降级：layoutlib 不执行 RenderEffect 高斯，帧内模糊层不生效；分层半透底 + 颗粒承担磨砂
 * 观感，真机模糊不在帧内断言。弹簧中段为测试侧解析解估算，生产曲线以 Compose 运行时求值为准。
 */
class EffectClosureSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    private val half = 0.5f

    // ── 磨砂三帧 ──────────────────────────────────────────────────────────

    @Test
    fun frostCardOverStripes() {
        paparazzi.snapshot {
            Box(Modifier.fillMaxSize()) {
                StripesBackdrop()
                FrostPanel(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(200.dp, 110.dp),
                ) {
                    BasicText(
                        text = "卡片磨砂",
                        // 正文墨收口组件契约 ComponentTokens.textPrimary，弃用旧静态墨色 token
                        style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 15.sp),
                    )
                }
            }
        }
    }

    @Test
    fun frostPanelBackdropCopy() {
        paparazzi.snapshot {
            Box(Modifier.fillMaxSize()) {
                StripesBackdrop()
                BackdropFrostPanel(
                    backdrop = { StripesBackdrop() },
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(220.dp, 140.dp),
                ) {
                    BasicText(
                        text = "背板磨砂",
                        // 正文墨收口组件契约 ComponentTokens.textPrimary，弃用旧静态墨色 token
                        style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp),
                    )
                }
            }
        }
    }

    @Test
    fun frostFullscreenSurface() {
        paparazzi.snapshot {
            BackdropFrostPanel(
                backdrop = { StripesBackdrop() },
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    BasicText(
                        text = "满幅绢帛面",
                        // 正文墨收口组件契约 ComponentTokens.textPrimary，弃用旧静态墨色 token
                        style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 18.sp),
                    )
                }
            }
        }
    }

    // ── spring 三档中段帧 ─────────────────────────────────────────────────

    @Test
    fun pressSpringMiddleFrame() {
        val spring = InkMotion.pressSpring<Float>()
        val mid = springMiddleValue(spring, half)
        assertTrue("press 弹簧中段应在 0~1 之间，实际 $mid", mid in 0.02f..0.98f)
        paparazzi.snapshot { SpringStage("press", mid) }
    }

    @Test
    fun revealSpringMiddleFrame() {
        val spring = InkMotion.revealSpring<Float>()
        val mid = springMiddleValue(spring, half)
        assertTrue("reveal 弹簧中段应在 0~1 之间，实际 $mid", mid in 0.02f..0.98f)
        paparazzi.snapshot { SpringStage("reveal", mid) }
    }

    @Test
    fun sheetSpringMiddleFrame() {
        val spring = InkMotion.sheetSpring<Float>()
        val mid = springMiddleValue(spring, half)
        assertTrue("sheet 弹簧中段应在 0~1 之间，实际 $mid", mid in 0.02f..0.98f)
        paparazzi.snapshot { SpringStage("sheet", mid) }
    }

    // ── 测试侧求值镜像 ─────────────────────────────────────────────────

    /**
     * 弹簧在半程的响应值（0→1）。欠阻尼解析解：
     * x(t) = 1 - e^(-d·ω·t)·(cos(ωd·t) + d·ω/ωd·sin(ωd·t))；
     * 1% 收敛带时长 τ ≈ ln(100)/(d·ω)，半程取 t = 0.5·τ。
     */
    private fun springMiddleValue(spec: SpringSpec<Float>, fraction: Float): Float {
        val omega = sqrt(spec.stiffness)
        val d = spec.dampingRatio
        val settleSec = ln(100.0) / (d * omega)
        val t = fraction * settleSec
        if (d >= 1f) {
            val e = exp(-omega * t)
            return (1f - (1f + omega * t) * e).toFloat().coerceIn(0f, 1f)
        }
        val damped = omega * sqrt(1f - d * d)
        val envelope = exp(-d * omega * t)
        val x = 1f - envelope * (cos(damped * t) + (d * omega / damped) * sin(damped * t))
        return x.toFloat().coerceIn(0f, 1f)
    }

    @Composable
    private fun StripesBackdrop() {
        Row(Modifier.fillMaxSize()) {
            stripeColors.forEach { color ->
                Box(Modifier.weight(1f).fillMaxSize().background(color))
            }
        }
    }

    @Composable
    private fun SpringStage(label: String, mid: Float) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(BgPage)
                .padding(24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                "起点" to 0f,
                "中段 t=.5" to mid,
                "落点" to 1f,
            ).forEach { (stageLabel, p) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .graphicsLayer {
                                val scale = 0.97f + 0.03f * p
                                scaleX = scale
                                scaleY = scale
                                alpha = 0.35f + 0.65f * p
                            }
                            .clip(RoundedCornerShape(12.dp))
                            .background(BgSurface),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = label.take(1),
                            style = TextStyle(color = Ink, fontSize = 22.sp),
                        )
                    }
                    BasicText(
                        text = stageLabel,
                        style = TextStyle(color = Ink, fontSize = 12.sp),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }

    private companion object {
        val BgPage = Color(0xFFF7F1E6)
        val BgSurface = Color(0xFFEFE8D8)
        val Ink = Color(0xFF1A1410)

        /** 竖条配色：全部回组件 token 单源，不在帧内联裸色值。 */
        val stripeColors = listOf(
            ComponentTokens.brandGold,
            ComponentTokens.textAccent,
            ComponentTokens.stoneBlue,
            ComponentTokens.brandCopper,
            ComponentTokens.colorLink,
            ComponentTokens.textSecondary,
        )
    }
}
