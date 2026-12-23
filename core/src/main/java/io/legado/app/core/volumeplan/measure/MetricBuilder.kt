// MetricBuilder：把标题表与正文表按较短长度对齐生成度量；两表长度不一致时以短表为准，避免越界与悬空章节。
package io.legado.app.core.volumeplan.measure

object MetricBuilder {

    // 两表按最短对齐：超长一侧截断，保证章节序号、标题、正文一一对应。
    fun build(titles: List<String>, bodies: List<String>): List<ChapterMetric> {
        val n = minOf(titles.size, bodies.size)
        val out = ArrayList<ChapterMetric>(n)
        for (i in 0 until n) {
            out.add(ChapterMetric(i, titles[i], countNonWhitespace(bodies[i])))
        }
        return out
    }

    // 去空白计字：遍历剔除所有空白字符（空格、全角空格、换行、制表符等）后统计长度；空白不计入阅读量。
    private fun countNonWhitespace(body: String): Int {
        if (body.isEmpty()) return 0
        var n = 0
        for (c in body) {
            if (!c.isWhitespace()) n++
        }
        return n
    }
}
