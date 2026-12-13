package io.legado.app.ui.components.effect

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.ComponentTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 落文 · 墨爆粒子（墨滴撞击宣纸的一次性爆发反馈）。
 *
 * 观感不是圆点粒子雨：中心一团浓墨瞬间炸开，边缘不规则、带晕染，碎点向外飞溅，
 * 浓淡不均；夹杂少量暖金碎点提质感。全段分「起爆 → 扩散 → 消散」三段，总时长 ≤ 700ms，
 * 消散段整体渐隐，不做「啪」地硬切。
 *
 * 规格落点：
 * - 色值只取 [ComponentTokens]（墨 `textPrimary` / 淡墨 `textSecondary` / 暖金 `brandGold`），
 *   不在组件内联写 hex；
 * - 冲击环最大半径对齐阅读页既有墨爆档 `InkTokens.BURST_RING_RADIUS_DP`（28dp）；
 * - 粒子上限默认 52（墨斑 7 + 墨晕 3 + 墨碎点 34 + 金碎点 8），可经 [InkExplosionConfig] 配置，
 *   总量钳在 60 以内；随机序列由固定种子生成，快照可复现。
 *
 * 技术约束：纯 Compose `Canvas` + [Animatable]，无第三方粒子库；粒子几何在 [remember] 内一次性
 * 构建并缓存，不在每帧新建粒子列表；不调 `drawIntoCanvas` 原生 API，保持 Paparazzi 可拍。
 */

/** 墨爆配置（纯数值平台无关；时长钳在 1..700ms，对齐「总时长不超过 700ms」硬线）。 */
data class InkExplosionConfig(
    /** 墨色飞溅碎点颗数（不含核心墨斑 / 墨晕 / 金点）。 */
    val inkCount: Int = 34,
    /** 暖金碎点颗数（少量点缀，不抢墨色主体）。 */
    val goldCount: Int = 8,
    /** 中心墨团最大半径（dp）。 */
    val coreRadiusDp: Float = 30f,
    /** 起爆冲击环最大半径（dp），对齐既有墨爆 28dp 档。 */
    val ringRadiusDp: Float = 28f,
    /** 整段时长（ms）：起爆 + 扩散 + 消散合计，硬上限 700ms。 */
    val durationMs: Int = 650,
    /** 随机种子：同一种子复合同一粒子序列，快照可复现。 */
    val seed: Long = 4102517L,
) {
    init {
        require(durationMs in 1..700) { "墨爆总时长必须在 1..700ms，实际 $durationMs" }
    }
}

/** 核心墨斑：偏心偏移 + 半径 + 浓淡全部不均，叠出不规则浓墨团。 */
data class InkBlot(
    val dirX: Float,
    val dirY: Float,
    val offsetRatio: Float,
    val radiusRatio: Float,
    val alpha: Float,
)

/** 外层墨晕：大半径、低透明度，负责宣纸洇开的晕染层。 */
data class InkHalo(
    val dirX: Float,
    val dirY: Float,
    val offsetRatio: Float,
    val radiusRatio: Float,
    val alpha: Float,
)

/** 飞溅碎点：径向飞出，带延迟错峰；[gold] = true 时画暖金。 */
data class InkFleck(
    val dirX: Float,
    val dirY: Float,
    val travelRatio: Float,
    val radiusDp: Float,
    val alpha: Float,
    val delay: Float,
    val gold: Boolean,
)

/** 种子化 LCG：固定序列，重组 / 出帧不漂移，单测可复现。 */
private class InkExplosionRng(seed: Long) {
    private var state = seed and Long.MAX_VALUE

    fun next(): Float {
        state = (state * 6364136223846793005L + 1442695040888963407L) and Long.MAX_VALUE
        return (state ushr 33).toFloat() / Long.MAX_VALUE.toFloat()
    }
}

