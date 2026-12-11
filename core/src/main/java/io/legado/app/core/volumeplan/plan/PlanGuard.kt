// PlanGuard：规划结果三重校验——首卷从第 0 章起、相邻卷首尾衔接无空洞无重叠、末卷覆盖到最后一章。
package io.legado.app.core.volumeplan.plan

import io.legado.app.core.volumeplan.measure.ChapterMetric

object PlanGuard {

    // 空度量配空区间视为合法；非空度量必须有区间，否则校验失败。
    fun validate(ranges: List<VolumeRange>, metrics: List<ChapterMetric>): Boolean {
        if (metrics.isEmpty()) return ranges.isEmpty()
        if (ranges.isEmpty()) return false
        if (ranges[0].startIndex != 0) return false // 条件一：首卷必须从第 0 章起。
        val last = metrics.size - 1
        if (ranges.last().endIndex != last) return false // 条件三：末卷必须覆盖到最后一章。
        for (i in ranges.indices) {
            val r = ranges[i]
            if (r.startIndex > r.endIndex) return false // 闭区间不得倒置。
            // 条件二：上一卷末章 +1 等于下一卷首章，既不空洞也不重叠。
            if (i > 0 && r.startIndex != ranges[i - 1].endIndex + 1) return false
        }
        return true
    }
}
