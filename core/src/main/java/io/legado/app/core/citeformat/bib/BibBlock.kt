// BibBlock: 单条文献在参考书目中的成块结果，含引用键、所用风格与著录行
package io.legado.app.core.citeformat.bib

import io.legado.app.core.citeformat.style.CiteStyle

// key=引用键（姓氏+年小写，重复带 -2/-3 后缀），style=著录风格，lines=渲染后的著录行
data class BibBlock(
    val key: String,
    val style: CiteStyle,
    val lines: List<String>
)
