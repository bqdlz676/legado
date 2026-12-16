package io.legado.app.core.compare

/**
 * 对照书目目录条目（不可变纯数据）。
 *
 * 对应资产 `assets/reading/parallel/parallel_index.tsv` 一行：一条「原书 ↔ 对照书」配对。
 *
 * @param id 配对编号（如 `py001`），同时定位同目录段落文件 `py001.tsv`。
 * @param sourceBook 原书文件名（左列底本，如 `西游记.txt`）。
 * @param compareBook 对照书文件名（右列底本，如 `吴承恩·西游记.txt`）。
 * @param language 对照书语种标记（TSV `other_lang` 列）。
 * @param segmentCount 该配对段落条数（TSV `segments` 列；解析失败记 0，不猜）。
 */
data class ParallelEntry(
    val id: String,
    val sourceBook: String,
    val compareBook: String,
    val language: String,
    val segmentCount: Int,
)

/**
 * 对照目录 TSV 纯解析器（零平台依赖，入参为 TSV 全文，便于单测注入夹具）。
 *
 * 兜底口径：注释行（`#` 起头）、表头行、空行、列数不足的残行一律跳过，不抛异常；
 * 数值列解析失败记 0，不回退默认书名。资产缺失 / 解析结果为空时，上层选择器走
 * [CompareTokens.NO_COMPARE_COPY] 兜底态，不白屏不崩。
 */
object ParallelCatalog {

    /** 表头首列标记：命中即视为列名行跳过。 */
    private const val HEADER_ID_CELL = "id"

    /**
     * 解析目录 TSV 全文。
     *
     * @param text TSV 全文；空串 / 纯注释返回空列表。
     * @return 合法条目列表（保持 TSV 行序）；残行不进入结果。
     */
    fun parseIndex(text: String): List<ParallelEntry> {
        if (text.isBlank()) return emptyList()
        val entries = mutableListOf<ParallelEntry>()
        text.lines().forEach { rawLine ->
            val line = rawLine.trimEnd()
            if (line.isBlank() || line.trimStart().startsWith("#")) return@forEach
            val cells = line.split("\t").map { it.trim() }
            if (cells.size < 4) return@forEach
            if (cells[0].equals(HEADER_ID_CELL, ignoreCase = true)) return@forEach
            val id = cells[0]
            if (id.isEmpty()) return@forEach
            entries += ParallelEntry(
                id = id,
                sourceBook = cells[1],
                compareBook = cells[2],
                language = cells[3],
                segmentCount = cells.getOrNull(4)?.toIntOrNull() ?: 0,
            )
        }
        return entries
    }

    /**
     * 文件名去扩展名作为展示标题：`西游记.txt` → `西游记`；无扩展名原样返回。
     * 理由：选择器横条上不挂 `.txt` 后缀，视觉干净；内部匹配仍用完整文件名。
     */
    fun displayTitle(fileName: String): String {
        val dot = fileName.lastIndexOf('.')
        return if (dot > 0) fileName.substring(0, dot) else fileName
    }
}
