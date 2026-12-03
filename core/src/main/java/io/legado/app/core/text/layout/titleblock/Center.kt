package io.legado.app.core.text.layout.titleblock

/**
 * 题块居中偏移结果。
 *
 * @property offsets 每行在主轴上的起始偏移（px）；横排为横向居中偏移，竖排为整块纵向
 * 居中偏移（各行同一个值）。
 * @property clamped 任一主轴偏移落负区、已钳 0。
 * @property singleLine 题只排一行；单行题不做块内分摊。
 * @property vertical 主轴是否为纵向（竖排）；轴必须显式传入，不按字数猜。
 */
data class CenterResult(
    val offsets: List<Float>,
    val clamped: Boolean,
    val singleLine: Boolean,
    val vertical: Boolean,
)

/**
 * 章首题居中裁决：横排按行居中，竖排按整块纵向居中。
 *
 * 〔换轴口径〕横排每行各自按本行宽在可排宽内居中；竖排版心纵向收束，整块高 = 行数 ×
 * 行高，整块在纵向空间内居中，各行共用同一纵向偏移。两种模式偏移口径不同，调用方必须
 * 显式给 [vertical]，不许默认按横排推。
 * 〔负偏移口径〕居中余量为负（题宽超可排宽）时偏移钳 0 贴主轴起点，标 [clamped]，
 * 不把题挤出版心；超宽部分由 Wrap 的 overflow 另行报告。
 */
object Center {

    /**
     * 算各行居中偏移。
     *
     * @param lines Wrap 交回的题行；空表返空偏移。
     * @param spec 题规格；坏规格时偏移全 0。
     * @param availPx 主轴可用空间（px）；横排为版心宽，竖排为纵向可用高。
     * @param vertical true = 竖排整块纵向居中；false = 横排按行居中。
     */
    fun center(
        lines: List<String>,
        spec: TitleSpec,
        availPx: Float,
        vertical: Boolean,
    ): CenterResult {
        if (spec.invalid || !availPx.isFinite() || availPx <= 0f || lines.isEmpty()) {
            return CenterResult(emptyList(), clamped = false, singleLine = false, vertical = vertical)
        }

        val singleLine = lines.size == 1
        var clamped = false

        val offsets: List<Float> = if (vertical) {
            val blockHeight = lines.size * spec.lineHeightPx
            val raw = (availPx - blockHeight) / 2f
            val off = if (raw < 0f) {
                clamped = true
                0f
            } else raw
            List(lines.size) { off }
        } else {
            lines.map { line ->
                val raw = (availPx - measure(line, spec)) / 2f
                if (raw < 0f) {
                    clamped = true
                    0f
                } else raw
            }
        }

        return CenterResult(offsets, clamped = clamped, singleLine = singleLine, vertical = vertical)
    }

    /** 一行文字宽 = 字数 × 字号 + (字数−1) × 字距；空行宽 0。 */
    private fun measure(line: String, spec: TitleSpec): Float {
        if (line.isEmpty()) return 0f
        val n = line.length
        return n * spec.charSizePx + (n - 1) * spec.charGapPx
    }
}
