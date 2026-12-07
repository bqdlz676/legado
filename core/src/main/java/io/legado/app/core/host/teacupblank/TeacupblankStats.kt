package io.legado.app.core.host.teacupblank

/**
 * 兜底汇总：累计接住的条数、合法/异常分布、各归因码与严重度/责任字段计数、是否全部已兜底。
 *
 * 为什么独立成类：Host 只管单次归一，跨批次异常分布由 Stats 持有；
 * 清统计不影响下一次兜底。内存纯累计，不做 IO，不读时钟。
 */
class TeacupblankStats {

    /** 累计 sanitize 条数。 */
    var eventTotal: Int = 0
        private set

    /** 合法条数（reason=OK）。 */
    var okCount: Int = 0
        private set

    /** 已兜底条数：每条经 Host 接住后 handled 恒 true，此处二次留账便于审计。 */
    var handledCount: Int = 0
        private set

    /** 严重度 FATAL 条数：必须重填，不能带进冲泡流程。 */
    var fatalCount: Int = 0
        private set

    /** 严重度 SOFT 条数：补填缺失项后可继续。 */
    var softCount: Int = 0
        private set

    /** 各归因码计数；未出现的码取 0。 */
    private val reasonCounts: MutableMap<BlankReason, Int> = mutableMapOf()

    /** 各责任字段计数：定位哪一项入参最常出问题。 */
    private val blameCounts: MutableMap<FieldBlame, Int> = mutableMapOf()

    /** 各严重度计数：与 fatalCount/softCount 双账一致，便于按枚举查表。 */
    private val severityCounts: MutableMap<Severity, Int> = mutableMapOf()

    /**
     * 记录一条兜底结果。重复 record 同一条会重复计数，本类不做指纹去重；
     * 跨批次同值坏输入本就应当分别计入，便于回看异常发生率。
     */
    fun record(result: BlankResult) {
        eventTotal += 1
        reasonCounts[result.reason] = (reasonCounts[result.reason] ?: 0) + 1
        blameCounts[result.blame] = (blameCounts[result.blame] ?: 0) + 1
        severityCounts[result.severity] = (severityCounts[result.severity] ?: 0) + 1
        if (result.reason == BlankReason.OK) okCount += 1
        if (result.handled) handledCount += 1
        when (result.severity) {
            Severity.FATAL -> fatalCount += 1
            Severity.SOFT -> softCount += 1
            Severity.OK -> Unit
        }
    }

    /** 批量记录：与逐条 record 口径一致，省去调用方循环。 */
    fun recordBatch(results: List<BlankResult>) {
        for (result in results) record(result)
    }

    /** 某归因码出现次数；未出现返回 0。 */
    fun countOf(reason: BlankReason): Int = reasonCounts[reason] ?: 0

    /** 某责任字段出现次数；未出现返回 0。 */
    fun countOfBlame(blame: FieldBlame): Int = blameCounts[blame] ?: 0

    /** 某严重度出现次数；未出现返回 0。 */
    fun countOfSeverity(severity: Severity): Int = severityCounts[severity] ?: 0

    /** 出现次数最多的责任字段；并列取枚举序最先者；无记录返回 NONE。 */
    fun mostFrequentBlame(): FieldBlame {
        if (blameCounts.isEmpty()) return FieldBlame.NONE
        return blameCounts.entries.maxWith(
            compareBy({ it.value }, { it.key.ordinal })
        ).key
    }

    /** 异常条数：总数减合法数；用于提示“这批规格有多少需要重填”。 */
    fun invalidCount(): Int = eventTotal - okCount

    /** FATAL 占异常条数比例；无异常为 0.0，供风险提示直接取用。 */
    fun fatalRatio(): Double {
        val invalid = invalidCount()
        return if (invalid == 0) 0.0 else fatalCount.toDouble() / invalid
    }

    /** 是否全部记录都已兜底；空记录视为 true（没有未接住的条目）。 */
    fun allHandled(): Boolean = handledCount == eventTotal

    /** 合法占比：0.0–1.0；空记录为 0.0。 */
    fun okRatio(): Double = if (eventTotal == 0) 0.0 else okCount.toDouble() / eventTotal

    /** 是否存在必须重填的致命坏参。 */
    fun hasFatal(): Boolean = fatalCount > 0

    /** 是否有过任何兜底记录。 */
    fun hasRecords(): Boolean = eventTotal > 0

    /** 重置全部累计：开新一批输入前调用，避免跨批污染异常分布。 */
    fun reset() {
        eventTotal = 0
        okCount = 0
        handledCount = 0
        fatalCount = 0
        softCount = 0
        reasonCounts.clear()
        blameCounts.clear()
        severityCounts.clear()
    }
}
