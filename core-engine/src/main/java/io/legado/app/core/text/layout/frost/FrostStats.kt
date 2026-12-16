package io.legado.app.core.text.layout.frost

import kotlin.math.abs

/**
 * 磨砂一趟使用的计数回放：clamped / invalid / collapsed 三类次数、采样区面积占比、
 * 平均噪点绝对值、平均辉光。统计只读结果，不回写规格 / 核 / 窗口；口径与同系三件一致。
 *
 * 〔占比口径〕面积比 = 采样区面积 / 整层面积，用实数 0..1，不用百分比；整层面积 ≤0
 * 记 0.0，不除零。噪点均值取绝对值平均（正负颗粒不互抵）；辉光均值按样本算术平均。
 *
 * @property clampedCount 规格被钳制过的次数（单页快照为 0 或 1）。
 * @property invalidCount 高斯核归一化不合法的次数。
 * @property collapsedCount 采样区塌陷的次数。
 * @property sampleAreaRatio 采样区面积占整层面积比（0..1 实数）。
 * @property meanAbsGrain 采样噪点绝对值平均；空样本记 0.0。
 * @property meanGlow 采样辉光算术平均；空样本记 0.0。
 */
data class FrostStats(
    val clampedCount: Int,
    val invalidCount: Int,
    val collapsedCount: Int,
    val sampleAreaRatio: Double,
    val meanAbsGrain: Double,
    val meanGlow: Double,
) {

    companion object {

        /**
         * 由规格、核、窗口与两类样本拼单页快照。缺件不抛：规格缺则 clamped 记 0，
         * 核缺则 invalid 记 0，窗口缺或塌陷则采样区面积记 0。
         */
        fun from(
            spec: FrostSpec?,
            kernel: BlurKernel?,
            window: InsetWindow?,
            layerW: Int,
            layerH: Int,
            grainSamples: List<Double>,
            glowSamples: List<Double>,
        ): FrostStats {
            val layerArea = layerW.coerceAtLeast(0) * layerH.coerceAtLeast(0)
            val sampleArea = if (window == null || window.collapsed) {
                0
            } else {
                window.widthPx * window.heightPx
            }
            val ratio = if (layerArea > 0) sampleArea.toDouble() / layerArea else 0.0
            val meanAbsGrain = if (grainSamples.isEmpty()) {
                0.0
            } else {
                grainSamples.sumOf { abs(it) } / grainSamples.size
            }
            val meanGlow = if (glowSamples.isEmpty()) {
                0.0
            } else {
                glowSamples.sum() / glowSamples.size
            }

            return FrostStats(
                clampedCount = if (spec?.clamped == true) 1 else 0,
                invalidCount = if (kernel?.invalid == true) 1 else 0,
                collapsedCount = if (window?.collapsed == true) 1 else 0,
                sampleAreaRatio = ratio,
                meanAbsGrain = meanAbsGrain,
                meanGlow = meanGlow,
            )
        }

        /**
         * 汇总一批快照：三类次数累加；占比与两类均值取各页算术平均。
         * 空列表记全零，不除零、不抛。
         */
        fun summarize(pages: List<FrostStats>): FrostStats {
            if (pages.isEmpty()) {
                return FrostStats(0, 0, 0, 0.0, 0.0, 0.0)
            }
            return FrostStats(
                clampedCount = pages.sumOf { it.clampedCount },
                invalidCount = pages.sumOf { it.invalidCount },
                collapsedCount = pages.sumOf { it.collapsedCount },
                sampleAreaRatio = pages.map { it.sampleAreaRatio }.average(),
                meanAbsGrain = pages.map { it.meanAbsGrain }.average(),
                meanGlow = pages.map { it.meanGlow }.average(),
            )
        }
    }
}
