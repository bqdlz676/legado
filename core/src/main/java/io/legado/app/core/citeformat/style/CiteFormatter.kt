// CiteFormatter: 按风格把 CiteWork 拼成著录串；著者超 3 人时省略为「等 / et al.」
package io.legado.app.core.citeformat.style

import io.legado.app.core.citeformat.model.CiteAuthor
import io.legado.app.core.citeformat.model.CiteWork

object CiteFormatter {

    // GB: 作者. 题名[M]. 出版者, 年.；APA: 作者 (年). 题名.；MLA: 作者. 题名. 出版者, 年.
    fun format(w: CiteWork, style: CiteStyle): String {
        val authors = renderAuthors(w.authors, style)
        val title = w.title.trim()
        val publisher = w.publisher.trim()
        val year = CiteDateRender.year(w)
        return when (style) {
            CiteStyle.GB -> "$authors. $title[M]. $publisher, $year."
            CiteStyle.APA -> "$authors ($year). $title."
            CiteStyle.MLA -> "$authors. $title. $publisher, $year."
        }
    }

    // 著者超过 3 人：GB 省略为「等」，APA/MLA 省略为「et al.」；不超过 3 人全部列出
    private fun renderAuthors(authors: List<CiteAuthor>, style: CiteStyle): String {
        if (authors.isEmpty()) return ""
        val names = authors.map { CiteNameOrder.render(it, style) }
        val suffix = if (style == CiteStyle.GB) "等" else "et al."
        val shown = if (names.size > 3) names.take(3) + listOf(suffix) else names
        // GB 用顿号分隔中文著者；APA/MLA 沿用英文逗号分隔，贴合各自风格惯例
        return shown.joinToString(if (style == CiteStyle.GB) "、" else ", ")
    }
}
