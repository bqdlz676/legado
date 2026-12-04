package io.legado.app.core.text.layout.hairline2

import kotlin.math.max

/** 线型：实线 / 虚线 / 双线；未知名经 [LineStyle.resolve] 回落实线并标 assumed。 */
enum class LineStyleKind {
    SOLID,
    DASHED,
    DOUBLE,
}

/**
 * 线型解析结果与几何兜底。
 *
 * @property kind 实际采用的线型；未知输入回落 [LineStyleKind.SOLID]。
 * @property assumed 原始型名无法识别：按实线兜底，供上层追问素材。
 * @property dashPx 虚线画段长（px）；低于最小可见长已被抬升。
 * @property gapPx 虚线段间缝宽（px）。
 * @property spacingPx 双线中心间距（px）；设有下限防止两条线糊成一团。
 */
data class LineStyle(
    val kind: LineStyleKind,
    val assumed: Boolean,
    val dashPx: Float,
    val gapPx: Float,
    val spacingPx: Float,
) {

    companion object {

        /**
         * 按原始型名解析线型；可识别名大小写不敏感，其余一律 unknown → 实线 assumed。
         *
         * @param widthPx 单线宽（px）：双线间距下限按它推，间距不够两条线会挤成一条粗线。
         */
        fun resolve(
            raw: String,
            dashPx: Float,
            gapPx: Float,
            widthPx: Float,
            spacingPx: Float,
        ): LineStyle = when (raw.trim().lowercase()) {
            "solid" -> solid()
            "dashed" -> dashed(dashPx, gapPx)
            "double" -> double(widthPx, spacingPx)
            else -> LineStyle(LineStyleKind.SOLID, assumed = true, 0F, 0F, 0F)
        }

        private fun solid() = LineStyle(LineStyleKind.SOLID, assumed = false, 0F, 0F, 0F)

        private fun dashed(dashPx: Float, gapPx: Float): LineStyle {
            // 画段短于最小可见长会被抹成点，故抬到下限；缝宽同口径兜底：缝太窄会被抗锯齿填没，
            // 虚线看着像实线。
            val dash = max(StrokeScale.MIN_VISIBLE_PX, dashPx)
            val gap = max(StrokeScale.MIN_VISIBLE_PX, gapPx)
            return LineStyle(LineStyleKind.DASHED, assumed = false, dash, gap, 0F)
        }

        private fun double(widthPx: Float, spacingPx: Float): LineStyle {
            // 双线中心间距至少为两倍线宽：两条线各占一份宽，中间再留一份白，才读得出是两条；
            // 下限同时不低于最小可见长，避免窄屏上间距被压没。
            val floorSpacing = max(StrokeScale.MIN_VISIBLE_PX, widthPx * 2F)
            val spacing = max(floorSpacing, spacingPx)
            return LineStyle(LineStyleKind.DOUBLE, assumed = false, 0F, 0F, spacing)
        }
    }
}

