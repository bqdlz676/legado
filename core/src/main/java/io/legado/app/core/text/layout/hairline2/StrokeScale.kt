package io.legado.app.core.text.layout.hairline2

/**
 * 发丝线宽档位：0.5 / 0.75 / 1.0 / 1.5 dp。
 *
 * 为什么只设四档：排版层只需要「比正文细一档、常规线、强调线」三档视觉重量，
 * 中间档由密度换算覆盖；档位越少，上层主题越不容易挑出互相打架的线宽。
 */
enum class HairlineWidthTier(val dp: Float) {
    /** 最细档：分隔线、书口辅助线。 */
    HALF(0.5F),

    /** 次细档：题注与正文之间的弱分隔。 */
    THREE_QUARTER(0.75F),

    /** 常规档：框线、栏线。 */
    ONE(1.0F),

    /** 强调档：章节起首重线。 */
    ONE_HALF(1.5F),
}

/**
 * 一档线宽换算结果（dp → px）与可见性标记。
 *
 * @property tier 实际采用的档位；密度非法回落时为 [HairlineWidthTier.ONE]。
 * @property px 按屏幕密度换算后的物理像素宽。
 * @property assumed 密度 ≤0 属非法输入：无法真换算，按兜底密度折算并标 assumed，供上层追因。
 * @property hairline 换算后宽低于 [MIN_VISIBLE_PX]，单像素覆盖不足，只能按发丝处理。
 * @property compensation 抗锯齿补偿系数：发丝线按 MIN_VISIBLE_PX/px 抬视觉权重，非发丝为 1。
 */
data class StrokeScale(
    val tier: HairlineWidthTier,
    val px: Float,
    val assumed: Boolean,
    val hairline: Boolean,
    val compensation: Float,
) {

    companion object {

        /**
         * 单像素可稳定分出非零覆盖的几何下限：0.5px。
         * 为什么是 0.5：LCD 按逐像素覆盖度取样，窄于半格的线在一个扫描行内平均覆盖不足
         * 半格，抗锯齿加权后亮度趋近背景，肉眼等于没画；0.5px 是覆盖度还能留下可见痕迹的下限。
         */
        const val MIN_VISIBLE_PX: Float = 0.5F

        /** 非法密度兜底所用的换算比：拿不到真密度时按 1:1 算，不做臆测放大。 */
        private const val FALLBACK_DENSITY: Float = 1.0F

        /**
         * 把指定档位按密度换算成 px 并打可见性标记。
         * density ≤0 或非有限值判 invalid：回落 1.0 档、按兜底密度换算，assumed 置位。
         */
        fun scale(tier: HairlineWidthTier, density: Float): StrokeScale {
            val invalidDensity = density <= 0F || !density.isFinite()
            val actualTier = if (invalidDensity) HairlineWidthTier.ONE else tier
            val ratio = if (invalidDensity) FALLBACK_DENSITY else density
            val px = actualTier.dp * ratio
            val hairline = px < MIN_VISIBLE_PX
            val compensation = when {
                px <= 0F -> 1F
                hairline -> MIN_VISIBLE_PX / px
                else -> 1F
            }
            return StrokeScale(
                tier = actualTier,
                px = px,
                assumed = invalidDensity,
                hairline = hairline,
                compensation = compensation,
            )
        }
    }
}

