package io.legado.app.core.dict.char

import io.legado.app.core.data.source.DegradationLog

/**
 * 说文 / 段注查询条目：字头对应一条《说文》释义快照。
 *
 * [fanqie] 反切音、[radical] 所属部首、[confidence] 置信档均随表缺失为 null；
 * [sources] 行内来源标签并集，可回源本条出自哪份辑本。
 */
data class ShuowenEntry(
    val char: String,
    val explain: String,
    val fanqie: String?,
    val radical: String?,
    val sources: List<String>,
    val confidence: String?,
)

/**
 * `char_shuowen.txt` 说文索引：字 → [ShuowenEntry]（规格称 .tsv，现盘扩展名 .txt，TSV 格式）。
 *
 * 装载函数注入，core 不碰文件系统；坏行不抛并进 [skipped]，缺表落 [degraded] 与
 * [DegradationLog]；无条目时 [explainOf] 返 null，不编造训诂。
 */
class ShuowenIndex private constructor(
    private val byChar: Map<String, ShuowenEntry>,
    val skipped: Int,
    val degraded: List<String>,
) {
    /** 某字说文释义；无条目返 null。 */
    fun explainOf(ch: String): String? = byChar[ch]?.explain

    /** 某字完整说文条目；无条目返 null。 */
    fun entryOf(ch: String): ShuowenEntry? = byChar[ch]

    /** 已入账说文条目数；对账用。 */
    fun size(): Int = byChar.size

    companion object {
        const val DEFAULT_PATH = "char_shuowen.txt"
        private const val COLUMNS = 6

        fun build(
            load: (String) -> Sequence<String>?,
            log: DegradationLog? = null,
            relPath: String = DEFAULT_PATH,
        ): ShuowenIndex {
            val grouped = LinkedHashMap<String, ShuowenEntry>()
            var skipped = 0
            val degraded = ArrayList<String>()

            val lines = runCatching { load(relPath) }.getOrNull()
            if (lines == null) {
                degraded.add(relPath)
                log?.record(relPath, "说文表缺失或不可读，说文查询按空表兜底")
                return ShuowenIndex(emptyMap(), skipped, degraded.toList())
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
                val sources = fields[4].split(';').map { it.trim() }.filter { it.isNotEmpty() }
                grouped[ch] = ShuowenEntry(
                    char = ch,
                    explain = fields[1].trim(),
                    fanqie = fields[2].trim().ifEmpty { null },
                    radical = fields[3].trim().ifEmpty { null },
                    sources = sources,
                    confidence = fields[5].trim().ifEmpty { null },
                )
            }
            return ShuowenIndex(grouped, skipped, degraded.toList())
        }
    }
}
