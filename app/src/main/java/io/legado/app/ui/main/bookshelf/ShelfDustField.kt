package io.legado.app.ui.main.bookshelf

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.perf.contract.PerfTierParams
import kotlin.math.PI
import kotlin.math.sin

/**
 * S-10 · 书架背景墨粉微粒层（池化 + 分档降级）。
 *
 * 〔与既有金色微粒场的分工〕[GoldParticleField] 是切片-10 原文的 15-20 粒暖金上浮微粒；
 * 本层是 S-10 补条款的「墨粉」氛围底尘：墨色极淡、铺满整屏背景，衬在卡片下层不抢层级。
 *
 * 〔性能口径〕
 *  - 粒子对象在 [remember] 池里只建一次，帧循环只改位置 / 透明度，不每帧 new 粒子；
 *  - 数量按设备档位分上限：低端 ≤ [DUST_LOW_MAX]、中端 ≤ [DUST_MID_MAX]、
 *    高端 ≤ [DUST_HIGH_MAX]（验收口径 40 / 120 / 240）；
 *  - 单条无限动画驱动整层，不逐粒开协程；减少动效 / 无障碍档整层不组合、不开动画。
 */

/** 设备静态档位：无帧耗时采样条件下以核数 / 堆容量兜底分档；真机帧率掉线收敛接 PerfTier 契约后续接入。 */
enum class ShelfDustTier { LOW, MID, HIGH }

/**
 * 纯函数档位判定（平台无关，JVM 单测可断言）：
 *  - 核数 ≥8 且堆上限 ≥ [PerfTierParams.HIGH_MIN_MEMORY_MB] → HIGH；
 *  - 核数 ≥4 且堆上限 ≥3072MB → MID（3GB 为工程推定中档线，待 PerfTier 运行时 P90 采样接入后收口）；
 *  - 其余（含读取失败的非正输入）→ LOW，宁可少粒保帧预算，不冒卡顿风险。
 */
internal fun shelfDustTierOf(cores: Int, memoryMb: Int): ShelfDustTier {
    val safeCores = cores.coerceAtLeast(0)
    val safeMem = memoryMb.coerceAtLeast(0)
    return when {
        safeCores >= 8 && safeMem >= PerfTierParams.HIGH_MIN_MEMORY_MB -> ShelfDustTier.HIGH
        safeCores >= 4 && safeMem >= 3072 -> ShelfDustTier.MID
        else -> ShelfDustTier.LOW
    }
}

/** 各档位墨粉粒数上限；越档输入回 LOW 档上限，不外传超预算数量。 */
internal fun dustCountFor(tier: ShelfDustTier): Int = when (tier) {
    ShelfDustTier.LOW -> DUST_LOW_MAX
    ShelfDustTier.MID -> DUST_MID_MAX
    ShelfDustTier.HIGH -> DUST_HIGH_MAX
}

/** 墨粉粒：轨迹由种子决定，重组 / 旋转屏幕后不漂移；字段全不可变，复用安全。 */
internal data class DustParticle(
    val baseX: Float,
    val baseY: Float,
    val rise: Float,
    val phase: Float,
    val sway: Float,
    val radiusDp: Float,
    val alpha: Float,
)

/**
 * 池化建粒：按档位粒数一次建好固定数组；count 越界夹到 [0, DUST_HIGH_MAX]。
 * 种子固定，单测可复现；数组元素即池内对象，帧间复用不重建。
 */
internal fun seedDustPool(count: Int, seed: Long = 20261209L): Array<DustParticle> {
    val safeCount = count.coerceIn(0, DUST_HIGH_MAX)
    val rng = SeededRng(seed)
    return Array(safeCount) {
        DustParticle(
            baseX = rng.next(),
            baseY = rng.next(),
            rise = 0.06f + rng.next() * 0.14f,
            phase = rng.next(),
            sway = 0.015f + rng.next() * 0.025f,
            radiusDp = DUST_RADIUS_MIN_DP +
                rng.next() * (DUST_RADIUS_MAX_DP - DUST_RADIUS_MIN_DP),
            alpha = 0.5f + rng.next() * 0.5f,
        )
    }
}

