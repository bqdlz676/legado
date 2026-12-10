package io.legado.app.core.a2.font2

/**
 * 字体度量（纯 JVM 内核，零平台依赖）。
 * 为什么度量与回退分件：度量回答「这个字号占多大纸面」，回退回答「缺字形换哪支笔」；
 * 一个是几何量、一个是字形覆盖查询，混在一件里会让统计口径互相串账。
 *
 * 〔回落比例口径〕真实上伸 / 下伸由字体度量表给出；取不到时按字号比例兜底：
 * 上伸 0.80、下伸 0.20、行高 1.20、字宽 0.55。比例取自排版常模（ascent≈0.8em、
 * descent≈0.2em、leading≈0.2em、平均字符宽约半 em）；CJK 全角字宽另走渲染层，
 * 本件只给通用兜底，不冒充字体真实度量。
 */
object Metrics {

    /** 上伸回落比例：字号 × 它 ≈ 字顶到基线距离。 */
    const val RATIO_ASCENT: Float = 0.80f

    /** 下伸回落比例：字号 × 它 ≈ 基线到字底距离。 */
    const val RATIO_DESCENT: Float = 0.20f

    /** 行高回落比例：字号 × 它 ≈ 单行纸面高度（含行距）。 */
    const val RATIO_LINE_HEIGHT: Float = 1.20f

    /** 字宽回落比例：字号 × 它 ≈ 半角平均字宽。 */
    const val RATIO_CHAR_WIDTH: Float = 0.55f

    /**
     * 度量回执（不可变纯数据）。
     * @param size 入参字号；[invalid] 为 true 时原样带回便于排障，几何量全部归零。
     * @param ascent 上伸（px）。
     * @param descent 下伸（px）。
     * @param lineHeight 行高（px）。
     * @param charWidth 半角字宽（px）。
     * @param assumed 任一几何量缺省、按比例回落；true 时数值是估算口径，不是字体实测。
     * @param invalid 字号 ≤0；字号非正没有可度量的纸面，几何量不可信。
     */
    data class FontMetrics(
        val size: Float,
        val ascent: Float,
        val descent: Float,
        val lineHeight: Float,
        val charWidth: Float,
        val assumed: Boolean,
        val invalid: Boolean,
    )

    /**
     * 收口度量。
     * @param size 字号（px）；≤0 直接判 [FontMetrics.invalid]，不做比例回落。
     * @param ascent 实测上伸；null 视为缺省，按 [RATIO_ASCENT] 回落。
     * @param descent 实测下伸；null 视为缺省，按 [RATIO_DESCENT] 回落。
     * @param lineHeight 实测行高；null 视为缺省，按 [RATIO_LINE_HEIGHT] 回落。
     * @param charWidth 实测字宽；null 视为缺省，按 [RATIO_CHAR_WIDTH] 回落。
     */
    fun measure(
        size: Float,
        ascent: Float? = null,
        descent: Float? = null,
        lineHeight: Float? = null,
        charWidth: Float? = null,
    ): FontMetrics {
        if (size <= 0f) {
            return FontMetrics(
                size = size,
                ascent = 0f,
                descent = 0f,
                lineHeight = 0f,
                charWidth = 0f,
                assumed = false,
                invalid = true,
            )
        }

        val safeAscent = ascent ?: size * RATIO_ASCENT
        val safeDescent = descent ?: size * RATIO_DESCENT
        val safeLineHeight = lineHeight ?: size * RATIO_LINE_HEIGHT
        val safeCharWidth = charWidth ?: size * RATIO_CHAR_WIDTH
        // 缺任一实测量即标 assumed：回落是估算口径，调用方应知道哪些数不是字体给的。
        val assumed = ascent == null || descent == null || lineHeight == null || charWidth == null

        return FontMetrics(
            size = size,
            ascent = safeAscent,
            descent = safeDescent,
            lineHeight = safeLineHeight,
            charWidth = safeCharWidth,
            assumed = assumed,
            invalid = false,
        )
    }
}
