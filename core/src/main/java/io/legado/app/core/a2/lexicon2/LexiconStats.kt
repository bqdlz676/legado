package io.legado.app.core.a2.lexicon2

/**
 * 词库层统计快照。
 *
 * @param total 入库词条条数
 * @param variantsMerged 归并的异体字条数
 * @param appended 增量追加成功条数
 * @param rejected 拒收条数（非法字头 / 重复）
 * @param variantEntries 带归一字段的词条条数
 * @param rejectedReasons 拒收原因分布，键为原因文案
 * @param tagDistribution 三态标记各自条数，键为标记枚举名
 */
data class LexiconStatsSnapshot(
    val total: Int,
    val variantsMerged: Int,
    val appended: Int,
    val rejected: Int,
    val variantEntries: Int,
    val rejectedReasons: Map<String, Int>,
    val tagDistribution: Map<String, Int>,
) {
    /** 空基线：各项归零、分布为空映射；供新会话对账起点。 */
    companion object {
        val EMPTY = LexiconStatsSnapshot(0, 0, 0, 0, 0, emptyMap(), emptyMap())
    }
}

/**
 * 词库层统计记录仪；入库、归并、追加、拒收分别留痕，供上层按三态标记对账。
 *
 * 为什么拒收与重复分开口径之外只留总拒收：上层报表先看拒收总量，细分原因由
 * [AppendResult.reason] 逐条留痕，记录仪不复制一套二级分类。
 */
class LexiconStatsRecorder {

    private var total = 0
    private var variants = 0
    private var appended = 0
    private var rejected = 0
    private var variantEntries = 0
    private val reasonCounts = mutableMapOf<String, Int>()
    private val tagCounts = mutableMapOf<String, Int>()

    /** 记一条入库词条，连带累计其三态标记分布与归字条计数。 */
    fun recordEntry(entry: LexiconEntry, tag: EntryTag) {
        total++
        tagCounts[tag.name] = tagCounts.getOrDefault(tag.name, 0) + 1
        if (entry.variantOf != null) variantEntries++
    }

    /** 记一条异体字归并。 */
    fun recordVariant() { variants++ }

    /** 记一次追加成功。 */
    fun recordAppended() { appended++ }

    /** 记一条拒收，连带累计其拒收原因分布。 */
    fun recordRejected(reason: String) {
        rejected++
        reasonCounts[reason] = reasonCounts.getOrDefault(reason, 0) + 1
    }

    /** 记一批追加：成功与拒收条数分别累计，避免逐条记两次。 */
    fun recordBatch(addedCount: Int, rejectedCount: Int) {
        appended += addedCount
        rejected += rejectedCount
    }

    /** 取当前快照；分布映射复制出去，不暴露可变内部状态。 */
    fun snapshot(): LexiconStatsSnapshot = LexiconStatsSnapshot(
        total = total,
        variantsMerged = variants,
        appended = appended,
        rejected = rejected,
        variantEntries = variantEntries,
        rejectedReasons = reasonCounts.toMap(),
        tagDistribution = tagCounts.toMap(),
    )
}