/** t ∈ 0..1 循环相位；返回 [0,width]×[0,height] 内位置，不越界；0 与 1 同相位不硬跳。 */
internal fun dustAt(p: DustParticle, t: Float, width: Float, height: Float): Pt {
    val cycle = (t + p.phase) % 1f
    val yRatio = (p.baseY - cycle * p.rise).coerceIn(0.05f, 1f)
    val sway = sin(
        (cycle * 2f * PI.toFloat() + p.phase * 2f * PI.toFloat()).toDouble(),
    ).toFloat() * p.sway
    val xRatio = (p.baseX + sway).coerceIn(0f, 1f)
    return Pt(xRatio * width, yRatio * height)
}

/**
 * 记住设备墨粉档位：核数 / 堆容量只在进入组合时读一次，remember 缓存，重组不重测。
 * 读取环境异常（预览 / 单测）由 [shelfDustTierOf] 按 LOW 兜底。
 */
@Composable
internal fun rememberShelfDustTier(): ShelfDustTier = remember {
    val cores = Runtime.getRuntime().availableProcessors()
    val heapMb = (Runtime.getRuntime().maxMemory() / 1024.0 / 1024.0).toInt()
    shelfDustTierOf(cores, heapMb)
}

/**
 * 墨粉背景层 Composable。
 *
 * @param enabled false（减少动效 / 无障碍）时整层不组合：不开无限动画、不建池、不绘制。
 * @param tier 设备静态档位，决定池内粒数上限。
 */
@Composable
fun ShelfDustField(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tier: ShelfDustTier = ShelfDustTier.MID,
) {
    // 关闭态直接返回：连 rememberInfiniteTransition 都不挂，避免后台空转扣电。
    if (!enabled) return

    val count = dustCountFor(tier)
    // 池与粒数绑定：档位不变即复用同一数组；档位变化才按新上限重建池。
    val pool = remember(count) { seedDustPool(count) }
    val transition = rememberInfiniteTransition(label = "shelf-dust-field")
    val loop by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = DUST_LOOP_MS.toInt(), easing = ShelfTokens.cardReveal),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shelf-dust-loop",
    )

    Canvas(modifier = modifier) {
        pool.forEach { particle ->
            val pos = dustAt(particle, loop, size.width, size.height)
            // 每条粒子用自身相位错开明灭，避免整屏同起同落；上浮到顶渐隐，循环重启不硬跳。
            val twinkle = 0.4f + 0.6f * sin(
                (loop * 2f * PI.toFloat() + particle.phase * 9f).toDouble(),
            ).toFloat()
            val fadeTop = (1f - pos.y / size.height).coerceIn(0f, 1f)
            val alpha = DUST_ALPHA * particle.alpha *
                twinkle.coerceIn(0.2f, 1f) * (1f - fadeTop * 0.5f)
            drawCircle(
                color = ShelfTokens.textPrimary,
                radius = particle.radiusDp.dp.toPx(),
                center = androidx.compose.ui.geometry.Offset(pos.x, pos.y),
                alpha = alpha,
            )
        }
    }
}

// ── 墨粉层本地规格常数（S-10 验收口径；粒数上限低端 ≤40 / 中端 ≤120 / 高端 ≤240）──

/** 低端档墨粉粒数上限。 */
private const val DUST_LOW_MAX: Int = 40

/** 中端档墨粉粒数上限。 */
private const val DUST_MID_MAX: Int = 120

/** 高端档墨粉粒数上限。 */
private const val DUST_HIGH_MAX: Int = 240

/** 墨粉粒半径下限（dp）。 */
private const val DUST_RADIUS_MIN_DP: Float = 1.0f

/** 墨粉粒半径上限（dp）。 */
private const val DUST_RADIUS_MAX_DP: Float = 3.0f

/** 墨粉上浮循环周期（ms）。 */
private const val DUST_LOOP_MS: Long = 12_000L

/** 墨粉基础透明度乘数。 */
private const val DUST_ALPHA: Float = 0.5f
