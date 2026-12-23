package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import io.legado.app.help.candlelight.CandlelightGrainQuantize
import io.legado.app.help.candlelight.CandlelightParams
import io.legado.app.help.candlelight.CandlelightRenderPlan
import io.legado.app.help.candlelight.CandlelightTuning
import io.legado.app.ui2.skin.compose.LocalSkin
import kotlin.random.Random

/**
 * 烛光叠层（Compose 特效层）：左上暖光径向渐变 + 右下暗角薄纱 + 可选纸面颗粒。
 *
 * 图层位置（自底向上，对齐 R6 图层口径）：引擎自绘 View → 文字面 [InkTextPageSurface] →
 * 页眉页脚 [InkChromeOverlay] → 本烛光叠层 → 手势遮罩层 → 气泡层 → 底栏。
 * 本层只画背景氛围，不注册任何 pointerInput，点击 / 翻页手势全部透传下层。
 *
 * 不变式：
 *  - 颜色只取 [LocalSkin.current] 的 `palette` 槽位；alpha 上限等数值常量回 [InkTokens] 既有 token，
 *    不在本件内联裸色值 / 内联 8 位 hex；
 *  - 强度 / 暖度 / 暗角 / 颗粒全部由 [CandlelightRenderPlan] 折算后的纯数值驱动，渲染层不再判边界；
 *  - [CandlelightParams.enabled] 为 false 时直接 return，不挂绘制修饰符，叠层零开销。
 *
 * 性能口径（G5 翻页 ≤16ms/帧 的依据）：
 *  - 绘制走 [Modifier.drawWithCache]：缓存段只在「尺寸变化」或「params 重组导致捕获入参变化」时重建。
 *    缓存键就是本次度量的 [androidx.compose.ui.draw.CacheDrawScope.size] 与捕获的
 *    [CandlelightParams]；二者都没变就整段复用缓存，onDrawBehind 不再重算。
 *  - 两个 [Brush.radialGradient] 与颗粒点表都在缓存段建一次：onDrawBehind 里不 new Brush、
 *    不 new Random，也不做任何集合/数组分配。
 *  - 颗粒点数由 plan 按 GRAIN_MAX_POINTS=12000 封顶；本件收集时再用预算双循环护栏，
 *    任何分辨率下点数都不会超过该预算。
 *  - 颗粒**分桶**：每点 alpha / 半径都不同的话只能逐点 drawCircle（基线每帧 2 万次 draw + 2 万次
 *    `Color.copy`）。现在按 [CandlelightGrainQuantize] 量化成 6 档 alpha × 2 档半径 = 12 个桶，
 *    每桶一次 `drawPoints`：**每帧最多 12 次 draw 调用、12 个预算好的 Color、零分配**。
 *    量化误差 alpha ≤ 0.0042（与 8bit 通道 1/255 同量级）、半径 ≤ 0.15px，肉眼不可分。
 *
 * 参数来源（patch2xx-烛光观感）：三参数不再取自写死常量，而是
 * `D20ThemeState.candleFor(theme)` —— 用户可调、可存、按主题门禁折算；
 * 本件只负责把数值画出来。
 */
