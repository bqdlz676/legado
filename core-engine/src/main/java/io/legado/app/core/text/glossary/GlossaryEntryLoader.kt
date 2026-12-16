package io.legado.app.core.text.glossary

/**
 * 行读取注入点：按台账相对路径给出行序列；装配层不直接碰 assets / 文件句柄。
 *
 * 为什么用函数类型而不是抽象类：单测夹具传内存 List，生产层接 assets 流式读，两边都只
 * 提供 `(relPath) -> Sequence<String>`，装载逻辑零分叉。
 */
typealias LineReader = (relPath: String) -> Sequence<String>

/** 一条已落装配层的词条；入引擎前再做繁简折叠。 */
data class GlossaryEntry(
    val termId: String,
    val term: String,
    val kind: GlossaryKind,
)

/**
 * 按 [GlossarySource] 流式装载词条：跳表头、按列取词条与 id，坏行计入统计不抛。
 *
 * 〔边界口径〕列数不足、词条短于最短长度记 [SourceLoadOutcome.loadErrors]；词条列为空
 * 记 [SourceLoadOutcome.skippedEmpty]（台账缺名，不是格式坏行）；达到 [GlossarySource.quota]
 * 即停并标 [SourceLoadOutcome.truncatedOut]，超出部分不补、不猜。本件不做繁简折叠、不去重，
 * 那两步归引擎词典层。
 */
class GlossaryEntryLoader {

    /** 单源装载结果：[entries] 保序；计数与截断标记供 Catalog 汇总。 */
    data class SourceLoadOutcome(
        val sourceId: String,
        val entries: List<GlossaryEntry>,
        val loadErrors: Int,
        val skippedEmpty: Int,
        val truncatedOut: Boolean,
        val rowsRead: Int,
    )

    /** 装载一个源；读取过程抛错由调用方兜，本件只处理行级坏行。 */
    fun load(source: GlossarySource, reader: LineReader): SourceLoadOutcome {
        var loadErrors = 0
        var skippedEmpty = 0
        var rowsRead = 0
        var truncatedOut = false
        val entries = mutableListOf<GlossaryEntry>()
        val iterator = reader(source.relPath).iterator()
        var headerPassed = false

        while (iterator.hasNext()) {
            val raw = iterator.next().trimEnd('\r')
            if (!headerPassed) {
                headerPassed = true
                if (raw.trimStart().startsWith("#")) continue
            }
            if (raw.isBlank() || raw.trimStart().startsWith("#")) continue
            rowsRead++

            val columns = raw.split("\t")
            val idColumn = source.idColumn
            val columnMissing = columns.size <= source.termColumn ||
                (idColumn != null && columns.size <= idColumn)
            if (columnMissing) {
                loadErrors++
                continue
            }

            val term = columns[source.termColumn].trim()
            if (term.isEmpty()) {
                skippedEmpty++
                continue
            }
            if (term.length < source.minTermLen) {
                loadErrors++
                continue
            }

            if (entries.size >= source.quota) {
                truncatedOut = true
                break
            }
            val termId = idColumn
                ?.let { columns[it].trim() }
                ?.takeIf { it.isNotEmpty() }
                ?: term
            entries.add(GlossaryEntry(termId = termId, term = term, kind = source.kind))
        }

        // 退出循环时若配额已满且后面仍有行，同样属于截断（含读完前恰好打满的边界）。
        if (entries.size >= source.quota && iterator.hasNext()) truncatedOut = true

        return SourceLoadOutcome(
            sourceId = source.id,
            entries = entries.toList(),
            loadErrors = loadErrors,
            skippedEmpty = skippedEmpty,
            truncatedOut = truncatedOut,
            rowsRead = rowsRead,
        )
    }
}
