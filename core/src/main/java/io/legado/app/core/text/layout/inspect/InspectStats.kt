package io.legado.app.core.text.layout.inspect

/**
 * 一趟体检的计数统计：检查页数、空页数、偏差总数、各指标命中次数。
 *
 * 计数口径与输入严格对账：[inspectedPages] 不含空页，[emptyPages] 不含检查页；
 * [deviationCount] 等于 [hitsByMetric] 各档次数之和。统计只计数，不做裁决。
 */
data class InspectStats(
    val inspectedPages: Int,
    val emptyPages: Int,
    val deviationCount: Int,
    val hitsByMetric: Map<Metric, Int>,
) {

    companion object {

        /** 从偏差清单汇总；无偏差时命中表为空，不抛空指针。 */
        fun of(
            inspectedPages: Int,
            emptyPages: Int,
            deviations: List<Inspector.Deviation>,
        ): InspectStats {
            val hits = HashMap<Metric, Int>()
            for (d in deviations) {
                hits[d.metric] = (hits[d.metric] ?: 0) + 1
            }
            return InspectStats(
                inspectedPages = inspectedPages,
                emptyPages = emptyPages,
                deviationCount = deviations.size,
                hitsByMetric = hits,
            )
        }
    }
}
