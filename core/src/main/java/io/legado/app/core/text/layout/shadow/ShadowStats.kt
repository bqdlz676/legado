package io.legado.app.core.text.layout.shadow

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 一趟投影的计数回放：层数、flat / clamped 次数、最大模糊半径、最大偏移、累积不透明度。
 * 统计只读结果，不回写层级 / 双影 / 单层参数；口径与同系各包一致。
 *
 * 〔累积不透明度口径〕多层半透明影叠放按 Porter-Duff over 递推：
 * 合透明度 = 1 − ∏(1 − αᵢ)，非算术平均；结果钳 [0,1]，叠满不溢出 1。
 *
 * @property layerCount 参与拼放的投影层数。
 * @property flatCount 平面层（零投影）出现次数。
 * @property clampedCount 层级 / 密度 / 单层参数被钳制过的次数合计。
 * @property maxBlurPx 各层最大模糊半径（px）。
 * @property maxOffsetPx 各层最大轴向偏移（px，取 |dx|、|dy| 较大者取整）。
 * @property accumulatedAlpha 累积不透明度（[0,1]，over 公式）。
 */
data class ShadowStats(
    val layerCount: Int,
    val flatCount: Int,
    val clampedCount: Int,
    val maxBlurPx: Int,
    val maxOffsetPx: Int,
    val accumulatedAlpha: Double,
) {

    companion object {

        /**
         * 由层级规格与双影拼单页快照。层数取双影两层；flat 记层级规格；
         * clamped 记层级钳制 + 密度钳制 + 各单层参数钳制之和；空列表兜底全零不抛。
         */
        fun from(elevation: Elevation, stack: StackShadow): ShadowStats {
            val layers = stack.layers
            val clampedCount = (if (elevation.clamped) 1 else 0) +
                (if (stack.densityClamped) 1 else 0) +
                layers.count { it.clamped }
            val maxBlur = layers.maxOfOrNull { it.blurPx } ?: 0
            val maxOffset = layers.maxOfOrNull { layer ->
                max(abs(layer.dx), abs(layer.dy)).roundToInt()
            } ?: 0
            return ShadowStats(
                layerCount = layers.size,
                flatCount = if (elevation.flat) 1 else 0,
                clampedCount = clampedCount,
                maxBlurPx = maxBlur.coerceAtLeast(0),
                maxOffsetPx = maxOffset.coerceAtLeast(0),
                accumulatedAlpha = combineAlpha(layers.map { it.alpha }),
            )
        }

        /**
         * over 公式递推合透明度：1 − ∏(1 − αᵢ)；alpha 越 [0,1] 先兜端点，
         * 结果钳 [0,1]。空列表记 0.0，不除零、不抛。
         */
        fun combineAlpha(alphas: List<Double>): Double {
            if (alphas.isEmpty()) return 0.0
            var residual = 1.0
            for (raw in alphas) {
                val a = when {
                    !raw.isFinite() -> if (raw > 1.0) 1.0 else 0.0
                    raw < 0.0 -> 0.0
                    raw > 1.0 -> 1.0
                    else -> raw
                }
                residual *= 1.0 - a
            }
            return (1.0 - residual).coerceIn(0.0, 1.0)
        }

        /**
         * 汇总一批快照：层数 / 三类次数累加；最大模糊 / 最大偏移取各页极值；
         * 累积不透明度按 over 公式把各页合透明度再叠一次。空列表记全零。
         */
        fun summarize(pages: List<ShadowStats>): ShadowStats {
            if (pages.isEmpty()) {
                return ShadowStats(0, 0, 0, 0, 0, 0.0)
            }
            return ShadowStats(
                layerCount = pages.sumOf { it.layerCount },
                flatCount = pages.sumOf { it.flatCount },
                clampedCount = pages.sumOf { it.clampedCount },
                maxBlurPx = pages.maxOf { it.maxBlurPx },
                maxOffsetPx = pages.maxOf { it.maxOffsetPx },
                accumulatedAlpha = combineAlpha(pages.map { it.accumulatedAlpha }),
            )
        }
    }
}
