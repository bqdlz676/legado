package io.legado.app.core.host.skeletonpulse

/**
 * 脉冲相位只读累计统计：事件总数、被拒数、推进次数、比例极值。
 *
 * @param events 进入状态机的事件总数
 * @param rejected 被规则拦截的事件数（非法周期、未装配推进等）
 * @param ticks 成功推进相位的次数
 * @param minRatio 观测到的最小明暗比例；无观测时为 1000
 * @param maxRatio 观测到的最大明暗比例；无观测时为 0
 */
data class SkeletonpulseStats(
    val events: Long,
    val rejected: Long,
    val ticks: Long,
    val minRatio: Int,
    val maxRatio: Int,
) {

    companion object {

        /** 空基线：计数归零，极值取默认边界。 */
        val Empty: SkeletonpulseStats = SkeletonpulseStats(0, 0, 0, 1000, 0)
    }

    /** 冻结一帧只读上报；键名固定，视觉层与测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "events" to events.toInt(),
        "rejected" to rejected.toInt(),
        "ticks" to ticks.toInt(),
        "minRatio" to minRatio,
        "maxRatio" to maxRatio,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class SkeletonpulseStatsRecorder {

    private var events = 0L
    private var rejected = 0L
    private var ticks = 0L
    private var minRatio = 1000
    private var maxRatio = 0

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次被规则拦截。 */
    fun recordRejected() {
        rejected++
    }

    /** 登记一次成功推进。 */
    fun recordTick() {
        ticks++
    }

    /** 观测一帧比例，就地更新极值。 */
    fun recordRatio(ratio: Int) {
        if (ratio < minRatio) {
            minRatio = ratio
        }
        if (ratio > maxRatio) {
            maxRatio = ratio
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SkeletonpulseStats =
        SkeletonpulseStats(events, rejected, ticks, minRatio, maxRatio)
}
