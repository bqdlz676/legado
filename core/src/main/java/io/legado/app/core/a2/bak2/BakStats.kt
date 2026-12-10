package io.legado.app.core.a2.bak2

/**
 * 备份画像只读快照：备份次数、全量/增量分布、四类异常计数、平均耗时与体积。
 *
 * 为什么用不可变快照：计数在备份链路里持续累加，直接暴露可变字段会让上层读到半更新
 * 状态；取快照时刻冻结一帧，各项指标基于同一帧数字对账。
 *
 * @param backupCount 备份上报总次数
 * @param fullCount 全量备份次数
 * @param incrementalCount 增量备份次数
 * @param baseMissingCount 基准缺失降级全量的次数
 * @param incompleteCount 校验判不完整的次数
 * @param emptyInputCount 空清单返空计划的次数
 * @param avgDurationMillis 平均单次备份耗时（毫秒）；无记录时为 0，不除零
 * @param avgBytes 平均单次备份体积（字节）；无记录时为 0，不除零
 */
data class BakStats(
    val backupCount: Long,
    val fullCount: Long,
    val incrementalCount: Long,
    val baseMissingCount: Long,
    val incompleteCount: Long,
    val emptyInputCount: Long,
    val avgDurationMillis: Double,
    val avgBytes: Double,
) {
    companion object {
        /** 空基线：八项归零，避免下游对 null 快照拆字段。 */
        val Empty: BakStats = BakStats(0, 0, 0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 备份统计累加器：计划支路、校验支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么分两个 record 入口：计划类型与降级标记来自备份计划裁决，incomplete 来自
 * 事后校验，两路数据在不同时机到达；合在一个入口会强迫上层先凑齐再上报。耗时与
 * 体积随计划一并记录，它们描述的是同一次备份运行。
 */
class BakStatsRecorder {

    private var backupCount = 0L
    private var fullCount = 0L
    private var incrementalCount = 0L
    private var baseMissingCount = 0L
    private var incompleteCount = 0L
    private var emptyInputCount = 0L
    private var durationSum = 0L
    private var bytesSum = 0L

    /** 上报一次备份计划：计次数、类型与降级标记，并累计耗时与体积。 */
    fun recordPlan(plan: BackupPlan, durationMillis: Long, bytes: Long) {
        backupCount++
        when (plan.kind) {
            BackupKind.FULL -> fullCount++
            BackupKind.INCREMENTAL -> incrementalCount++
        }
        if (plan.baseMissing) baseMissingCount++
        if (plan.emptyInput) emptyInputCount++
        durationSum += durationMillis.coerceAtLeast(0L)
        bytesSum += bytes.coerceAtLeast(0L)
    }

    /** 上报一次备份校验：仅判不完整时计数。 */
    fun recordVerify(result: VerificationResult) {
        if (result.incomplete) incompleteCount++
    }

    /** 取当前计数只读快照；平均耗时与体积按备份次数摊，零记录返 0。 */
    fun snapshot(): BakStats {
        val avgDuration = if (backupCount == 0L) 0.0 else durationSum.toDouble() / backupCount
        val avgBytes = if (backupCount == 0L) 0.0 else bytesSum.toDouble() / backupCount
        return BakStats(
            backupCount = backupCount,
            fullCount = fullCount,
            incrementalCount = incrementalCount,
            baseMissingCount = baseMissingCount,
            incompleteCount = incompleteCount,
            emptyInputCount = emptyInputCount,
            avgDurationMillis = avgDuration,
            avgBytes = avgBytes,
        )
    }
}
