package io.legado.app.core.text.layout.inspect

/**
 * 整章观感聚合：各指标最严重偏差落在哪一页、有多少页带偏差、最终结论落哪一档。
 *
 * 为什么只分「可接受 / 需人工」两档，而不是「通过 / 失败」硬闸：
 * 观感问题是程度问题，不是孤行、禁则这类硬规错误——轻微居中漂移、档数贴边并不影响阅读，
 * 一律阻塞交付会把排版链路卡死在人工返工上。故零偏差判可接受；任一指标越容差即转人工复核，
 * 由人判断是否回修，体检层不替交付拍板。
 */
data class ChapterSummary(
    val conclusion: Conclusion,
    val deviatingPageCount: Int,
    val worstByMetric: Map<Metric, WorstHit>,
) {

    /** 整章结论两档：全部在容差内可接受；存在越限偏差需人工复核。 */
    enum class Conclusion { ACCEPTABLE, NEEDS_REVIEW }

    companion object {

        /**
         * 由偏差清单聚合；空页已在 [Inspector] 跳过，不进本层。
         *
         * @param deviations [Inspector] 产出的偏差清单。
         */
        fun build(deviations: List<Inspector.Deviation>): ChapterSummary {
            val worst = HashMap<Metric, WorstHit>()
            val deviatingPages = HashSet<Int>()

            for (d in deviations) {
                deviatingPages += d.pageOrdinal
                val prev = worst[d.metric]
                // 同指标取实测最大；并列时取页序靠前的，保证结果稳定可复现。
                if (prev == null || d.actual > prev.actual ||
                    (d.actual == prev.actual && d.pageOrdinal < prev.pageOrdinal)
                ) {
                    worst[d.metric] = WorstHit(d.pageOrdinal, d.actual)
                }
            }

            val conclusion = if (deviations.isEmpty()) Conclusion.ACCEPTABLE else Conclusion.NEEDS_REVIEW
            return ChapterSummary(
                conclusion = conclusion,
                deviatingPageCount = deviatingPages.size,
                worstByMetric = worst,
            )
        }
    }
}

/** 某指标在整章中最严重的一条：所属页序与实测值。 */
data class WorstHit(
    val pageOrdinal: Int,
    val actual: Float,
)
