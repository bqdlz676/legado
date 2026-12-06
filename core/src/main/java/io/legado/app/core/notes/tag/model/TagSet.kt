package io.legado.app.core.notes.tag.model

/**
 * 不可变标签集合：按归并键去重，首见展示名保留；空集由 [Empty] 兜底，永不返回 null。
 *
 * 〔为何不可变〕标签集合参与倒排索引与筛选求值，中途被改会让索引与筛选口径漂移；
 * 增删都返回新集合，原集合不变。
 *
 * @property tags 入集合的标签，按首见次序排列；同归并键只留第一件的展示写法。
 */
data class TagSet(val tags: List<NoteTag>) {

    /** 标签件数。 */
    val size: Int get() = tags.size

    /** 是否为空；空集合走布尔判定，不靠 null。 */
    fun isEmpty(): Boolean = tags.isEmpty()

    /** 按归并键判定是否收录；展示写法不同但归并相同算已收录。 */
    fun contains(tag: NoteTag): Boolean = tags.any { it.sameAs(tag) }

    /** 按归并键判定收录，供筛选层直接拿标签名查。 */
    fun containsKey(mergeKey: String): Boolean = tags.any { it.mergeKey == mergeKey }

    /** 增一件：归并键已在则原样返回，否则追加在末尾。 */
    fun plus(tag: NoteTag): TagSet {
        if (contains(tag)) return this
        return TagSet(tags + tag)
    }

    /** 删一件：按归并键移除；不在集合里也返回新的空态副本，不抛异常。 */
    fun minus(tag: NoteTag): TagSet = TagSet(tags.filterNot { it.sameAs(tag) })

    /** 并集：本集合为先，对方集合里归并键未收录的追加在后。 */
    fun union(other: TagSet): TagSet {
        val merged = tags.toMutableList()
        other.tags.forEach { candidate ->
            if (merged.none { it.sameAs(candidate) }) merged.add(candidate)
        }
        return TagSet(merged)
    }

    /** 交集：两边归并键都收录的标签，次序随本集合。 */
    fun intersect(other: TagSet): TagSet =
        TagSet(tags.filter { kept -> other.tags.any { it.sameAs(kept) } })

    /** 差集：本集合有、对方集合没有的标签，次序随本集合。 */
    fun diff(other: TagSet): TagSet =
        TagSet(tags.filter { kept -> other.tags.none { it.sameAs(kept) } })

    companion object {

        /** 空集合兜底件；任何空结果都回这里，不造 null。 */
        val Empty: TagSet = TagSet(emptyList())

        /** 由原始字符串列表构造：逐件归一，同归并键保留首见写法。 */
        fun of(raw: List<String>): TagSet {
            val kept = mutableListOf<NoteTag>()
            raw.forEach { text ->
                val tag = NoteTag.of(text)
                if (tag.mergeKey.isNotEmpty() && kept.none { it.sameAs(tag) }) {
                    kept.add(tag)
                }
            }
            return TagSet(kept)
        }

        /** 变长便捷构造。 */
        fun of(vararg raw: String): TagSet = of(raw.toList())
    }
}