/** 一轮墨爆的粒子几何（纯 JVM 数据，Compose 只负责按进度画出来）。 */
data class InkExplosionModel(
    val blots: List<InkBlot>,
    val halos: List<InkHalo>,
    val flecks: List<InkFleck>,
) {
    /** 粒子几何构建：数量钳位，方向 / 距离 / 半径 / 浓淡 / 延迟全部由种子序列决定。 */
    companion object {

        /** 总量硬上限：默认 52，配置上调后仍钳在 60 以内，保证低端机单帧可跑。 */
        const val MAX_TOTAL: Int = 60

        private const val BLOT_COUNT: Int = 7
        private const val HALO_COUNT: Int = 3

        fun build(config: InkExplosionConfig): InkExplosionModel {
            val rng = InkExplosionRng(config.seed)
            // 墨碎点 + 金碎点合计不超过总量上限减去墨斑 / 墨晕
            val budget = MAX_TOTAL - BLOT_COUNT - HALO_COUNT
            val ink = config.inkCount.coerceIn(0, budget)
            val gold = config.goldCount.coerceIn(0, (budget - ink).coerceAtLeast(0))

            val blots = List(BLOT_COUNT) {
                val angle = rng.next() * 2f * PI.toFloat()
                InkBlot(
                    dirX = cos(angle.toDouble()).toFloat(),
                    dirY = sin(angle.toDouble()).toFloat(),
                    offsetRatio = rng.next() * 0.45f,
                    radiusRatio = 0.45f + rng.next() * 0.55f,
                    alpha = 0.55f + rng.next() * 0.40f,
                )
            }
            val halos = List(HALO_COUNT) {
                val angle = rng.next() * 2f * PI.toFloat()
                InkHalo(
                    dirX = cos(angle.toDouble()).toFloat(),
                    dirY = sin(angle.toDouble()).toFloat(),
                    offsetRatio = rng.next() * 0.20f,
                    radiusRatio = 1.40f + rng.next() * 0.80f,
                    alpha = 0.06f + rng.next() * 0.04f,
                )
            }
            val flecks = List(ink + gold) { index ->
                val goldFleck = index >= ink
                val angle = rng.next() * 2f * PI.toFloat()
                InkFleck(
                    dirX = cos(angle.toDouble()).toFloat(),
                    // 轻微向上偏置：墨滴落纸后碎点略向上溅，避免纯径向圆盘感
                    dirY = sin(angle.toDouble()).toFloat() - 0.12f,
                    travelRatio = 0.10f + rng.next() * 0.30f,
                    radiusDp = if (goldFleck) 0.8f + rng.next() * 0.8f else 1.0f + rng.next() * 1.6f,
                    alpha = 0.55f + rng.next() * 0.40f,
                    delay = rng.next() * 0.12f,
                    gold = goldFleck,
                )
            }
            return InkExplosionModel(blots, halos, flecks)
        }
    }
}

/** 扩散段终点（0.58）：此前碎点飞散、墨团铺开；此后进入消散渐隐。 */
private const val DISSIPATE_START: Float = 0.58f

/**
 * 墨爆唯一绘制实现（公开固定进度入口）：进度 t ∈ [0,1] 跨「起爆 / 扩散 / 消散」三段；
 * 纯函数，无状态、无每帧对象分配。
 *
 * 同源口径：动画组件 [InkExplosion] 与快照固定进度帧 [InkExplosionFrame] 都调本函数，
 * 同一进度下画面逐像素一致；不存在第二份平行绘制实现。进度入参在本函数内钳到 [0,1]，
 * 越界不崩（>1 按 1 收尾，<0 按空帧返回）。
 */
