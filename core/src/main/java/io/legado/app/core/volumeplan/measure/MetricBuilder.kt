// MetricBuilder：把标题表与正文表按较短长度对齐生成度量；两表长度不一致时以短表为准，避免越界与悬空章节。
package io.legado.app.core.volumeplan.measure

import io.legado.app.core.textmetrics.count.CharacterCounter

object MetricBuilder {

    // 两表按最短对齐：超长一侧截断，保证章节序号、标题、正文一一对应。
    fun build(titles: List<String>, bodies: List<String>): List<ChapterMetric> {
        val n = minOf(titles.size, bodies.size)
        val out = ArrayList<ChapterMetric>(n)
        for (i in 0 until n) {
            // 可见字符口径复用 CharacterCounter：剔除空白与零宽字符，不可见字符不计入阅读量。
            out.add(ChapterMetric(i, titles[i], CharacterCounter.visible(bodies[i])))
        }
        return out
    }
}
