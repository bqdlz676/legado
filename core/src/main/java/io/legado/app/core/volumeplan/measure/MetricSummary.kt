// MetricSummary：汇总度量四项指标；average 为浮点均值，纯数据载体，空表兜底由调用方在上游完成。
package io.legado.app.core.volumeplan.measure

data class MetricSummary(
    val total: Int,
    val max: Int,
    val min: Int,
    val average: Float
)
