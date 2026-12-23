// ReportBuilder：由区间列表汇总报告；空表四项全 0，imbalance 回 0f，避免除零与未定义极值。
package io.legado.app.core.volumeplan.report

import io.legado.app.core.volumeplan.plan.VolumeRange

object ReportBuilder {

    // 空表兜底：卷数与极值均为 0，不均衡度直接 0f，不进入极值扫描。
    fun build(ranges: List<VolumeRange>): VolumeReport {
        if (ranges.isEmpty()) return VolumeReport(0, 0, 0, 0f)
        var max = 0
        var min = Int.MAX_VALUE
        for (r in ranges) {
            if (r.chars > max) max = r.chars
            if (r.chars < min) min = r.chars
        }
        return VolumeReport(ranges.size, max, min, ImbalanceCalc.of(ranges))
    }
}
