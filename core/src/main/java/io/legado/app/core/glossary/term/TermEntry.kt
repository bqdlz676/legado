package io.legado.app.core.glossary.term

/**
 * 词条模型：id 为稳定标识；reading 读音允许为空串；tags 供分类筛选。
 * 适用条件：纯数据载体，不持有渲染、持久化或复习调度逻辑。
 */
data class TermEntry(
    val id: String,
    val word: String,
    val reading: String,
    val definition: String,
    val tags: List<String>
)
