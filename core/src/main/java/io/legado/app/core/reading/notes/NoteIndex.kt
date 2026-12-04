package io.legado.app.core.reading.notes

import io.legado.app.core.data.source.DegradationLog
import java.util.TreeMap

/**
 * 注疏锚索引：吃 `reading/notes/\*.tsv` 文本（装载函数注入，core 不碰文件系统），
 * 建 `book → line（升序）→ notes` 的只读分组表。
 *
 * 为什么注入 `(relPath) -> Sequence<String>?`：core 零平台依赖，assets / 磁盘读取归装配层；
 * 本件只做确定性解析与分组，纯 JVM 可测。缺文件（装载返 null）不抛：记入 [degraded] 并落
 * [DegradationLog]，其余文件照常入账；全缺则返空索引，查询侧全部返空表。
 *
 * 坏行口径（不抛运行时异常）：列数 ≠ 8、book 空、line 非整数、noteId 空 → 进 [skipped]；
 * 首行表头（首列 `entry`）跳过不计。kind 未登记的条目不丢，落 [NoteKind.GLOSS] 并累计 [unknownKind]。
 */
class NoteIndex private constructor(
    private val byBook: Map<String, TreeMap<Int, List<NoteAnchor>>>,
    /** 解析时跳过的畸形行数；上层可据此发现数据退化，本件不静默丢行。 */
    val skipped: Int,
    /** kind 未登记、回落训诂的条目数；供对账上游是否新增了分类。 */
    val unknownKind: Int,
    /** 装载失败（缺失/不可读）的表 relPath 清单；空表兜底已在构建期完成。 */
    val degraded: List<String>,
) {
    /** 已入账书名，按首次出现顺序。 */
    fun books(): List<String> = byBook.keys.toList()

    /** 某书某行的锚点；未入账返空表（不返 null，避免上层空指针分支）。 */
    fun anchorsAt(book: String, line: Int): List<NoteAnchor> =
        byBook[book]?.get(line).orEmpty()

    /** 某书全部锚点，按行升序展平；供派生索引（音注 / 异文）建表。 */
    fun allAnchors(book: String): List<NoteAnchor> =
        byBook[book]?.values?.flatten().orEmpty()

    /** 全量锚点展平（书按首现序，行升序）。 */
    fun allAnchors(): List<NoteAnchor> =
        byBook.values.flatMap { lines -> lines.values.flatten() }

    /** 入账锚点总数，供对账。 */
    fun total(): Int = allAnchors().size

    /** 某书 [fromLine, toLine] 闭区间内的锚点；端点含边界，行升序。 */
    fun range(book: String, fromLine: Int, toLine: Int): List<NoteAnchor> {
        val lines = byBook[book] ?: return emptyList()
        if (fromLine > toLine) return emptyList()
        return lines.subMap(fromLine, true, toLine, true).values.flatten()
    }

    companion object {
        /** 列序：entry chapter lemma gloss type book line confidence。 */
        private const val COLUMNS = 8

        /**
         * 批量装载：[relPaths] 为注疏表相对路径；[load] 按路径给文本行序列，
         * 返 null 表示该表缺失（降级留痕）。[log] 可选，注入后缺表写入环形缓冲。
         */
        fun build(
            relPaths: List<String>,
            load: (String) -> Sequence<String>?,
            log: DegradationLog? = null,
        ): NoteIndex {
            val grouped = LinkedHashMap<String, TreeMap<Int, MutableList<NoteAnchor>>>()
            var skipped = 0
            var unknownKind = 0
            val degraded = ArrayList<String>()

            relPaths.forEach { relPath ->
                val lines = runCatching { load(relPath) }.getOrNull()
                if (lines == null) {
                    degraded.add(relPath)
                    log?.record(relPath, "注疏表缺失或不可读，锚索引按空表兜底")
                    return@forEach
                }
                var headerSkipped = false
                lines.forEach { raw ->
                    val lineText = raw.trimEnd('\r')
                    if (lineText.isBlank()) return@forEach
                    val fields = lineText.split('\t')
                    if (!headerSkipped) {
                        headerSkipped = true
                        if (fields.firstOrNull() == "entry") return@forEach
                    }
                    if (fields.size != COLUMNS) {
                        skipped++
                        return@forEach
                    }
                    val noteId = fields[0].trim()
                    val lemma = fields[2].trim()
                    val text = fields[3].trim()
                    val kindRaw = fields[4].trim()
                    val book = fields[5].trim()
                    val line = fields[6].trim().toIntOrNull()
                    // noteId / book 空、line 不可解析：锚点定位语义已不成立，进坏行计数。
                    if (noteId.isEmpty() || book.isEmpty() || line == null) {
                        skipped++
                        return@forEach
                    }
                    if (!NoteKind.isKnown(kindRaw)) unknownKind++
                    val anchor = NoteAnchor(
                        book = book,
                        line = line,
                        lemma = lemma,
                        text = text,
                        kind = NoteKind.fromSource(kindRaw),
                        noteId = noteId,
                        source = relPath,
                    )
                    grouped.getOrPut(book) { TreeMap() }
                        .getOrPut(line) { mutableListOf() }
                        .add(anchor)
                }
            }

            // 同行同 lemma 多条：按 noteId 稳定排序；TreeMap 已保证行升序。
            grouped.values.forEach { lines ->
                lines.values.forEach { row ->
                    row.sortWith(compareBy({ it.lemma }, { it.noteId }))
                }
            }
            val resolved: Map<String, TreeMap<Int, List<NoteAnchor>>> =
                grouped.mapValues { (_, lines) -> TreeMap<Int, List<NoteAnchor>>(lines) }
            return NoteIndex(resolved, skipped, unknownKind, degraded.toList())
        }
    }
}
