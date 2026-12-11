package io.legado.app.core.bookidentity.norm

/**
 * 归一后的书名/作者对：匹配与合并流程只比较规范串，不接触原始脏数据。
 */
data class NormPair(
    val title: String,
    val author: String
)
