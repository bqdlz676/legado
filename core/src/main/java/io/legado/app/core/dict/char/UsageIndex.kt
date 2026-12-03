package io.legado.app.core.dict.char

import io.legado.app.core.data.source.DegradationLog

/**
 * 字级用例条目：某字在某书里的一条书证 / 用例快照。
 *
 * [book] 出处书名原样；[quote] 回源行逐字子串；[sources] 行内来源标签并集；
 * [confidence] 置信档随表缺失为 null。
 */
data class UsageEntry(
    val char: String,
    val book: String,
    val quote: String,
    val sources: List<String>,
    val confidence: String?,
)

/**
 * `char_usage.txt` 用法 / 用例索引：字 → 用例列表（规格称 .tsv，现盘扩展名 .txt，TSV 格式）。
 *
 * 装载函数注入，core 不碰文件系统；坏行不抛并进 [skipped]，缺表落 [degraded] 与
 * [DegradationLog]；无条目时 [usagesOf] 返空表，不编造书证。
 */
class UsageIndex private constructor(
    private val byChar: Map<String, List<UsageEntry>>,
    val skipped: Int,
    val degraded: List<String>,
) {
    /** 某字用例；[limit] 截断条数，limit ≤ 0 返空表；无入账返空表。 */
    fun usagesOf(ch: String, limit: Int = Int.MAX_VALUE): List<UsageEntry> {
        val rows = byChar[ch] ?: return emptyList()
        if (limit <= 0) return emptyList()
        return rows.take(limit)
    }

    /** 已入账字数；对账用。 */
    fun size(): Int = byChar.size

    companion object {
        const val DEFAULT_PATH = "char_usage.txt"
        private const val COLUMNS = 5

        fun build(
            load: (String) -> Sequence<String>?,
            log: DegradationLog? = null,
            relPath: String = DEFAULT_PATH,
        ): UsageIndex {
            val grouped = LinkedHashMap<String, MutableList<UsageEntry>>()
            var skipped = 0
            val degraded = ArrayList<String>()

            val lines = runCatching { load(relPath) }.getOrNull()
            if (lines == null) {
                degraded.add(relPath)
                log?.record(relPath, "用法表缺失或不可读，用例查询按空表兜底")
                return UsageIndex(emptyMap(), skipped, degraded.toList())
            }

            var headerSkipped = false
            lines.forEach { raw ->
                val lineText = raw.trimEnd('\r')
                if (lineText.isBlank()) return@forEach
                if (!headerSkipped) {
                    headerSkipped = true
                    val first = lineText.split('\t').firstOrNull().orEmpty()
                    if (first == "ch" || first.startsWith("#")) return@forEach
                }
                val fields = lineText.split('\t')
                if (fields.size < COLUMNS) {
                    skipped++
                    return@forEach
                }
                val ch = fields[0].trim()
                if (ch.isEmpty()) {
                    skipped++
                    return@forEach
                }
                val sources = fields[3].split(';').map { it.trim() }.filter { it.isNotEmpty() }
                grouped.getOrPut(ch) { mutableListOf() }.add(
                    UsageEntry(
                        char = ch,
                        book = fields[1].trim(),
                        quote = fields[2].trim(),
                        sources = sources,
                        confidence = fields[4].trim().ifEmpty { null },
                    ),
                )
            }
            return UsageIndex(grouped.mapValues { it.value.toList() }, skipped, degraded.toList())
        }
    }
}
