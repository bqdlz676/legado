// CiteAuthor: 著者条目；collective=true 表示机构/集体作者，姓名环节不做姓与名拆分
package io.legado.app.core.citeformat.model

// family=姓氏（集体作者时存机构全称），given=名字（集体作者时留空），collective 标记机构作者
data class CiteAuthor(
    val family: String,
    val given: String,
    val collective: Boolean = false
)
