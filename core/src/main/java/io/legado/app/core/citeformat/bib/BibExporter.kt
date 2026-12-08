// BibExporter: 批量把 CiteWork 列表导出为 BibBlock；同一引用键重复时追加 -2/-3 后缀
package io.legado.app.core.citeformat.bib

import io.legado.app.core.citeformat.model.CiteWork
import io.legado.app.core.citeformat.style.CiteFormatter
import io.legado.app.core.citeformat.style.CiteStyle

object BibExporter {

    // build: 依次生成 key；同一归一化键第二次起加 -2、-3… 后缀，保证块内引用键唯一
    fun build(works: List<CiteWork>, style: CiteStyle): List<BibBlock> {
        val used = mutableMapOf<String, Int>()
        return works.map { w ->
            val base = keyOf(w)
            val count = used.getOrDefault(base, 0) + 1
            used[base] = count
            val key = if (count == 1) base else "$base-$count"
            BibBlock(key, style, listOf(CiteFormatter.format(w, style)))
        }
    }

    // key: 首著者姓氏（集体作者取机构名）+ 年，全小写；年缺失时用 unknown 占位，避免空键
    private fun keyOf(w: CiteWork): String {
        val surname = w.authors.firstOrNull()?.family?.trim()?.lowercase().orEmpty()
        val year = if (w.year > 0) w.year.toString() else "unknown"
        return "$surname$year".lowercase()
    }
}
