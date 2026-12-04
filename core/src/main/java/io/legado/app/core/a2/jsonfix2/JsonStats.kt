package io.legado.app.core.a2.jsonfix2

/**
 * JSON 修补批次只读统计快照。
 *
 * @param repairCount 做过任意修补的条目数（unparseable 不计入）
 * @param unparseableCount 完全无法修补、返空的条目数
 * @param trailingCommaCount 三类修补点：尾逗号摘除合计
 * @param bracketCloseCount 三类修补点：闭合括号补齐合计
 * @param singleQuoteCount 三类修补点：单引号转双引号合计
 * @param notFoundCount 路径取值落空次数
 */
data class JsonStats(
    val repairCount: Long,
    val unparseableCount: Long,
    val trailingCommaCount: Long,
    val bracketCloseCount: Long,
    val singleQuoteCount: Long,
    val notFoundCount: Long,
) {

    companion object {
        /** 空基线：六项归零，避免下游对 null 快照拆字段。 */
        val Empty: JsonStats = JsonStats(0, 0, 0, 0, 0, 0)
    }
}

/**
 * JSON 统计累加器：修补结果与取值结果就地上报，取 [snapshot] 冻结一帧。
 *
 * 为什么修补点分类另计：总修补次数只反映「修过多少条」，分类计数才能看出脏数据
 * 主要坏在哪一类（尾逗号 / 缺括号 / 单引号），供采集侧针对性换源或预清洗。
 */
class JsonStatsRecorder {

    private var repairCount = 0L
    private var unparseableCount = 0L
    private var trailingCommaCount = 0L
    private var bracketCloseCount = 0L
    private var singleQuoteCount = 0L
    private var notFoundCount = 0L

    /** 上报一次修补结果。unparseable 条目不计入修补数与分类计数。 */
    fun record(repair: JsonRepairResult) {
        if (repair.unparseable) {
            unparseableCount++
            return
        }
        if (repair.repaired) repairCount++
        trailingCommaCount += repair.trailingCommaCount
        bracketCloseCount += repair.bracketCloseCount
        singleQuoteCount += repair.singleQuoteCount
    }

    /** 上报一次路径取值；notFound 单独入账。 */
    fun record(path: PathResult) {
        if (path.notFound) notFoundCount++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): JsonStats = JsonStats(
        repairCount = repairCount,
        unparseableCount = unparseableCount,
        trailingCommaCount = trailingCommaCount,
        bracketCloseCount = bracketCloseCount,
        singleQuoteCount = singleQuoteCount,
        notFoundCount = notFoundCount,
    )
}