fun DrawScope.drawInkExplosionFrame(
    progress: Float,
    config: InkExplosionConfig,
    model: InkExplosionModel,
) {
    val t = progress.coerceIn(0f, 1f)
    if (t <= 0f) return
    val centerX = size.width / 2f
    val centerY = size.height / 2f
    val minSide = minOf(size.width, size.height)
    val corePx = config.coreRadiusDp.dp.toPx()
    val ringPx = config.ringRadiusDp.dp.toPx()

    // 入场：8% 时长内快速显出；消散：0.58 之后整体 alpha 线性渐隐，不硬切
    val fadeIn = (t / 0.08f).coerceIn(0f, 1f)
    val fadeOut = 1f - ((t - DISSIPATE_START) / (1f - DISSIPATE_START)).coerceIn(0f, 1f)

    val inkPrimary = ComponentTokens.textPrimary
    val inkSecondary = ComponentTokens.textSecondary
    val gold = ComponentTokens.brandGold

    // ① 墨晕（最底层）：慢扩散、低透明度，宣纸洇开的边缘
    val haloGrow = easeOutCubic((t / 0.70f).coerceIn(0f, 1f))
    model.halos.forEach { h ->
        val r = corePx * h.radiusRatio * haloGrow
        val x = centerX + h.dirX * h.offsetRatio * corePx * haloGrow
        val y = centerY + h.dirY * h.offsetRatio * corePx * haloGrow
        drawCircle(
            color = inkSecondary,
            radius = r,
            center = Offset(x, y),
            alpha = h.alpha * fadeOut,
        )
    }

    // ② 冲击环（起爆段）：圆环外扩后淡出，只在起爆段可见
    val ringT = (t / 0.24f).coerceIn(0f, 1f)
    if (ringT < 1f) {
        val ringR = ringPx * easeOutCubic(ringT)
        drawCircle(
            color = inkPrimary,
            radius = ringR,
            center = Offset(centerX, centerY),
            alpha = 0.20f * (1f - ringT) * fadeIn,
            style = Stroke(width = 1.5.dp.toPx()),
        )
    }

    // ③ 核心墨斑：多团偏心墨斑叠出不规则浓墨团，浓淡各不相同
    val coreGrow = easeOutCubic((t / 0.50f).coerceIn(0f, 1f))
    model.blots.forEach { b ->
        val r = corePx * b.radiusRatio * coreGrow
        val x = centerX + b.dirX * b.offsetRatio * corePx * coreGrow * 0.55f
        val y = centerY + b.dirY * b.offsetRatio * corePx * coreGrow * 0.55f
        drawCircle(
            color = inkPrimary,
            radius = r,
            center = Offset(x, y),
            alpha = b.alpha * fadeIn * fadeOut,
        )
    }

    // ④ 飞溅碎点：径向飞出，错峰延迟；墨色为主，少量暖金点缀
    model.flecks.forEach { f ->
        val ft = ((t - f.delay) / (1f - f.delay)).coerceIn(0f, 1f)
        if (ft <= 0f) return@forEach
        val dist = easeOutCubic(ft) * f.travelRatio * minSide
        val x = centerX + f.dirX * dist
        val y = centerY + f.dirY * dist
        val r = f.radiusDp.dp.toPx()
        // 飞行末段再压一档亮度，配合整体 fadeOut 收尾
        val a = f.alpha * fadeOut * (1f - ft * 0.25f)
        drawCircle(
            color = if (f.gold) gold else inkSecondary,
            radius = r,
            center = Offset(x, y),
            alpha = a,
        )
    }
}

private fun easeOutCubic(u: Float): Float = 1f - (1f - u) * (1f - u) * (1f - u)

/**
 * 墨爆粒子组件。
 *
 * @param trigger 触发信号：序号变化（>0）即起爆一轮；0 为初始静默态。
 * @param config 粒子数量 / 半径 / 时长 / 种子配置，默认档满足 ≤60 粒子、≤700ms。
 * @param onFinished 一轮消散结束后的回调；动画被新触发打断时不保证回调。
 * @param modifier 布局修饰；组件自身不消费触摸事件。
 */
@Composable
fun InkExplosion(
    trigger: Int,
    config: InkExplosionConfig = InkExplosionConfig(),
    onFinished: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // 粒子几何只随配置 / 种子重建；帧间不新建列表、不新建 Paint
    val model = remember(config.inkCount, config.goldCount, config.seed) {
        InkExplosionModel.build(config)
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger <= 0) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(config.durationMs, easing = LinearEasing),
        )
        onFinished()
    }
    Canvas(modifier = modifier) {
        drawInkExplosionFrame(progress.value, config, model)
    }
}

/**
 * 墨爆固定进度帧组件：不挂 [Animatable] / [LaunchedEffect]，不在本件内做时序、缓动或回调；
 * 只把给定 [progress] 直接交给唯一绘制实现 [drawInkExplosionFrame] 画一次。
 *
 * 与动画同源：粒子几何同样由 [InkExplosionModel.build] 按配置 / 种子一次性构建，绘制分支、
 * 色值、半径、渐隐系数全部复用动画那份代码；固定进度帧与动画在该进度下逐像素一致。
 * 供快照策展帧（0.10 / 0.42 / 0.88）与其它需要钉住进度的预览场景使用。
 *
 * @param progress 固定进度，取值 [0,1]；越界由 [drawInkExplosionFrame] 钳位，不崩。
 * @param config 粒子数量 / 半径 / 种子配置；时长字段在本件不参与动画。
 * @param modifier 布局修饰；组件自身不消费触摸事件。
 */
@Composable
fun InkExplosionFrame(
    progress: Float,
    config: InkExplosionConfig = InkExplosionConfig(),
    modifier: Modifier = Modifier,
) {
    // 粒子几何只随配置 / 种子重建；与动画组件同一构建口径，帧间不新建列表、不新建 Paint
    val model = remember(config.inkCount, config.goldCount, config.seed) {
        InkExplosionModel.build(config)
    }
    Canvas(modifier = modifier) {
        drawInkExplosionFrame(progress, config, model)
    }
}
