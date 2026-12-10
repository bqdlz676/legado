// CiteDateRender: 出版年渲染；年缺失（0 或负数）输出兜底占位，不引入 java.time
package io.legado.app.core.citeformat.style

import io.legado.app.core.citeformat.model.CiteWork

object CiteDateRender {

    // year: 年为 0 或负数视为未知，输出「[出版年不详]」占位，保证著录串不留空年位
    fun year(w: CiteWork): String =
        if (w.year <= 0) "[出版年不详]" else w.year.toString()
}
