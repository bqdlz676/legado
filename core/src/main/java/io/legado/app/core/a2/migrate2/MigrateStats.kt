package io.legado.app.core.a2.migrate2

/**
 * 迁移画像只读快照：步骤裁决计数、排序计数、各类异常计数与观测到的版本跨度。
 *
 * 为什么用不可变快照：计数在迁移链路里持续累加，直接暴露可变字段会让上层读到半更新
 * 状态；取快照时刻冻结一帧，各项指标基于同一帧数字对账。
 *
 * @param stepCheckCount 步骤裁决上报总次数
 * @param gapCount 缺中间步被拒的次数
 * @param rollbackCount 回退请求被拒的次数
 * @param orderCount 拓扑排序上报总次数
 * @param cyclicCount 检出成环依赖的次数
 * @param parallelCount 检出可并行批次的次数
 * @param versionSpan 观测到的单次迁移最大版本跨度（目标减起始）；无记录为 0
 */
data class MigrateStats(
    val stepCheckCount: Long,
    val gapCount: Long,
    val rollbackCount: Long,
    val orderCount: Long,
    val cyclicCount: Long,
    val parallelCount: Long,
    val versionSpan: Int,
) {
    companion object {
        /** 空基线：七项归零，避免下游对 null 快照拆字段。 */
        val Empty: MigrateStats = MigrateStats(0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 迁移统计累加器：裁决支路、排序支路与跨度支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么分三个 record 入口：gap/rollback 来自步骤可达性裁决，cyclic/parallel 来自
 * 拓扑排序，版本跨度来自实际迁移登记，三路数据在不同时机到达；合在一个入口会强迫
 * 上层先凑齐再上报。
 */
class MigrateStatsRecorder {

    private var stepCheckCount = 0L
    private var gapCount = 0L
    private var rollbackCount = 0L
    private var orderCount = 0L
    private var cyclicCount = 0L
    private var parallelCount = 0L
    private var versionSpan = 0

    /** 上报一次步骤裁决：计次数；gap 与 rollback 分别入账。 */
    fun recordCheck(result: StepCheckResult) {
        stepCheckCount++
        when (result.reason) {
            StepReason.GAP -> gapCount++
            StepReason.ROLLBACK -> rollbackCount++
            StepReason.OK -> Unit
        }
    }

    /** 上报一次拓扑排序：计次数；成环与可并行分别入账。 */
    fun recordOrder(result: OrderResult) {
        orderCount++
        if (result.status == OrderStatus.CYCLIC) cyclicCount++
        if (result.parallel) parallelCount++
    }

    /** 登记一次实际迁移的起止版本；跨度取历史最大值，负值不计入。 */
    fun recordMigration(from: Int, to: Int) {
        val span = to - from
        if (span > versionSpan) versionSpan = span
    }

    /** 取当前计数只读快照；版本跨度为历史峰值，不做平均。 */
    fun snapshot(): MigrateStats {
        return MigrateStats(
            stepCheckCount = stepCheckCount,
            gapCount = gapCount,
            rollbackCount = rollbackCount,
            orderCount = orderCount,
            cyclicCount = cyclicCount,
            parallelCount = parallelCount,
            versionSpan = versionSpan,
        )
    }
}
