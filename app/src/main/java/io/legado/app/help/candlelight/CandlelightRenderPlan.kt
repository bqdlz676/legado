package io.legado.app.help.candlelight

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/**
 * 烛光渲染计划内核（纯 JVM，零 Compose / Android import）—— 把 [CandlelightParams] 的
 * 三个归一化强度，连同屏幕尺寸 / 密度，一次性折算成叠层在 draw scope 里直接消费的
 * 数值：两个径向光的峰值透明度、两条半径、透传的暖度 / 颗粒强度，以及颗粒撒点的
 * 点数与网格步长。
 *
 * 为什么单独出一层计划：旧 [CandlelightOverlay] 在 drawBehind 里现场算 alpha、半径和
 * 颗粒网格，口径散落在绘制闭包内，既没法离线单测，也没法在不同叠层间复用同一套
 * 数值。本件只做「参数 → 数值」的纯映射，不持有 Canvas / Paint / 状态，渲染层拿到
 * [CandlelightRenderPlan] 后只负责画，不再判边界。
 *
 * 口径与基线叠层对齐（origin/bc-1210 `CandlelightOverlay.kt`）：
 *  - 暖光峰值透明度 = 暖光基线 alpha × brightness；
 *  - 暗角峰值透明度 = 暗角基线 alpha × vignette；
 *  - 光半径 = max(屏对角线 × [RADIUS_RATIO], 可用宽度)；暖光与暗角共用同一条半径
 *    （`max` 只在「高 < 4/3 × 宽」的横屏 / 大屏上生效，手机竖屏仍是 0.6 × 对角线）；
 *  - 颗粒按固定概率在网格格点上撒点，grain = 0 不撒点。
 */
