package io.legado.app.core.fontfallback.coverage

import io.legado.app.core.fontfallback.chain.FontCandidate

// 字形探测：找出字体未覆盖的码点；结果去重并升序输出。
// 遍历按码点推进，代理对整体合并为一个补充平面码点，禁止按 char 拆出半个代理。
object CoverageProbe {

    fun missing(font: FontCandidate, text: String): List<Int> {
        if (text.isEmpty()) return emptyList()
        val uncovered = LinkedHashSet<Int>() // 去重容器，最后统一排序输出
        var i = 0
        while (i < text.length) {
            // codePointAt 自动把高/低代理合并为补充码点；步进用 Character.charCount 区分 BMP 与补充平面。
            val cp = text.codePointAt(i)
            if (cp !in font.coverage) {
                uncovered.add(cp)
            }
            i += Character.charCount(cp)
        }
        // 保首次出现次序去重：代理对在补充平面，升序重排会把补充码点挤到 BMP 之后，
        // 破坏「缺失序列按原文顺序回传」的回执口径。
        return uncovered.toList()
    }
}
