package io.legado.app.ui2.fx.render

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.NoParticleRuntimeState
import io.legado.app.ui2.fx.budget.BudgetGuard
import io.legado.app.ui2.fx.particle.ParticleEmitter
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 墨爆粒子画布：帧循环驱动物理积分，逐粒子画圆并带速度方向拖尾。
 *
 * - 颜色取 `LocalSkin.current.palette` 的 `particleInk` / `particleGold`，按生命周期进度插值，不硬编码；
 * - 当帧渲染粒数受 [guard.allowance] 限制，本组件不另写死循环上限；
 * - 物理步长用帧间隔 dt（秒）积分，与刷新率无关。
 *
 * R14 关粒子（[AppConfig.noParticle]）：开关收口在本画布这一处——关闭后不再向发射器
 * 放开新粒子，当帧也不绘制任何粒子；在场残余继续由既有 [ParticleEmitter.step] 按寿命
 * 自然收敛，不另造批量清空机制。
 *
 * @param emitter 粒子发射器，持有场上粒子与统计。
 * @param guard 预算守卫，提供当帧允许粒子数。
 */
@Composable
fun InkSplatCanvas(
    emitter: ParticleEmitter,
    guard: BudgetGuard,
    modifier: Modifier = Modifier,
) {
    val spec: SkinSpec = LocalSkin.current
    val ink = Color(spec.palette.particleInk)
    val gold = Color(spec.palette.particleGold)
    val particlesDisabled by NoParticleRuntimeState.particleDisabledState.collectAsState(initial = NoParticleRuntimeState.current)
    var lastNanos by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(particlesDisabled) {
        emitter.enabled = !particlesDisabled
    }

    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { now ->
                val last = lastNanos
                val dt = if (last == null) {
                    0f
                } else {
                    ((now - last) / 1_000_000f) / 1000f
                }
                lastNanos = now
                emitter.step(dt)
            }
        }
    }

    Canvas(modifier) {
        if (particlesDisabled) return@Canvas
        val allowance = guard.allowance()
        emitter.snapshot().take(allowance).forEach { p ->
            val t = p.progress()
            val color = lerpColor(ink, gold, t)
            val center = Offset(p.x, p.y)
            // 速度方向拖尾：逆速度回推一小段时间，透明度低于墨点本体。
            val tail = Offset(p.x - p.vx * TRAIL_SECONDS, p.y - p.vy * TRAIL_SECONDS)
            drawLine(
                color = color.copy(alpha = 0.35f),
                start = tail,
                end = center,
                strokeWidth = p.size * 0.6f,
            )
            drawCircle(color = color, radius = p.size, center = center)
        }
    }
}

/** 墨色 → 金色逐通道插值；t 0f..1f。 */
private fun lerpColor(a: Color, b: Color, t: Float): Color = Color(
    red = a.red + (b.red - a.red) * t,
    green = a.green + (b.green - a.green) * t,
    blue = a.blue + (b.blue - a.blue) * t,
    alpha = a.alpha + (b.alpha - a.alpha) * t,
)

/** 拖尾回推时长（秒）。 */
private const val TRAIL_SECONDS = 0.03f
