package io.legado.app.core.textmetrics.fit

/**
 * 分页切分：把文本切成「本页内容」与「剩余文本」两段。
 * 边界按 Unicode 码点切，绝不把代理对（emoji 等增补平面字符）切成半个。
 */
object PageTrimmer {

    /**
     * @return 第一项为本页内容，第二项为后续剩余；文本不足一页时第二项为空串。
     */
    fun trim(text: String, charsPerLine: Int, linesPerPage: Int): Pair<String, String> {
        val width = if (charsPerLine <= 0) 1 else charsPerLine // 行宽非法兜底 1，保证容量可计算
        val lines = if (linesPerPage <= 0) 1 else linesPerPage // 每页行数非法兜底 1
        val capacity = width * lines
        if (capacity <= 0) return "" to text

        val points = codePoints(text)
        if (points.size <= capacity) return text to ""

        val keep = points.take(capacity)
        val rest = points.drop(capacity)
        return build(keep) to build(rest)
    }

    // 逐码点读取：增补平面字符占两个 Char，必须按 charCount 跳，不能按 Char 下标走。
    private fun codePoints(text: String): List<Int> {
        val list = mutableListOf<Int>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            list.add(cp)
            i += Character.charCount(cp)
        }
        return list
    }

    // 由码点序列重建字符串；appendCodePoint 成对补回高/低代理，避免孤立代理落盘。
    private fun build(points: List<Int>): String {
        val sb = StringBuilder()
        for (cp in points) sb.appendCodePoint(cp)
        return sb.toString()
    }
}
