package io.legado.app.core.metaclean.field

/**
 * 字段别名归一：把中文/异名字段名映射到稳定的 canonical key。
 * 未知 key 不报错，回退为小写原 key，保证新增来源时旧代码可直接接收。
 */
object MetaAliasMap {

    // 别名表：同一语义的多种写法指向同一 canonical key；key 统一小写以利比对。
    private val ALIASES: Map<String, String> = mapOf(
        "作家" to "author",
        "著者" to "author",
        "作者" to "author",
        "分类" to "category",
        "类别" to "category",
        "书名" to "title",
        "简介" to "description"
    )

    /** 先 trim 再小写查表；未命中时返回小写原 key，避免大小写造成同义字段分裂。 */
    fun canonical(key: String): String {
        val trimmed = key.trim().lowercase()
        return ALIASES[trimmed] ?: trimmed
    }
}
