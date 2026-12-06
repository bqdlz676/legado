package io.legado.app.core.notes.tag.index

/**
 * 两套倒排索引合并：同名标签归并到一条，计数相加。
 *
 * 〔计数口径〕计数按两套索引原计数相加（不去重抵消），反映两套来源各自的命中量；
 * 键列表则取并集去重，先 A 后 B，避免同一笔记键在倒排里占两行。
 */
object TagMerge {

    fun merge(a: TagIndex, b: TagIndex): TagIndex {
        val merged = LinkedHashMap<String, IndexEntry>()

        a.entries.forEach { (key, entry) -> merged[key] = entry }

        b.entries.forEach { (key, other) ->
            val existing = merged[key]
            if (existing == null) {
                merged[key] = other
            } else {
                val keys = existing.keys.toMutableList()
                other.keys.forEach { noteKey ->
                    if (noteKey !in keys) keys.add(noteKey)
                }
                val count = existing.count + other.count
                merged[key] = IndexEntry(keys = keys.toList(), count = count)
            }
        }

        return TagIndex(merged)
    }
}
