// CiteValidator: 只汇总缺失项代码，不抛异常，便于上层统一兜底著录占位
package io.legado.app.core.citeformat.model

object CiteValidator {

    // check: 返回缺失项代码清单；TITLE=题名空白，AUTHOR=著者为空，YEAR=年为 0 或负数
    fun check(w: CiteWork): List<String> {
        val missing = mutableListOf<String>()
        if (w.title.isBlank()) missing += "TITLE"
        if (w.authors.isEmpty()) missing += "AUTHOR"
        if (w.year <= 0) missing += "YEAR"
        return missing
    }
}
