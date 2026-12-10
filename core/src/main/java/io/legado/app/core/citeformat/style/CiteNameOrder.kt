// CiteNameOrder: 按风格渲染单个著者姓名；集体作者整体原样输出，不做姓/名拆分
package io.legado.app.core.citeformat.style

import io.legado.app.core.citeformat.model.CiteAuthor

object CiteNameOrder {

    // GB=姓前名后直拼；APA=姓, 名首字母.；MLA=姓, 名全名；集体作者三风格均返回机构全称
    fun render(a: CiteAuthor, style: CiteStyle): String {
        if (a.collective) return a.family.trim()
        return when (style) {
            CiteStyle.GB -> trim(a.family) + trim(a.given)
            CiteStyle.APA -> apa(a)
            CiteStyle.MLA -> mla(a)
        }
    }

    // APA: 名只取首字母并加句点；名缺失时只留姓，避免出现悬空句点
    private fun apa(a: CiteAuthor): String {
        val fam = trim(a.family)
        val initial = a.given.trim().firstOrNull()?.toString() ?: ""
        return if (initial.isEmpty()) fam else "$fam, $initial."
    }

    // MLA: 姓, 名全名；名缺失时只留姓，不补多余逗号
    private fun mla(a: CiteAuthor): String {
        val fam = trim(a.family)
        val given = trim(a.given)
        return if (given.isEmpty()) fam else "$fam, $given"
    }

    private fun trim(s: String): String = s.trim()
}
