package io.legado.app.core.text.layout.indexrow

/**
 * 归组后的一行：条目本体 + 是否落在孤儿卷组。
 *
 * @property entry 索引项。
 * @property orphan 本行属孤儿卷组（无卷可归的 CHAPTER 单独成组）。
 */
data class GroupRow(
    val entry: Entry,
    val orphan: Boolean,
)

/**
 * 卷组：同一 volumeId 的条目归并到一组。
 *
 * @property volumeId 卷标识；null 为根级组或孤儿卷组。
 * @property rows 组内条目，按层级与原始顺序排定。
 * @property merged 该卷曾非连续复现，条目被并回首次出现的位置。
 */
data class Group(
    val volumeId: String?,
    val rows: List<GroupRow>,
    val merged: Boolean,
)

/**
 * 归组结果：组表、空集 / 超上限留痕、被并回已有组的条目数。
 *
 * 〔口径〕空章名剔出索引；其余按 volumeId 归组，组内按 level（WORK 在前，其次 VOLUME，
 * CHAPTER 最后）与原始顺序稳定排序；同一 volumeId 非连续复现时并到首次出现的组，标
 * [merged]；orphanVolume 条目各自单独成组；组数超可注入上限标 [overCap]，但组表不截断
 * —— 截断会让后续反查组号整体错位。
 */
data class Grouped(
    val groups: List<Group>,
    val empty: Boolean,
    val overCap: Boolean,
    val mergedCount: Int,
) {

    companion object {

        /** 可注入组数上限；超出标 overCap 但不截断。 */
        const val DEFAULT_GROUP_CAP: Int = 2000

        // 根级组键：WORK / VOLUME 未带卷号时并入同一根组，组内层级排序兜底。
        private const val ROOT_KEY = "__root__"

        /** 层级排序位次：WORK 最前，VOLUME 居中，CHAPTER 最后。 */
        private fun levelRank(level: RowLevel): Int = when (level) {
            RowLevel.WORK -> 0
            RowLevel.VOLUME -> 1
            RowLevel.CHAPTER -> 2
        }

        /**
         * 按卷归组。
         *
         * @param entries 索引项表；空表标 [Grouped.empty]。
         * @param cap 组数上限，缺省 [DEFAULT_GROUP_CAP]。
         */
        fun group(entries: List<Entry>, cap: Int = DEFAULT_GROUP_CAP): Grouped {
            if (entries.isEmpty()) {
                return Grouped(groups = emptyList(), empty = true, overCap = false, mergedCount = 0)
            }

            // 只剔空章名；层级未知的条目仍按 CHAPTER 留在索引内，留痕归统计层。
            val valid = entries.mapIndexed { index, entry -> index to entry }
                .filter { (_, entry) -> entry.title.isNotBlank() }

            val order = mutableListOf<String>()
            val buckets = mutableMapOf<String, MutableList<Pair<Int, Entry>>>()
            val reunionKeys = mutableSetOf<String>()
            var mergedCount = 0
            var lastKey: String? = null

            valid.forEach { (origIndex, entry) ->
                val key = keyOf(entry)
                val bucket = buckets[key]
                if (bucket == null) {
                    buckets[key] = mutableListOf(origIndex to entry)
                    order.add(key)
                } else {
                    bucket.add(origIndex to entry)
                    mergedCount += 1
                    // 非连续复现：上一条目不属于本卷，才记一次合并回并。
                    if (lastKey != key) reunionKeys.add(key)
                }
                lastKey = key
            }

            val groups = order.map { key ->
                val bucket = buckets[key]!!
                val sorted = bucket.sortedWith(
                    compareBy({ levelRank(it.second.level) }, { it.first })
                )
                val orphan = key.startsWith("orphan:")
                Group(
                    volumeId = if (key.startsWith("vol:")) key.removePrefix("vol:") else null,
                    rows = sorted.map { (_, entry) -> GroupRow(entry = entry, orphan = orphan) },
                    merged = key in reunionKeys,
                )
            }

            val overCap = groups.size > cap
            return Grouped(
                groups = groups,
                empty = false,
                overCap = overCap,
                mergedCount = mergedCount,
            )
        }

        /** 归组键：孤儿章各自独占一键；有卷号归卷；其余根级条目并入根组。 */
        private fun keyOf(entry: Entry): String = when {
            entry.orphanVolume -> "orphan:${entry.id}"
            !entry.volumeId.isNullOrBlank() -> "vol:${entry.volumeId}"
            else -> ROOT_KEY
        }
    }
}
