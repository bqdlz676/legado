package io.legado.app.core.fontfallback.measure

// 宽度估算：按码点累加字身比例；未知码点回落到默认比例，字符一个都不能丢。
object WidthEstimator {

    // 估算整段文本宽度；未知码点使用 defaultEmRatio，返回纯浮点宽度。
    fun textWidth(
        text: String,
        glyphs: Map<Int, GlyphWidth>,
        defaultEmRatio: Float = 0.5f
    ): Float = report(text, glyphs, defaultEmRatio).width

    // 同时产出计数报告：glyphCount 为码点总数，fallbackCount 为命中默认比例的未知码点数。
    fun report(
        text: String,
        glyphs: Map<Int, GlyphWidth>,
        defaultEmRatio: Float = 0.5f
    ): MeasureReport {
        var width = 0f
        var glyphCount = 0
        var fallbackCount = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            glyphCount++
            val known = glyphs[cp]
            if (known != null) {
                width += known.emRatio
            } else {
                // 未知码点不丢弃：按默认比例计入宽度，并在 fallbackCount 中记账。
                width += defaultEmRatio
                fallbackCount++
            }
            i += Character.charCount(cp)
        }
        return MeasureReport(width = width, glyphCount = glyphCount, fallbackCount = fallbackCount)
    }
}
