package io.legado.app.core.fontfallback.measure

// 单字宽模型：码点与其字身比例（em 的分数）；纯数值，不读取真实字体度量表。
data class GlyphWidth(
    val codepoint: Int,  // Unicode 码点
    val emRatio: Float   // 宽度占 em 行高的比例，如 0.5 为半角宽
)
