package io.legado.app.core.data.parse

import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/**
 * 通用 TSV 流式解析（纯 JVM、确定性、零平台依赖；不读盘、不联网、不取时钟随机）。
 *
 * 职责边界：本件只把 UTF-8 解码后的文本拆成「表头 + 行映射 + 坏行清单」，
 * 不做类型转换、不做业务校验；类型解析归各业务表件，业务降级归契约 fallback。
 *
 * 口径回源：仓内 `calendar/\*.tsv`、`entity/measure.tsv`、`entity/currency.tsv`、
 * `map/ancient/ancient_coords.tsv` 实测表头与列序；`#` 首行既作注释前缀，
 * 也被三张实体表用在表头行首（实测仅表头一行带 `#`，无表内注释行）。
 *
 * 边界口径（任一不合规落 [TsvMalformed]，禁抛运行时异常、禁返 null 冒充空行）：
 *  - 空文件：表头为空、行清单为空、坏行为空；
 *  - 只有表头：行清单为空，表头保留；
 *  - 列数不符：本行进坏行清单，不影响其余行；
 *  - 空单元格 → `null`；非空单元格去首尾空白；
 *  - 行号按物理行回填（注释行 / 空行也占行号），供排障回源。
 */

/** 一行有效记录：行号回填 + 有序字段值（空单元格为 null）。 */
data class TsvRow(
    /** 物理行号（从 1 起），与源文件行号对齐。 */
    val lineNo: Int,
    /** 与表头同序的字段值；空单元格为 null。 */
    val values: List<String?>,
) {
    /** 按下标取字段；越界返回 null（不抛 IndexOutOfBounds）。 */
    fun valueAt(index: Int): String? = values.getOrElse(index) { null }

    /** 行记录 → 表头映射：表头名与字段按下标对齐；重复名后写覆盖。 */
    fun toMap(header: List<String>): Map<String, String?> {
        val map = LinkedHashMap<String, String?>()
        header.forEachIndexed { index, name -> map[name] = valueAt(index) }
        return map
    }
}

/** 坏行记录：列数不符 / 无法解析的行；保留行号、原因与原始行，供降级统计。 */
data class TsvMalformed(
    /** 物理行号（从 1 起）。 */
    val lineNo: Int,
    /** 不合规原因（人读，供排障回源）。 */
    val reason: String,
    /** 原始行原文（去首尾空白）。 */
    val raw: String,
)

/** 解析结果：表头名序、行映射（表头名 → 字段值）、坏行清单。 */
data class TsvTable(
    /** 表头字段名（去空白；重复名按出现顺序保留，映射后写覆盖先写）。 */
    val header: List<String>,
    /** 有效行：每行一张「表头名 → 字段值」映射；空单元格值为 null。 */
    val rows: List<Map<String, String?>>,
    /** 坏行清单：列数不符等不合规行；不参与业务读取。 */
    val malformed: List<TsvMalformed>,
)

/**
 * 解析器入口：全量收集与流式回调两套口径共用同一套行拆分规则。
 * 为什么拆两套：干支日表实测 73,414 行，全量塞内存会抬高内核驻留；
 * 重表走 [stream] 逐行回调，轻表走 [parse] 取映射清单。
 */
object TsvTableParser {

    /** 注释 / 表头前缀：首非空行的 `#` 剥离后作表头，其后 `#` 行作注释跳过。 */
    private const val COMMENT_PREFIX = "#"

    /** 列分隔符：仓内 TSV 一律制表符，不兼容逗号混排（CSV 归各目录解析件自拆）。 */
    private const val SEPARATOR = "\t"

    /** 全量解析：返回 [TsvTable]，行清单一次性收集（轻表口径）。 */
    fun parse(text: String): TsvTable {
        val rows = ArrayList<Map<String, String?>>()
        val malformed = ArrayList<TsvMalformed>()
        var header: List<String> = emptyList()
        stream(
            text,
            onRow = { row -> rows.add(row.toMap(header)) },
            onMalformed = { malformed.add(it) },
            onHeader = { header = it },
        )
        return TsvTable(header, rows, malformed)
    }

    /** 字节口径：按 [charset] 解码（默认 UTF-8）后交文本解析；解码责任在本件收口。 */
    fun parse(bytes: ByteArray, charset: Charset = StandardCharsets.UTF_8): TsvTable =
        parse(String(bytes, charset))

    /**
     * 流式解析：逐行回调有效记录与坏行；返回表头清单。
     * 重表（万行级）必须走本口径，避免一次全量入内存。
     */
    fun stream(
        text: String,
        onRow: (TsvRow) -> Unit,
        onMalformed: (TsvMalformed) -> Unit = {},
        onHeader: ((List<String>) -> Unit)? = null,
    ): List<String> {
        val rawLines = splitLines(text)
        var header: List<String> = emptyList()
        var headerSeen = false

        rawLines.forEachIndexed { index, raw ->
            val lineNo = index + 1
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return@forEachIndexed

            if (!headerSeen) {
                // 首非空行即表头：带 `#` 前缀的剥掉前缀再拆；表头之后 `#` 才是注释。
                // 按原始行拆字段（只剥行首注释前缀），保留尾部空单元格；字段级去空白归 splitFields。
                val headerLine = if (trimmed.startsWith(COMMENT_PREFIX)) {
                    raw.trimStart().removePrefix(COMMENT_PREFIX).trimStart()
                } else {
                    raw
                }
                header = splitFields(headerLine).filterNotNull()
                headerSeen = true
                onHeader?.invoke(header)
                return@forEachIndexed
            }

            if (trimmed.startsWith(COMMENT_PREFIX)) return@forEachIndexed

            // 按原始行拆分：整行 trim 会抹掉尾部制表符，使末列空单元格塌成缺列；空单元格保留为 null。
            val fields = splitFields(raw)
            if (fields.size != header.size) {
                onMalformed(
                    TsvMalformed(
                        lineNo = lineNo,
                        reason = "列数不符：表头 ${header.size} 列，本行 ${fields.size} 列",
                        raw = trimmed,
                    ),
                )
                return@forEachIndexed
            }
            onRow(TsvRow(lineNo = lineNo, values = fields))
        }
        return header
    }

    /** 行拆分：统一 `\r\n` / `\n` / `\r` 三种换行；尾部空行不产记录。 */
    private fun splitLines(text: String): List<String> =
        text.replace("\r\n", "\n").replace("\r", "\n").split("\n")

    /** 拆字段：保留尾部空字段（空单元格 → null）；非空去首尾空白。 */
    internal fun splitFields(line: String): List<String?> {
        val out = ArrayList<String>()
        var start = 0
        for (i in line.indices) {
            if (line[i] == SEPARATOR[0]) {
                out.add(line.substring(start, i))
                start = i + 1
            }
        }
        out.add(line.substring(start))
        return out.map { it.trim().ifEmpty { null } }
    }
}
