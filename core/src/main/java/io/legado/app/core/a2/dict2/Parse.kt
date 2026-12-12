package io.legado.app.core.a2.dict2

/**
 * 词条解析 / 命中标记三态：供上层按档统计消费，本层不据此改判查询结论。
 *
 * 为什么单独枚举而不塞布尔：上层报表要分别看「沿用表内值 / 被钳制 / 被拒收」三类占比，
 * 布尔只能表达好坏，丢出钳制这条中间态；三态与核内裁决族口径一致。
 */
enum class EntryTag {
    /** 取值沿用既有表内登记，未做钳制或拒收。 */
    ASSUMED,

    /** 取值越界被钳到合法区间（如空读音回填）。 */
    CLAMPED,

    /** 行内字段非法，整条不入库，计入坏行跳过。 */
    INVALID,
}

/**
 * 单条词条回执。
 *
 * @param headword 词头，查询主键；归一后落库
 * @param pronunciation 读音；表内缺省回填为空串，不猜读音
 * @param definition 释义正文；多源择优时作为同票兜底排序依据
 * @param source 来源词典代号；多源命中按来源优先级排序
 * @param tag 解析 / 命中标记三态，供上层统计消费
 */
data class DictEntry(
    val headword: String,
    val pronunciation: String,
    val definition: String,
    val source: String,
    val tag: EntryTag,
)

/** 词条字段归一化工具；纯函数，不持有状态，供解析与查询两处复用同一套口径。 */
object DictNormalizer {

    /** 词头归一：去首尾空白、压缩内部连续空白、转小写。 */
    fun headword(raw: String): String =
        raw.trim().replace(WHITESPACE_RUN, " ").lowercase()

    /** 读音归一：去首尾空白与附着标点，内部标点保留供人工核对。 */
    fun pronunciation(raw: String): String =
        raw.trim().trim(*EDGE_CHARS).replace(WHITESPACE_RUN, " ")

    /** 释义归一：压缩内部连续空白；空释义回填为空串而不是 null。 */
    fun definition(raw: String): String =
        raw.trim().replace(WHITESPACE_RUN, " ")

    /** 来源代号归一：小写去空白；空来源记为 unknown，便于分布统计归并。 */
    fun source(raw: String): String {
        val normalized = raw.trim().lowercase()
        return if (normalized.isEmpty()) "unknown" else normalized
    }

    private val WHITESPACE_RUN = Regex("\\s+")
    private val EDGE_CHARS = charArrayOf('，', '。', '、', '·', ' ', '\t')
}

/**
 * 八列词条表解析结果回执。
 *
 * @param entries 成功入库的词条，顺序与原表行序一致
 * @param skippedBadLines 坏行跳过条数；坏行不计入 entries，也不抛异常中断整表解析
 * @param badReasons 逐条坏行的拒收原因，与跳过条数对应；供上层定位脏数据出处
 */
data class ParseResult(
    val entries: List<DictEntry>,
    val skippedBadLines: Int,
    val badReasons: List<String>,
)

/**
 * 八列词条表解析器。
 *
 * 列序固定为：词头、读音、释义、来源、词性、近义、用例、备注。分隔符先取制表符，
 * 单行无制表符时回落竖线；两类分隔符不混排在同一行。
 *
 * 为什么坏行只跳过而不中断：词典数据来自多源导出，单行脏数据不应拖垮整表解析；
 * 跳过条数与原因分别留痕，上层可按坏行率判断数据源是否需要清洗。
 */
object DictParser {

    /** 合规列数；少于或多于该列数一律判坏行。 */
    private const val COLUMN_COUNT = 8

    /** 解析整表；空行只跳过不计坏行，坏行计入 [ParseResult.skippedBadLines]。 */
    fun parse(lines: List<String>): ParseResult {
        val entries = mutableListOf<DictEntry>()
        val badReasons = mutableListOf<String>()
        for (raw in lines) {
            if (raw.isBlank()) continue
            // 先拆列再逐列归一：整行 trim 会连尾部空列一起吃掉，造成空尾字段行被误判列数不足。
            val columns = splitColumns(raw).map { it.trim() }
            if (columns.size != COLUMN_COUNT) {
                badReasons += "列数${if (columns.size < COLUMN_COUNT) "不足" else "过多"}（${columns.size}/$COLUMN_COUNT）"
                continue
            }
            val headword = DictNormalizer.headword(columns[0])
            if (headword.isEmpty()) {
                badReasons += "词头为空"
                continue
            }
            val pronunciation = DictNormalizer.pronunciation(columns[1])
            val definition = DictNormalizer.definition(columns[2])
            val source = DictNormalizer.source(columns[3])
            val tag = if (pronunciation.isEmpty()) EntryTag.CLAMPED else EntryTag.ASSUMED
            entries += DictEntry(headword, pronunciation, definition, source, tag)
        }
        return ParseResult(entries, badReasons.size, badReasons)
    }

    /** 拆列：优先制表符；整行无制表符再回落竖线，避免把用例内竖线误拆。 */
    private fun splitColumns(line: String): List<String> =
        if (line.contains('\t')) line.split('\t') else line.split('|')
}