@Composable
fun CandlelightOverlay(
    params: CandlelightParams,
    modifier: Modifier = Modifier,
) {
    // 关闭态逐条保留：enabled=false 直接 return，不挂绘制修饰符，叠层零开销；
    // 适用条件：主题门禁（暗色 / 纯黑）或参数自身带 disabled() 走到这里，整层不产生任何绘制负担。
    if (!params.enabled) return

    // 降级档位镜像（判定单源在 VerticalPageView，本叠层不自己判预算）：按档裁剪颗粒与烛光两层。
    // 组合期读取 state 即订阅：档位变化触发重组 → 重建 modifier → drawWithCache 缓存随之重建。
    val stage = OpenBudgetStage.current
    val grainOn = OpenBudget.showGrain(stage)
    val candleOn = OpenBudget.showCandlelight(stage)

    // 密度在组合期取一次并参与闭包捕获：CacheDrawScope 的失效键只有 size，
    // 若在缓存段里裸读 `density.density`，改「显示大小 / 字体缩放」时尺寸不变就会沿用旧密度
    // 折算颗粒网格（W16 发现的唯一漏读）。组合期读 → 密度变即重组 → 新 modifier → 缓存重建。
    val densityScale = LocalDensity.current.density

    // 皮肤色板在组合期读一次：LocalSkin 是 staticCompositionLocalOf，缺省回落绢帛墨金、未提供皮肤不抛异常；
    // 切换皮肤会触发重组 → 重建 modifier → drawWithCache 缓存重建，叠层颜色随当前皮肤走，不钉死静态色。
    val palette = LocalSkin.current.palette

    // 点表内容级缓存（跨 drawWithCache 重建存活）：见 GrainCache 注释。
    val grainCache = remember { GrainCache() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                // 渲染计划：alpha / 半径 / 暖度 / 颗粒预算全部由 plan 一次算定，本件不再自乘 token 常量。
                // 注意：CacheDrawScope 本身是 Density，`density` 裸名是对象；plan 要的是 dp→px 倍率这个 Float。
                val plan = CandlelightRenderPlan.of(
                    params = params,
                    widthPx = size.width,
                    heightPx = size.height,
                    density = densityScale,
                )

                // 色温轴保留：亮金 ↔ 深古铜沿皮肤描金三阶 gold1→gold3 插值，不自拟色温 hex；
                // 适用条件：warmth=0 取 gold1（暖金）、warmth=1 取 gold3（古铜），中间档按 plan.warmth 线性过渡；
                // 不用 glowWarm 槽：那是单档辉光色，没有两站色温斜坡，接不住本层的色温轴能力。
                // 规格色温锚点 [CandlelightParams.CANDLE_KELVIN]（2800K，切片-09:7 / 切片-03:101）：本金轴即该烛光色温的皮肤取色实现；
                // 锚点只作口径守卫，不参与插值，也不按 Kelvin 反推 hex，故皮肤换色时本层观感随皮肤走、不钉死静态暖色。
                val warmColor = lerp(Color(palette.gold1), Color(palette.gold3), plan.warmth)

                // 左上烛光：暖金辉光自左上角径向淡出，峰值透明度取 plan.glowAlpha；为 0 不建 Brush（零开销护栏）。
                // candleOn=false（NoCandle 档及以后）整层暖光归零，不建 Brush。
                val glowBrush = if (candleOn && plan.glowAlpha > 0f) {
                    Brush.radialGradient(
                        colors = listOf(
                            warmColor.copy(alpha = plan.glowAlpha),
                            warmColor.copy(alpha = 0f),
                        ),
                        center = Offset(0f, 0f),
                        radius = plan.glowRadiusPx,
                    )
                } else {
                    null
                }

                // 右下暗角：浮层叠色（surfaceOverlay）自右下角径向压暗，强度取 plan.vignetteAlpha；为 0 不建 Brush。
                // 为什么不用 scrim：scrim 是模态全屏遮罩（自带高 alpha），压到边角过重；为什么不用正文色：
                // 暗底正文反白，撒成薄纱会提亮而非压暗。surfaceOverlay 语义即「浮层中性叠色」，峰值 alpha 仍由 plan 折算。
                // candleOn=false（NoCandle 档及以后）暗角一并归零：烛光与暗角同属一层氛围光，阶梯上同进同出。
                val vignetteBrush = if (candleOn && plan.vignetteAlpha > 0f) {
                    Brush.radialGradient(
                        colors = listOf(
                            Color(palette.surfaceOverlay).copy(alpha = plan.vignetteAlpha),
                            Color(palette.surfaceOverlay).copy(alpha = 0f),
                        ),
                        center = Offset(size.width, size.height),
                        radius = plan.vignetteRadiusPx,
                    )
                } else {
                    null
                }

                // 颗粒点表：固定种子在缓存段预生成，跨帧稳定不闪；plan.grainPoints == 0 连桶都不建。
                // 预算上限 = plan.grainPoints（plan 已按 GRAIN_MAX_POINTS=12000 封顶），双循环护栏
                // 收集到预算即停，不随分辨率爆点。
                // 分桶：把"每点 alpha/半径都不同"量化成 6×2 个桶（见 CandlelightGrainQuantize），
                // 每桶一次 drawPoints → 每帧 draw 调用从最多 12000 次降到 12 次、零 Color 分配。
                // 点表只依赖「尺寸 + 网格步长 + 点数 + 颗粒强度」，与亮度 / 暖度 / 暗角无关。
                // 但 drawWithCache 的缓存块是整体的：用户拖亮度时 params 每变一次就整块重跑，
                // 若每次都重建 12000 点点表，拖滑杆时每帧多出十几毫秒 → 直接卡。
                // 故再用 grainCache 按内容键复用：只有尺寸 / 颗粒真的变了才重撒点。
                // grainOn=false（NoGrain 档及以后）连桶都不建：颗粒整层跳过，不再撒点 / 分桶。
                val grainBuckets = if (grainOn && plan.grainPoints > 0) {
                    grainCache.obtain(plan, size.width, size.height) {
                        val rand = Random(CANDLELIGHT_GRAIN_SEED)
                        val step = plan.grainStepPx.coerceAtLeast(1f)
                        val capacity = plan.grainPoints
                        // 颗粒单点 alpha 上限取 NOISE_ALPHA（同包 InkTokens 的 0.05 常量，属数值上限非颜色槽位）× grain；
                        // 不乘这个上限会 20 倍过曝，把纸面噪点画成黑斑。
                        val maxDotAlpha = InkTokens.NOISE_ALPHA * plan.grain
                        // 颗粒墨点取粒子墨色槽 particleInk：与墨爆 / 落点残留同口径；正文色在暗底反白，不能当噪点。
                        val lists = Array(CandlelightGrainQuantize.BUCKET_COUNT) { ArrayList<Offset>(capacity / 8) }
                        val colors = Array(CandlelightGrainQuantize.BUCKET_COUNT) { i ->
                            Color(palette.particleInk).copy(
                                alpha = CandlelightGrainQuantize.bucketAlpha(i, maxDotAlpha),
                            )
                        }
                        val widths = FloatArray(CandlelightGrainQuantize.BUCKET_COUNT) { i ->
                            2f * CandlelightGrainQuantize.bucketRadius(i, DOT_RADIUS_MIN_PX, DOT_RADIUS_MAX_PX)
                        }
                        val cells = (size.width / step).toInt().coerceAtLeast(1) *
                            (size.height / step).toInt().coerceAtLeast(1)
                        val hitProb = capacity.toFloat() / cells
                        var collected = 0
                        var y = step / 2f
                        while (y < size.height && collected < capacity) {
                            var x = step / 2f
                            while (x < size.width && collected < capacity) {
                                if (rand.nextFloat() < hitProb) {
                                    // 颗粒单点上限 alpha = NOISE_ALPHA(0.05, token 单源) × grain × rand；
                                    // 不乘 token 会 20 倍过曝，把纸面噪点画成黑斑。
                                    val dotAlpha = maxDotAlpha * rand.nextFloat()
                                    // 砂砾落点抖动：在格点范围内随机偏移，固定种子跨帧稳定；抖动曲线与幅度逐条保留，不收紧。
                                    val dotRadius = DOT_RADIUS_MIN_PX +
                                        (DOT_RADIUS_MAX_PX - DOT_RADIUS_MIN_PX) * rand.nextFloat()
                                    val bucket = CandlelightGrainQuantize.bucketIndex(
                                        alpha = dotAlpha,
                                        maxAlpha = maxDotAlpha,
                                        radius = dotRadius,
                                        minRadius = DOT_RADIUS_MIN_PX,
                                        maxRadius = DOT_RADIUS_MAX_PX,
                                    )
                                    lists[bucket].add(
                                        Offset(
                                            x + rand.nextFloat() * step,
                                            y + rand.nextFloat() * step,
                                        ),
                                    )
                                    collected++
                                }
                                x += step
                            }
                            y += step
                        }
                        GrainBuckets(lists = lists, colors = colors, strokeWidths = widths)
                    }
                } else {
                    null
                }

                onDrawBehind {
                    // 叠层混合顺序逐条保留：先左上暖光 → 再右下暗角 → 最后纸面颗粒；层级顺序不动，不为观感并层或减量。
                    glowBrush?.let { drawRect(it) }
                    vignetteBrush?.let { drawRect(it) }
                    grainBuckets?.let { buckets ->
                        for (i in buckets.lists.indices) {
                            val points = buckets.lists[i]
                            if (points.isEmpty()) continue
                            drawPoints(
                                points = points,
                                pointMode = PointMode.Points,
                                color = buckets.colors[i],
                                strokeWidth = buckets.strokeWidths[i],
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                }
            },
    )
}

/**
 * 主题 × 用户参数 → 叠层参数。
 *
 * 旧实现（本函数改名前的 `ReaderTheme.toCandlelightParams()`）只认 [ReaderTheme.CANDLELIGHT]
 * 一档，且三参数恒为 DEFAULT_\*；纸白 / 护眼在规格与 [ReaderTheme] 注释里写着「烛光 + 暗角 ON」，
 * 实际一点光都没有 —— 这是「置灰冒充完成」的反面：**有形无光**。现改为按主题开关门禁：
 *  - [ReaderTheme.showCandlelight] 假（暗色 / 纯黑）→ [CandlelightParams.disabled]，整层不挂；
 *  - 否则开启，[ReaderTheme.showVignette] 假时只把暗角归零。
 *
 * 缺省入参取 [CandlelightTuning.DEFAULT]，与改前写死的常量同值，故**未接线时观感不跳变**。
 */
internal fun ReaderTheme.toCandlelightParams(
    params: CandlelightParams = CandlelightTuning.DEFAULT,
): CandlelightParams = CandlelightTuning.gate(
    params = params,
    candlelightOn = showCandlelight,
    vignetteOn = showVignette,
)

/**
 * 颗粒点表的内容级缓存：键 = 尺寸 + 网格步长 + 点数 + 颗粒强度。
 *
 * 为什么需要第二层缓存：`drawWithCache` 的失效键是整个 `Modifier`（含捕获的 `params`），
 * 用户拖动「亮度 / 暖度 / 暗角」时 `params` 每次都变 → 缓存块整块重跑。而点表其实与这三轴无关，
 * 没有这层缓存就会"拖滑杆 = 每帧重撒 12000 点"。有它之后，拖滑杆只重建两个 Brush。
 */
private class GrainCache {
    private var key: GrainKey? = null
    private var cached: GrainBuckets? = null

    fun obtain(
        plan: CandlelightRenderPlan,
        width: Float,
        height: Float,
        build: () -> GrainBuckets,
    ): GrainBuckets {
        val next = GrainKey(width, height, plan.grainStepPx, plan.grainPoints, plan.grain)
        cached?.let { if (key == next) return it }
        val fresh = build()
        key = next
        cached = fresh
        return fresh
    }
}

private data class GrainKey(
    val width: Float,
    val height: Float,
    val stepPx: Float,
    val points: Int,
    val grain: Float,
)

/** 缓存段预生成的分桶点表 + 每桶预算好的颜色与线宽：onDrawBehind 只读，每帧零分配。 */
private class GrainBuckets(
    val lists: Array<ArrayList<Offset>>,
    val colors: Array<Color>,
    val strokeWidths: FloatArray,
)

/** 颗粒单点半径取值域（px，密度无关：屏幕像素单位，观感上就是 1–1.6 个物理像素的砂砾）。 */
private const val DOT_RADIUS_MIN_PX: Float = 1f
private const val DOT_RADIUS_MAX_PX: Float = 1.6f

private const val CANDLELIGHT_GRAIN_SEED: Long = 73021041L
