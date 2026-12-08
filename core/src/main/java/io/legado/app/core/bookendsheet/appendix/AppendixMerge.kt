package io.legado.app.core.bookendsheet.appendix

object AppendixMerge {

    /**
     * 按 key 合并两组附录：second 覆盖同 key 的 first 条目；
     * 输出顺序保首现顺序——first 中先出现的 key 位置保留，second 独有的 key 追加在末尾。
     */
    fun mergeByKey(first: List<AppendixEntry>, second: List<AppendixEntry>): List<AppendixEntry> {
        val byKey = LinkedHashMap<String, AppendixEntry>() // LinkedHashMap 保首现插入顺序
        for (entry in first) byKey[entry.key] = entry
        for (entry in second) byKey[entry.key] = entry // 同 key 后写覆盖先写
        return byKey.values.toList()
    }
}
