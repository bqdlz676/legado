// BibDedupe: 按归一化题名+年去重；保留首现顺序，返回剩余列表与被剔除的重复条数
package io.legado.app.core.citeformat.bib

import io.legado.app.core.citeformat.model.CiteWork

object BibDedupe {

    // unique: 归一化=题名字小写并压缩空白，再并入年份；同键只留首现，第二返回值为重复数
    fun unique(works: List<CiteWork>): Pair<List<CiteWork>, Int> {
        val seen = mutableSetOf<String>()
        val kept = mutableListOf<CiteWork>()
        var dup = 0
        for (w in works) {
            val norm = normalize(w)
            if (seen.add(norm)) {
                kept += w
            } else {
                dup += 1
            }
        }
        return kept to dup
    }

    // normalize: 年份并入键，避免同年异题误并；空白压缩用纯字符扫描，不依赖正则或外部库
    private fun normalize(w: CiteWork): String {
        val title = collapseSpaces(w.title.trim().lowercase())
        return "$title|${w.year}"
    }

    // collapseSpaces: 把连续空白压成单个空格并去首尾空白，规避 Regex 与 locale 差异
    private fun collapseSpaces(s: String): String {
        val out = StringBuilder()
        var prevSpace = true
        for (ch in s) {
            if (ch.isWhitespace()) {
                if (!prevSpace) out.append(' ')
                prevSpace = true
            } else {
                out.append(ch)
                prevSpace = false
            }
        }
        return out.toString().trimEnd()
    }
}
