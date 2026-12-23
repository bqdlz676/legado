// MetricFilter：剔除字数低于下限的空章节；minChars<=0 一律按 1 处理，避免负下限放行空章。
package io.legado.app.core.volumeplan.measure

object MetricFilter {

    // 下限兜底为 1：0 与负值语义上等同“至少保留一个字”，空章仍需剔除。
    fun dropEmpty(metrics: List<ChapterMetric>, minChars: Int = 1): List<ChapterMetric> {
        val limit = if (minChars <= 0) 1 else minChars
        val out = ArrayList<ChapterMetric>()
        for (m in metrics) {
            if (m.chars >= limit) out.add(m)
        }
        return out
    }
}
