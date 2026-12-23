package io.legado.app.core.notes.tag.model

/**
 * 别名表：别名（归并键）→ 正式名。
 *
 * 〔两跳上限〕别名可能再挂别名，链式解析最多走两跳就落定，不再追第三跳，避免长链
 * 拖慢筛选；环检测发现回到已访问节点时兜底返回入参原名，不把环解成空。
 *
 * @property entries 键为归一化后的别名归并键，值为正式名（展示写法）。
 */
data class TagAlias(val entries: Map<String, String>) {

    /**
     * 解析别名到正式名。
     *
     * 口径：第一跳取 `entries[归一(入参)]`，缺映射则返回入参原名；第二跳取
     * `entries[归一(第一跳结果)]`，缺映射则返回第一跳结果；第二跳结果归一后回到
     * 起点或第一跳（成环）时兜底返回入参原名。
     *
     * @param alias 原始别名文本；返回前的原名兜底取其去首尾空白写法。
     */
    fun resolve(alias: String): String {
        val original = alias.trim()
        val startKey = NoteTag.normalize(alias)
        if (startKey.isEmpty()) return original

        val first = entries[startKey] ?: return original
        val firstKey = NoteTag.normalize(first)

        val second = entries[firstKey] ?: return first.trim()
        val secondKey = NoteTag.normalize(second)

        // 环检测：第二跳回到起点别名，或绕回第一跳自身，都按环兜底原名。
        if (secondKey == startKey || secondKey == firstKey) return original
        return second.trim()
    }

    companion object {

        /** 空别名表：任何入参都原样返回。 */
        val Empty: TagAlias = TagAlias(emptyMap())

        /** 由 别名→正式名 原始对构造；键先归一化，值保留写法。 */
        fun of(pairs: Map<String, String>): TagAlias {
            val normalized = pairs.mapKeys { NoteTag.normalize(it.key) }
                .filterKeys { it.isNotEmpty() }
            return TagAlias(normalized)
        }
    }
}
