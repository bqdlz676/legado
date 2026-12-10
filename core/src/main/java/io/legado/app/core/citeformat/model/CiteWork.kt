// CiteWork: 被著录的文献条目，承载题名/著者/出版者/年份/链接/访问日期，纯数据不做渲染
package io.legado.app.core.citeformat.model

// title=题名（空串视为缺失），authors=著者列表（空列表视为缺失），publisher=出版者，
// year=出版年（0=缺失），url=来源链接，accessed=网络文献访问日期（纸质文献可为 null）
data class CiteWork(
    val title: String,
    val authors: List<CiteAuthor>,
    val publisher: String,
    val year: Int,
    val url: String,
    val accessed: CiteDate?
)
