package io.legado.app.core.search.suggest.history

/**
 * 历史归并：去空白、不分大小写归并且保留首见写法；次数累加、时刻取较晚。
 *
 * 为什么归一与展示分离：判定键要宽松（空格变体、大小写变体视为同词），展示词面要忠实
 * （用户第一次怎么敲就怎么回显）；两件事混在一个字段里会要么漏归并、要么改写用户写法。
 * 本件纯函数，不持有时钟、不读存储；空白查询归一后为空，不构成历史条目。
 */
object HistoryMerge {

    /** 内部分隔符折叠后的单空格；只用于归一判定键，不回写展示词面。 */
    private const val COLLAPSED_SPACE = ' '

    /**
     * 字符级空白折叠：去首尾空白、内部连续空白（含全角空格 U+3000 等 Unicode 空白）
     * 折叠为单空格。不走 `\s` 正则：Java `\s` 默认不认全角空格，会漏折叠。
     */
    private fun foldSpaces(raw: String): String {
        val out = StringBuilder()
        var pendingSpace = false
        for (ch in raw) {
            if (ch.isWhitespace()) {
                if (out.isNotEmpty()) pendingSpace = true
            } else {
                if (pendingSpace) {
                    out.append(COLLAPSED_SPACE)
                    pendingSpace = false
                }
                out.append(ch)
            }
        }
        return out.toString()
    }

    /**
     * 归一判定键：去首尾空白 → 内部连续空白折叠为单空格 → 转小写不分大小写。
     * 纯空白串归一后为空串，调用方据此拒收。
     */
    fun normalize(raw: String): String {
        val folded = foldSpaces(raw)
        return if (folded.isEmpty()) "" else folded.lowercase()
    }

    /** 两个原始词面是否归为同一条历史（按归一判定键比较）。 */
    fun sameKey(a: String, b: String): Boolean = normalize(a) == normalize(b)

    /**
     * 归并两条同键条目：次数累加；时刻取较晚者；词面保留 existing（首见写法）。
     * 调用前须确认两键归一相等；本方法不重复判键。
     */
    fun merge(existing: HistoryEntry, incoming: HistoryEntry): HistoryEntry =
        HistoryEntry(
            keyword = existing.keyword,
            hits = existing.hits + incoming.hits,
            lastUsedAtMs = maxOf(existing.lastUsedAtMs, incoming.lastUsedAtMs),
        )

    /**
     * 整表归并：按归一键分组，同键累加次数 / 取晚时刻 / 保留首见词面；首见出现顺序保留。
     * 归一后为空的条目不入库（空白查询不构成历史）。
     */
    fun consolidate(entries: List<HistoryEntry>): List<HistoryEntry> {
        val ordered = LinkedHashMap<String, HistoryEntry>()
        for (entry in entries) {
            val key = normalize(entry.keyword)
            if (key.isEmpty()) continue
            val prev = ordered[key]
            ordered[key] = if (prev == null) entry else merge(prev, entry)
        }
        return ordered.values.toList()
    }
}
