// VolumeReport：分卷报告快照；volumes 为卷数，maxChars/minChars 为单卷字数极值，imbalance 为不均衡度。
package io.legado.app.core.volumeplan.report

data class VolumeReport(
    val volumes: Int,
    val maxChars: Int,
    val minChars: Int,
    val imbalance: Float
)
