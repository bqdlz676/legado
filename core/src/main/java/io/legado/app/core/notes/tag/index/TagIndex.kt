package io.legado.app.core.notes.tag.index

import io.legado.app.core.notes.tag.model.NoteTag
import io.legado.app.core.notes.tag.model.TagSet

/**
 * 单个标签的倒排条目：命中的笔记键 + 命中计数。
 *
 * @property keys 笔记键列表；键为稳定串 `章:起:止:摘录`，见 [TagIndex.keyOf]。
 * @property count 命中计数；合并两套索引时按 [TagMerge] 口径相加。
 */
data class IndexEntry(
    val keys: List<String>,
    val count: Int,
)

/**
 * 标签 → 笔记键倒排索引，供快查。
 *
 * 〔键口径〕键由章序、起点、终点、摘录拼成稳定串，不依赖入参次序或对象引用；
 * 同一笔记换对象重建索引，键仍对得上。
 *
 * @property entries 键为标签归并键，值为倒排条目；未收录标签不出现在表里。
 */
data class TagIndex(val entries: Map<String, IndexEntry>) {

    /** 收录的标签归并键个数。 */
    val tagCount: Int get() = entries.size

    /** 按原始标签名查命中键；未收录返回空表，不返回 null。 */
    fun lookup(tag: String): List<String> {
        val key = NoteTag.normalize(tag)
        return entries[key]?.keys.orEmpty()
    }

    /** 按归并取回倒排条目；未收录返回 null 由调用方兜底。 */
    fun entryFor(mergeKey: String): IndexEntry? = entries[mergeKey]

    companion object {

        /** 空索引兜底件；任何空结果都回这里，不造 null。 */
        val Empty: TagIndex = TagIndex(emptyMap())

        /**
         * 拼稳定笔记键：`章:起:止:摘录`。摘录原样入键，分隔符冲突由上层保证摘录不含冒号；
         * 本层只拼装，不转义。
         */
        fun keyOf(chapter: Int, charStart: Int, charEnd: Int, excerpt: String): String =
            "$chapter:$charStart:$charEnd:$excerpt"

        /**
         * 由一批 `笔记键 → 标签集合` 建倒排：每个标签归并键下挂命中的笔记键，
         * 同一笔记键重复出现只留一件；计数按去重后的键数记。
         */
        fun build(records: List<Pair<String, TagSet>>): TagIndex {
            val byTag = LinkedHashMap<String, MutableList<String>>()
            records.forEach { (noteKey, tags) ->
                tags.tags.forEach { tag ->
                    val bucket = byTag.getOrPut(tag.mergeKey) { mutableListOf() }
                    if (noteKey !in bucket) bucket.add(noteKey)
                }
            }
            val entries = byTag.mapValues { (_, keys) -> IndexEntry(keys = keys.toList(), count = keys.size) }
            return TagIndex(entries)
        }
    }
}
