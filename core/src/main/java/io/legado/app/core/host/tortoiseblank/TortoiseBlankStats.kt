package io.legado.app.core.host.tortoiseblank

/**
 * 容错空态（blank）统计层：汇总兜底接住率与各兜底动作分布。
 * 为什么接住率单独成项：容错链路是否兜得住，要看坏输入有多少被确定对象接住，
 * 而不是看原始输入是否为空。适用条件：入参为任意 BlankOutcome。
 */
class TortoiseBlankStats {

    /** 汇总结果：总条数、接住条数、未接住条数、兜底动作分布、接住率。 */
    data class BlankStats(
        /** 输入总条数。 */
        val total: Int,

        /** 经兜底接住的条数。 */
        val recovered: Int,

        /** 未走兜底的正常条数。 */
        val unrecovered: Int,

        /** 兜底动作码到条数的分布表。 */
        val fallbackBreakdown: Map<Int, Int>,

        /** 接住条数占总条数比率，空集为零。 */
        val recoveryRate: Double
    )

    /** 由 Host 出参汇总；空批量各项归零。 */
    fun summarize(outcome: BlankOutcome): BlankStats {
        val total = outcome.records.size
        val recovered = outcome.recoveredCount
        val unrecovered = total - recovered
        val breakdown = outcome.records
            .groupingBy { it.fallback.code }
            .eachCount()

        return BlankStats(
            total = total,
            recovered = recovered,
            unrecovered = unrecovered,
            fallbackBreakdown = breakdown,
            recoveryRate = ratio(recovered, total)
        )
    }

    /**
     * 是否全部被接住：总条数大于零且每条都走了兜底或正常通过，即链路无悬空。
     * 注意：正常通过也算安全落地，本方法只判断有没有未处理条目。
     */
    fun allHandled(stats: BlankStats): Boolean {
        return stats.total > 0 && stats.recovered + stats.unrecovered == stats.total
    }

    /** 按兜底动作码查条数，便于报告定位哪类坏输入最多。 */
    fun countByFallback(stats: BlankStats, code: Int): Int {
        return stats.fallbackBreakdown[code] ?: 0
    }

    /** 按类别归集条数：六类输入各占多少，供报告分类列出。 */
    fun kindBreakdown(outcome: BlankOutcome): Map<BlankKind, Int> {
        return outcome.records.groupingBy { it.kind }.eachCount()
    }

    /** 归一值有限的条数：兜底结果必须全部有限，否则链路仍有隐患。 */
    fun finiteCount(outcome: BlankOutcome): Int {
        return outcome.records.count { it.normalized.isFinite() }
    }

    /** 出现最多的兜底动作码；无兜底时返回零码占位。 */
    fun dominantFallback(stats: BlankStats): Int {
        return stats.fallbackBreakdown.maxByOrNull { it.value }?.key ?: 0
    }

    /** 各类汇总行：类别、条数、兜底码一一对应，便于逐条追溯。 */
    fun kindRows(outcome: BlankOutcome): List<BlankKindRow> {
        return kindBreakdown(outcome).map { (kind, count) ->
            val fallback = outcome.records.first { it.kind == kind }.fallback
            BlankKindRow(kind = kind, count = count, fallbackCode = fallback.code)
        }
    }

    /** 未兜底正常条目占比：与接住率互为补数。 */
    fun unrecoveredRatio(stats: BlankStats): Double {
        if (stats.total == 0) return 0.0
        return stats.unrecovered.toDouble() / stats.total
    }

    /** 归一值均值：批量整体水平的概括量，空批量为零。 */
    fun averageNormalized(outcome: BlankOutcome): Double {
        if (outcome.records.isEmpty()) return 0.0
        return outcome.records.map { it.normalized }.average()
    }

    /** 归一值有限率：有限条数占总条数比率，空批量为零。 */
    fun finiteRatio(outcome: BlankOutcome): Double {
        if (outcome.records.isEmpty()) return 0.0
        return finiteCount(outcome).toDouble() / outcome.records.size
    }

    /** 兜底动作码清单：按记录顺序列出，供与分布表交叉核对。 */
    fun fallbackCodes(outcome: BlankOutcome): List<Int> {
        return outcome.records.map { it.fallback.code }
    }

    /** 接住条目涉及的类别：哪些坏输入被兜住，便于回看薄弱类别。 */
    fun recoveredKinds(outcome: BlankOutcome): List<BlankKind> {
        return outcome.records.filter { it.fallback != BlankFallback.OK }
            .map { it.kind }
            .distinct()
    }

    /** 批量归一值是否全部有限：非有限条数大于零即返回假。 */
    fun allFinite(outcome: BlankOutcome): Boolean {
        return outcome.records.all { it.normalized.isFinite() }
    }

    /** 出现过的类别清单：按记录首次出现顺序，供报告分类去重列出。 */
    fun presentKinds(outcome: BlankOutcome): List<BlankKind> {
        return outcome.records.map { it.kind }.distinct()
    }

    /** 安全比率：分母为零返回零，避免除零。 */
    private fun ratio(part: Int, whole: Int): Double {
        if (whole <= 0) return 0.0
        return part.toDouble() / whole
    }
}
