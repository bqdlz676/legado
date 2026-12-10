package io.legado.app.core.host.inchruleblank

/**
 * 兜底结果统计：累计解析条数、正常/兜底条数、分情形计数、
 * 样本与有效样本合计。
 *
 * 口径：兜底条目同样计入总数；兜底率 = 兜底条数 / 总数。
 */
class InchruleBlankStats {

    private var total: Int = 0
    private var normalCount: Int = 0
    private var fallbackCount: Int = 0
    private val caseCount: MutableMap<Int, Int> = mutableMapOf()
    private var sampleSum: Int = 0
    private var validSampleSum: Int = 0

    /** 记录一条兜底结果。
     *  为什么分情形计数收全部条目：正常条目也计入 NORMAL 码，
     *  这样分布能看出一批录入里六类各占多少。 */
    fun record(outcome: InchruleBlankOutcome) {
        total += 1
        caseCount[outcome.caseCode] = (caseCount[outcome.caseCode] ?: 0) + 1
        sampleSum += outcome.sampleCount
        validSampleSum += outcome.validSampleCount
        if (outcome.ok) {
            normalCount += 1
        } else {
            fallbackCount += 1
        }
    }

    /** 批量记录：逐条委托 [record]；批量入口避免调用方循环重复调用单条记录。 */
    fun recordAll(outcomes: List<InchruleBlankOutcome>) {
        outcomes.forEach { record(it) }
    }

    /** 兜底率：兜底条数 / 总数；空账回落 0.0。 */
    fun fallbackRate(): Double {
        if (total == 0) return 0.0
        return fallbackCount.toDouble() / total.toDouble()
    }

    /** 正常率：正常条数 / 总数；空账回落 0.0。 */
    fun normalRate(): Double {
        if (total == 0) return 0.0
        return normalCount.toDouble() / total.toDouble()
    }

    /** 指定情形码的条数；未出现回落 0。 */
    fun countOf(caseCode: Int): Int {
        return caseCount[caseCode] ?: 0
    }

    /** 有效样本率：有效样本合计 / 样本合计；无样本回落 0.0。 */
    fun validSampleRate(): Double {
        if (sampleSum == 0) return 0.0
        return validSampleSum.toDouble() / sampleSum.toDouble()
    }

    /** 最常见兜底情形码；空账回落 0。 */
    fun dominantCaseCode(): Int {
        if (caseCount.isEmpty()) return 0
        return caseCount.entries.maxByOrNull { it.value }?.key ?: 0
    }

    /** 导出只读快照：对外只给 val 快照，避免内部累计被外部引用旁路改写。 */
    fun snapshot(): InchruleBlankStatsSnapshot {
        return InchruleBlankStatsSnapshot(
            total = total,
            normalCount = normalCount,
            fallbackCount = fallbackCount,
            fallbackRate = fallbackRate(),
            normalRate = normalRate(),
            caseDistribution = caseCount.toMap(),
            sampleSum = sampleSum,
            validSampleSum = validSampleSum,
            validSampleRate = validSampleRate()
        )
    }

    /** 清空累计：复位计数与样本合计。 */
    fun reset() {
        total = 0
        normalCount = 0
        fallbackCount = 0
        caseCount.clear()
        sampleSum = 0
        validSampleSum = 0
    }

    /** 合并另一统计：合计项相加，情形分布按码累加。 */
    fun merge(other: InchruleBlankStats) {
        total += other.total
        normalCount += other.normalCount
        fallbackCount += other.fallbackCount
        sampleSum += other.sampleSum
        validSampleSum += other.validSampleSum
        other.caseCount.forEach { (code, c) ->
            caseCount[code] = (caseCount[code] ?: 0) + c
        }
    }
}

/** 统计只读快照：字段全部为 val。 */
data class InchruleBlankStatsSnapshot(
    val total: Int,
    val normalCount: Int,
    val fallbackCount: Int,
    val fallbackRate: Double,
    val normalRate: Double,
    val caseDistribution: Map<Int, Int>,
    val sampleSum: Int,
    val validSampleSum: Int,
    val validSampleRate: Double
) {
    /** 是否空账。 */
    fun isEmpty(): Boolean = total == 0

    /** 指定情形码条数；快照外读取不回写内部状态。 */
    fun caseCount(caseCode: Int): Int = caseDistribution[caseCode] ?: 0
}
