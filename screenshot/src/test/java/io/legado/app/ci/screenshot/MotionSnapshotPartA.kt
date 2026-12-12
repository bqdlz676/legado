package io.legado.app.ci.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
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
 * 动效规格中段帧 · Part A（E2）。
 *
 * 出帧口径：Paparazzi 同步渲染不会驱动动画时钟，直接挂 `animateFloatAsState` 只能拍到
 * 首帧 / 尾帧。本批按 [InkMotion] 登记的规格，在测试侧把曲线在 t=0.5（半程）的插值算出来，
 * 再把中段值喂给纯展示镜像件；每帧并列「起点 / 中段 / 落点」三态，证明曲线确实产生了
 * 中间态，而不是只有首尾两个硬切位。
 *
 * 覆盖规格：
 * - [InkMotion.pressSpring]（按下回弹弹簧）+ [InkMotion.pressFadeTween]（泛色微过渡）；
 * - [InkMotion.revealTween]（条目错峰浮入补间）。
 *
 * 物理口径：弹簧中段按欠阻尼二阶振荡解析解估算（与 Compose `SpringSimulation` 同方程，
 * 时间单位秒）；补间中段直接取 easing.transform(0.5)。估算只用于出帧与中段断言，生产
 * 曲线仍以 Compose 运行时求值为准。
 */
class MotionSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 半程比例：t=0.5。 */
    private val half = 0.5f

    // ── press：按下回弹 ────────────────────────────────────────────────

    @Test
    fun pressMiddleFrame() {
        val spring = InkMotion.pressSpring<Float>()
        val fade = InkMotion.pressFadeTween()
        val pressMid = springMiddleValue(spring, half)
        val fadeMid = fade.easing.transform(half)

        // 中段必须严格落在开区间 (0,1)：既不是起点 0，也不是落点 1。
        assertTrue("press 弹簧中段应在 0~1 之间，实际 $pressMid", pressMid in 0.02f..0.98f)
        assertTrue("press 泛色中段应在 0~1 之间，实际 $fadeMid", fadeMid in 0.02f..0.98f)

        paparazzi.snapshot {
            MotionStage(
                rows = listOf(
                    StateFrame("起点", 0f, 0f),
                    StateFrame("中段 t=.5", pressMid, fadeMid),
                    StateFrame("落点", 1f, 1f),
                ),
            )
        }
    }

    // ── reveal：条目错峰浮入 ───────────────────────────────────────────

    @Test
    fun revealMiddleFrame() {
        val reveal = InkMotion.revealTween()
        val revealMid = reveal.easing.transform(half)

        assertTrue("reveal 补间中段应在 0~1 之间，实际 $revealMid", revealMid in 0.02f..0.98f)

        paparazzi.snapshot {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BgPage)
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                listOf(
                    "起点" to 0f,
                    "中段 t=.5" to revealMid,
                    "落点" to 1f,
                ).forEach { (label, p) ->
                    RevealRow(label, p)
                }
            }
        }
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

    // ── 纯展示镜像件（only-for-preview，不起手势 / 状态路由） ────────────

    @Composable
    private fun MotionStage(rows: List<StateFrame>) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(BgPage)
                .padding(24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            rows.forEach { frame ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .graphicsLayer {
                                val scale = 0.97f + 0.03f * frame.shape
                                scaleX = scale
                                scaleY = scale
                                alpha = 0.35f + 0.65f * frame.shape
                            }
                            .clip(RoundedCornerShape(12.dp))
                            .background(BgSurface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .background(Accent.copy(alpha = frame.fade * 0.08f)),
                        )
                        BasicText(
                            text = "文",
                            style = TextStyle(color = Ink, fontSize = 22.sp),
                        )
                    }
                    BasicText(
                        text = frame.label,
                        style = TextStyle(color = Ink, fontSize = 12.sp),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }

    @Composable
    private fun RevealRow(label: String, progress: Float) {
        Column {
            BasicText(
                text = label,
                style = TextStyle(color = InkTertiary, fontSize = 11.sp),
            )
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .graphicsLayer {
                        alpha = progress
                        translationY = (1f - progress) * 22.dp.toPx()
                    }
                    .clip(RoundedCornerShape(10.dp))
                    .background(BgSurface)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicText(
                    text = "搜索结果条目",
                    style = TextStyle(color = Ink, fontSize = 14.sp),
                )
            }
        }
    }

    private data class StateFrame(val label: String, val shape: Float, val fade: Float)

    private companion object {
        val BgPage = Color(0xFFF7F1E6)
        val BgSurface = Color(0xFFEFE8D8)
        val Ink = Color(0xFF1A1410)
        val InkTertiary = Color(0xFF9B9687)
        val Accent = Color(0xFFC23B2E)
    }
}
