package io.legado.app.core.a2.dict2

/**
 * 字典层统计快照。
 *
 * @param totalEntries 入库词条条数
 * @param skippedBadLines 坏行跳过条数
 * @param queryExact 精确查询累计次数
 * @param queryPrefix 前缀查询累计次数
 * @param queryFuzzy 模糊查询累计次数
 * @param badReasons 坏行原因分布，键为原因文案
 * @param tagDistribution 三态标记各自条数，键为标记枚举名
 * @param sourceDistribution 各来源代号条数，键为来源代号
 */
data class DictStatsSnapshot(
    val totalEntries: Int,
    val skippedBadLines: Int,
    val queryExact: Int,
    val queryPrefix: Int,
    val queryFuzzy: Int,
    val badReasons: Map<String, Int>,
    val tagDistribution: Map<String, Int>,
    val sourceDistribution: Map<String, Int>,
) {
    /** 空基线：各项归零、分布为空映射；供新会话对账起点。 */
    companion object {
        val EMPTY = DictStatsSnapshot(0, 0, 0, 0, 0, emptyMap(), emptyMap(), emptyMap())
    }
}

/**
 * 字典层统计记录仪；解析入库、坏行跳过与三路查询分别留痕，供上层报表对账。
 *
 * 为什么计数放在记录仪而不是索引件：索引只回答查询结果，跨多次解析 / 查询的累计
 * 属于会话级状态，单列一件避免索引层被统计职责污染。
 */
class DictStatsRecorder {

    private var entries = 0
    private var badLines = 0
    private var exact = 0
    private var prefix = 0
    private var fuzzy = 0
    private val reasonCounts = mutableMapOf<String, Int>()
    private val tagCounts = mutableMapOf<String, Int>()
    private val sourceCounts = mutableMapOf<String, Int>()

    /** 记一条入库词条，连带累计其三态标记与来源分布。 */
    fun recordEntry(tag: EntryTag, source: String) {
        entries++
        tagCounts[tag.name] = tagCounts.getOrDefault(tag.name, 0) + 1
        sourceCounts[source] = sourceCounts.getOrDefault(source, 0) + 1
    }

    /** 记一条坏行跳过，连带累计其拒收原因分布。 */
    fun recordBadLine(reason: String) {
        badLines++
        reasonCounts[reason] = reasonCounts.getOrDefault(reason, 0) + 1
    }

    /** 记一次精确查询。 */
    fun recordExact() { exact++ }

    /** 记一次前缀查询。 */
    fun recordPrefix() { prefix++ }

    /** 记一次模糊查询。 */
    fun recordFuzzy() { fuzzy++ }

    /** 取当前快照；分布映射复制出去，不暴露可变内部状态。 */
    fun snapshot(): DictStatsSnapshot = DictStatsSnapshot(
        totalEntries = entries,
        skippedBadLines = badLines,
        queryExact = exact,
        queryPrefix = prefix,
        queryFuzzy = fuzzy,
        badReasons = reasonCounts.toMap(),
        tagDistribution = tagCounts.toMap(),
        sourceDistribution = sourceCounts.toMap(),
    )
}
