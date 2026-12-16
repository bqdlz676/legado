package io.legado.app.core.compare

/**
 * 单条对照段落（不可变纯数据）。
 *
 * 对应段落 TSV（如 `py001.tsv`）一行：左列底本句、右列对照句、两侧锚点，以及该对照句
 * 是否判为异文。异文只标注在右列对照句上，左列底本句恒为墨色正文。
 *
 * @param seg 段落序号（TSV `seg` 列，1 起始）。
 * @param sourceText 左列原书正文（TSV `zh` 列）。
 * @param compareText 右列对照书正文（TSV `other` 列）。
 * @param anchorSource 左列锚点（TSV `anchor_zh` 列，`书名::段号`）。
 * @param anchorCompare 右列锚点（TSV `anchor_other` 列）。
 * @param divergent true = 两侧归一化后不一致，右列此句按异文高亮。
 */
data class ParallelSegment(
    val seg: Int,
    val sourceText: String,
    val compareText: String,
    val anchorSource: String,
    val anchorCompare: String,
    val divergent: Boolean,
)

/**
 * 对照段落 TSV 纯解析器 + 异文判定（零平台依赖）。
 *
 * 异文口径：两侧正文去掉空白后逐字不一致即判异文（含异体字 / 虚词 / 句读差异）；
 * 完全一致的对照句不高亮。锚点列只回传字符串，不解析段号，段号归接线层按需取用。
 */
object ParallelAlignment {

    /**
     * 解析段落 TSV 全文。
     *
     * @param text 段落 TSV 全文；空串 / 纯注释返回空列表。
     * @return 合法段落列表（保持 TSV 行序）；序号非法 / 列数不足的残行跳过。
     */
    fun parseSegments(text: String): List<ParallelSegment> {
        if (text.isBlank()) return emptyList()
        val segments = mutableListOf<ParallelSegment>()
        text.lines().forEach { rawLine ->
            val line = rawLine.trimEnd()
            if (line.isBlank() || line.trimStart().startsWith("#")) return@forEach
            val cells = line.split("\t").map { it.trim() }
            if (cells.size < 3) return@forEach
            val seg = cells[0].toIntOrNull() ?: return@forEach
            val source = cells[1]
            val compare = cells[2]
            if (source.isEmpty() && compare.isEmpty()) return@forEach
            segments += ParallelSegment(
                seg = seg,
                sourceText = source,
                compareText = compare,
                anchorSource = cells.getOrNull(3).orEmpty(),
                anchorCompare = cells.getOrNull(4).orEmpty(),
                divergent = isDivergent(source, compare),
            )
        }
        return segments
    }

    /**
     * 异文判定：两侧去空白归一化后不一致即为异文。
     *
     * 不做繁简转换 / 异体字合并（那是文本规范化层的职责）；仅压掉换行、空格、制表符
     * 这类排版空白，避免同一文本因排版空格被误判异文。
     */
    fun isDivergent(source: String, compare: String): Boolean =
        collapseWhitespace(source) != collapseWhitespace(compare)

    /**
     * 异文气泡文案：`《对照书》此处作「对照句」`。
     *
     * 依据规格 :69 气泡形如「《左传》此处作'庄公寤生…'」；书名取对照书展示标题，
     * 引文取右列异文原句。对照句为空时返回空串，由上层决定是否冒泡。
     */
    fun annotation(compareBook: String, compareText: String): String {
        val title = ParallelCatalog.displayTitle(compareBook)
        val quote = compareText.trim()
        if (title.isEmpty() || quote.isEmpty()) return ""
        return "《$title》此处作「$quote」"
    }

    /** 压掉全部空白字符（空格 / 制表符 / 换行 / 全角空格）后留纯字串。 */
    private fun collapseWhitespace(text: String): String =
        text.filterNot { it.isWhitespace() || it == '　' }
}
