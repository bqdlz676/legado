package io.legado.app.core.fontfallback.measure

// 度量报告：宽度、码点总数、回落默认比例的码点数；纯数据载体，无副作用、不接时钟或日志。
data class MeasureReport(
    val width: Float,       // 估算总宽度（em 比例累加值）
    val glyphCount: Int,    // 文本码点总数，含已知与未知
    val fallbackCount: Int  // 未命中字形表、使用默认比例的码点数
)