class CandlelightRenderPlan private constructor(
    val enabled: Boolean,
    val glowAlpha: Float,
    val vignetteAlpha: Float,
    val glowRadiusPx: Float,
    val vignetteRadiusPx: Float,
    val warmth: Float,
    val grain: Float,
    val grainPoints: Int,
    val grainStepPx: Float,
) {

    companion object {

        /** 光半径占屏对角线比例：与基线 `CANDLELIGHT_RADIUS_RATIO` 同值（暖光约淡出到屏宽 60% 处）。 */
        const val RADIUS_RATIO: Float = 0.6f

        /** 暖光峰值透明度基线：与基线 `CANDLELIGHT_ALPHA` 同值；brightness=1 时暖光就落在这个 alpha。 */
        const val GLOW_ALPHA_BASE: Float = 0.10f

        /** 暗角峰值透明度基线：与基线 `CORNER_SHADE_ALPHA` 同值；vignette=1 时暗角就落在这个 alpha。 */
        const val VIGNETTE_ALPHA_BASE: Float = 0.08f

        /** 颗粒初始网格粒度（dp）：与基线 `NOISE_GRID_DP` 同值，再乘屏幕密度折成 px。 */
        const val GRAIN_GRID_DP: Float = 2f

        /** 每个网格格点被撒成颗粒的概率：与基线叠层 `GRAIN_PROBABILITY` 同值。 */
        const val GRAIN_PROBABILITY: Float = 0.28f

        /** 单帧颗粒点数硬上限：防止大屏 / 高密度下格点爆炸，拖垮帧预算。 */
        const val GRAIN_MAX_POINTS: Int = 12000

        /** 密度非法（非正 / 非有限）时的兜底密度，与基线缺省口径一致。 */
        private const val DENSITY_FALLBACK: Float = 3f

        /**
         * 由参数 + 屏幕尺寸 + 密度生成渲染计划。
         *
         * 落 disabled 的条件（任一命中即整体归零，渲染层零绘制）：
         *  - [params] 未开启；
         *  - 宽 / 高非正，或非有限（NaN / 无穷）—— 半径与格点都无从算起，宁可整层不画。
         *
         * @param params  已归一化的烛光参数（强度均在 0..1，由 `CandlelightParams.normalize` 收口）。
         * @param widthPx 屏幕可读宽度（px）。
         * @param heightPx 屏幕可读高度（px）。
         * @param density 屏幕密度（dp → px 倍率）；非正 / 非有限按 [DENSITY_FALLBACK] 兜底。
         */
        fun of(
            params: CandlelightParams,
            widthPx: Float,
            heightPx: Float,
            density: Float = DENSITY_FALLBACK,
        ): CandlelightRenderPlan {
            if (!params.enabled) return disabled()
            if (!widthPx.isFinite() || !heightPx.isFinite() || widthPx <= 0f || heightPx <= 0f) {
                return disabled()
            }

            // 透明度基线乘强度：与叠层旧写法 `基线 alpha × 参数` 同口径，强度轴只调峰值，不改曲线。
            val glowAlpha = GLOW_ALPHA_BASE * params.brightness
            val vignetteAlpha = VIGNETTE_ALPHA_BASE * params.vignette

            // 暖光与暗角共用对角线半径：旧叠层两处径向渐变传的是同一个 glowRadius。
            //
            // 宽屏下限保护（只在"横向吃不满"时生效）：
            //  0.6 × 对角线 < 可用宽度  ⟺  高 < 4/3 × 宽（横屏 / 折叠内屏近方形 / 平板）
            // 时，暖光从左上角出发的圆根本盖不到右缘，屏幕右侧会出现一条**零光的干净竖带**
            // （2560×1600 只盖到 70.8% 宽、2560×1200 只盖到 66.3%，见《宽屏折叠屏与竖排分栏.md》）。
            // 故取 max(0.6×对角线, 宽度)：手机竖屏（0.6×对角线 = 1579 > 宽 1080）不受影响，
            // 既有的 25 格像素表 / 对比度复核全部仍成立；横屏与大屏则至少横向铺满。
            val radius = max(hypot(widthPx, heightPx) * RADIUS_RATIO, widthPx)

            val densitySafe = if (density.isFinite() && density > 0f) density else DENSITY_FALLBACK
            val initialGridPx = GRAIN_GRID_DP * densitySafe

            val grainStepPx: Float
            val grainPoints: Int
            if (params.grain > 0f) {
                // 颗粒只算「候选格点 × 概率」的期望点数；实际落点由渲染层固定种子随机画，
                // 计划里给的是点数预算与网格步长，不绑定具体坐标。
                val plan = grainPlan(widthPx, heightPx, initialGridPx, GRAIN_PROBABILITY)
                grainStepPx = plan.first
                grainPoints = plan.second
            } else {
                // grain = 0 明确不撒点：步数一并归零，避免渲染层按非零网格空跑 while 循环。
                grainStepPx = 0f
                grainPoints = 0
            }

            return CandlelightRenderPlan(
                enabled = true,
                glowAlpha = glowAlpha,
                vignetteAlpha = vignetteAlpha,
                glowRadiusPx = radius,
                vignetteRadiusPx = radius,
                warmth = params.warmth,
                grain = params.grain,
                grainPoints = grainPoints,
                grainStepPx = grainStepPx,
            )
        }

        /** 关闭态计划：开关与全部数值归零，渲染层见到 `enabled = false` 直接跳过绘制。 */
        fun disabled(): CandlelightRenderPlan =
            CandlelightRenderPlan(
                enabled = false,
                glowAlpha = 0f,
                vignetteAlpha = 0f,
                glowRadiusPx = 0f,
                vignetteRadiusPx = 0f,
                warmth = 0f,
                grain = 0f,
                grainPoints = 0,
                grainStepPx = 0f,
            )

        /**
         * 按给定网格步长 [gridPx] 与撒点概率 [probability] 估算颗粒点数，并套用
         * [GRAIN_MAX_POINTS] 硬上限。
         *
         * 上限收敛口径：候选格数 = (宽 / 步长) × (高 / 步长)，期望点数 = 格数 × 概率；
         * 若期望点数超上限，把步长放大 sqrt(期望 / 上限) 倍（面积按平方缩放，点数按
         * 面积反比下降）后重算，保证最终点数 ≤ 上限。[of] 内部的点数预算走同一套算法，
         * 二者在同尺寸下结果一致。
         *
         * 入参非法（宽 / 高 / 步长非正或非有限）时返回 0，不抛异常。
         */
        fun grainPointsFor(
            widthPx: Float,
            heightPx: Float,
            gridPx: Float,
            probability: Float,
        ): Int = grainPlan(widthPx, heightPx, gridPx, probability).second

        /** 颗粒预算内部实现：返回「最终步长 px」与「最终点数」，供 [of] 与 [grainPointsFor] 共用。 */
        private fun grainPlan(
            widthPx: Float,
            heightPx: Float,
            gridPx: Float,
            probability: Float,
        ): Pair<Float, Int> {
            if (!widthPx.isFinite() || !heightPx.isFinite() || widthPx <= 0f || heightPx <= 0f) {
                return 0f to 0
            }
            val safeGrid = if (gridPx.isFinite() && gridPx > 0f) gridPx else GRAIN_GRID_DP * DENSITY_FALLBACK
            val safeProb = if (probability.isFinite()) probability.coerceIn(0f, 1f) else GRAIN_PROBABILITY

            var grid = safeGrid
            var cells = (widthPx / grid) * (heightPx / grid)
            var expected = cells * safeProb

            if (expected > GRAIN_MAX_POINTS) {
                // 步长放大倍数 = sqrt(期望 / 上限)：步长乘 k，格数与点数都降到 1/k²。
                val scale = sqrt(expected / GRAIN_MAX_POINTS)
                grid *= scale
                cells = (widthPx / grid) * (heightPx / grid)
                expected = cells * safeProb
            }

            val points = expected.toInt().coerceAtMost(GRAIN_MAX_POINTS)
            return grid to points
        }
    }
}
