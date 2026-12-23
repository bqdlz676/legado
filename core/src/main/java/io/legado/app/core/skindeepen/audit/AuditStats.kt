package io.legado.app.core.skindeepen.audit

/**
 * 对比度审计统计画像：跨轮累计的只读快照，与单次审计结论解耦，不污染 [AuditOutcome]。
 *
 * 〔口径〕`rounds` 为审计轮次；`checkedCount` 为校验条目总数；
 * `failCount` 为未达标条目数；`suggestionCount` 为带出明度建议的条数。
 */
data class AuditStats(
    val rounds: Int,
    val checkedCount: Int,
    val failCount: Int,
    val suggestionCount: Int,
) {

    companion object {
        /** 空画像：未记录任何一轮时的基线，字段全 0。 */
        val Empty: AuditStats = AuditStats(0, 0, 0, 0)

        /** 由各累计分量直接拼快照；分量不做二次归一，调用方负责口径一致。 */
        fun snapshot(
            rounds: Int,
            checkedCount: Int,
            failCount: Int,
            suggestionCount: Int,
        ): AuditStats = AuditStats(rounds, checkedCount, failCount, suggestionCount)
    }
}

/**
 * 审计画像累计器：逐轮 [record] 喂入结论，[snapshot] 出只读快照。
 * 纯内存、纯 JVM；不记日志、不读时钟、不持线程，累计状态私有于本实例。
 */
class AuditStatsRecorder {

    private var rounds: Int = 0
    private var checkedCount: Int = 0
    private var failCount: Int = 0
    private var suggestionCount: Int = 0

    /** 记录一轮审计结论；Insufficient 轮次也计轮次，不丢空态口径。 */
    fun record(outcome: AuditOutcome) {
        rounds += 1
        val entries = when (outcome) {
            is AuditOutcome.Passed -> outcome.entries
            is AuditOutcome.Reviewed -> outcome.entries
            is AuditOutcome.Insufficient -> emptyList()
        }
        checkedCount += entries.size
        failCount += entries.count { !it.passed }
        suggestionCount += entries.count { it.suggestion != null }
    }

    /** 出当前快照；快照为不可变值，后续累计不再回写本快照。 */
    fun snapshot(): AuditStats = AuditStats.snapshot(
        rounds = rounds,
        checkedCount = checkedCount,
        failCount = failCount,
        suggestionCount = suggestionCount,
    )
}
