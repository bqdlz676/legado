package io.legado.app.core.render.glyph2

import kotlin.math.max

/**
 * 字形度量只读结果：前进宽 / 字高 / 基线 / 升部 / 降部。
 *
 * 口径：纯 JVM 内核不接字体引擎轮廓解析，缺字段按标称字号比例占位，
 * 真实轮廓度量由装配端接字体引擎后回填。
 * 兜底理由：缺字段若返 0，排版会把下一字叠上来；按比例给占位宽高，
 * 缺字也占一格、不压后排，问题可被上层一眼看出。
 *
 * @param advanceWidth 前进宽（排版走格宽度）
 * @param height 字面高度
 * @param baseline 基线距字面顶的距离
 * @param ascent 升部高度（基线以上）
 * @param descent 降部高度（基线以下）
 * @param fellBack 任一字段走了比例兜底
 * @param invalid 字号非正，度量值不可信
 */
data class Metric2(
    val advanceWidth: Double,
    val height: Double,
    val baseline: Double,
    val ascent: Double,
    val descent: Double,
    val fellBack: Boolean,
    val invalid: Boolean,
) {

    companion object {
        /** 宽占字号比例（等宽占位估值）。 */
        const val WIDTH_FRACTION = 0.55

        /** 基线占字号比例。 */
        const val BASELINE_FRACTION = 0.8

        /** 升部占字号比例。 */
        const val ASCENT_FRACTION = 0.8

        /** 降部占字号比例。 */
        const val DESCENT_FRACTION = 0.2

        /**
         * 度量单个字形。
         *
         * @param sizePx 标称字号（像素）；≤0 判 invalid，全 0 返回，不返 null 不抛异常
         * @param width 给定前进宽；null 走宽比例兜底
         * @param height 给定字高；null 走字号等比兜底
         * @param baseline 给定基线；null 走基线比例兜底
         * @param ascent 给定升部；null 走升部比例兜底
         * @param descent 给定降部；null 走降部比例兜底
         */
        fun measure(
            sizePx: Double,
            width: Double? = null,
            height: Double? = null,
            baseline: Double? = null,
            ascent: Double? = null,
            descent: Double? = null,
        ): Metric2 {
            // 非法字号：全字段归零，invalid 标记，禁止把负字号带进排版。
            if (sizePx <= 0.0) {
                return Metric2(0.0, 0.0, 0.0, 0.0, 0.0, fellBack = false, invalid = true)
            }
            val w = width ?: sizePx * WIDTH_FRACTION
            val h = height ?: sizePx
            val b = baseline ?: sizePx * BASELINE_FRACTION
            val a = ascent ?: sizePx * ASCENT_FRACTION
            val d = descent ?: sizePx * DESCENT_FRACTION
            val fell = width == null || height == null || baseline == null ||
                ascent == null || descent == null
            // 负宽高无物理意义，钳到 0；不静默改号，fellBack 已标明来源。
            return Metric2(
                advanceWidth = max(w, 0.0),
                height = max(h, 0.0),
                baseline = max(b, 0.0),
                ascent = max(a, 0.0),
                descent = max(d, 0.0),
                fellBack = fell,
                invalid = false,
            )
        }
    }
}
