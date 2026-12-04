package io.legado.app.core.a2.port2

/**
 * 端口画像只读快照：映射数、conflict/dup/notFound 计数、平均映射数。
 *
 * @param mappings 已写入的映射条目数（冲突与重复对不计入）
 * @param conflicts 目标被异源占用的冲突次数
 * @param dups 键位重复绑定次数
 * @param notFound 释放未绑键位的次数
 * @param averageTargetsPerSource 平均每个有源端口名下的目标数；无源端口记 0 不除零
 */
data class PortStats(
    val mappings: Long,
    val conflicts: Long,
    val dups: Long,
    val notFound: Long,
    val averageTargetsPerSource: Double,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: PortStats = PortStats(0, 0, 0, 0, 0.0)
    }
}

/**
 * 端口画像累加器：登记、绑定、释放三路回执各记一笔，[snapshot] 冻结一帧对账。
 * 平均映射数只摊已写入的源端口；冲突对不进分母，避免抢占失败的源抬高平均口径。
 */
class PortStatsRecorder {

    private var mappings = 0L
    private var conflicts = 0L
    private var dups = 0L
    private var notFound = 0L
    private val targetsPerSource = mutableMapOf<Int, Int>()

    /** 记一次登记：写入则入映射账并累计该源目标数，冲突入 conflict 账。 */
    fun record(result: MapResult, source: Int) {
        if (result.accepted) {
            mappings++
            targetsPerSource.merge(source, 1) { old, _ -> old + 1 }
        } else if (result.conflict) {
            conflicts++
        }
    }

    /** 记一次绑定：重复绑入 dup 账。 */
    fun record(result: BindResult) {
        if (result.dup) dups++
    }

    /** 记一次释放：未绑入 notFound 账。 */
    fun record(result: ReleaseResult) {
        if (result.notFound) notFound++
    }

    /** 取当前计数只读快照；平均映射数在快照侧派生，不挂账避免双写漂移。 */
    fun snapshot(): PortStats {
        val averageTargetsPerSource = if (targetsPerSource.isEmpty()) {
            0.0
        } else {
            targetsPerSource.values.map { it.toDouble() }.average()
        }
        return PortStats(
            mappings = mappings,
            conflicts = conflicts,
            dups = dups,
            notFound = notFound,
            averageTargetsPerSource = averageTargetsPerSource,
        )
    }
}
