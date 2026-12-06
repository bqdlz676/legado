package io.legado.app.core.host.lifecycle2

/**
 * 生命周期层只读快照：迁移总量、被拒次数、各阶停留计数。
 *
 * @param transitions 迁移尝试总次数（含合法与被拒）
 * @param rejected 被拒迁移次数
 * @param dwellByStage 各阶停留次数；键为阶，值为落入该阶的记录数
 */
data class LifeStats(
    val transitions: Long,
    val rejected: Long,
    val dwellByStage: Map<Stage2, Long>,
) {

    companion object {
        /** 空基线：计数归零、停留表为空。 */
        val Empty: LifeStats = LifeStats(0, 0, emptyMap())
    }
}

/** 可变累加器：迁移判定点就地递增，取 [snapshot] 冻结一帧上报；本层不做状态推进。 */
class LifeStatsRecorder {

    private var transitions = 0L
    private var rejected = 0L
    private val dwell = HashMap<Stage2, Long>()

    /**
     * 登记一次迁移。
     *
     * @param accepted 是否合法通过
     * @param from 当前阶
     * @param to 目标阶；被拒时停留计入 from
     */
    fun recordTransition(accepted: Boolean, from: Stage2, to: Stage2) {
        transitions++
        if (!accepted) {
            rejected++
            dwell[from] = dwell.getOrDefault(from, 0) + 1
            return
        }
        dwell[to] = dwell.getOrDefault(to, 0) + 1
    }

    /** 取当前计数只读快照；停留表复制一份，外部改不动内部累计。 */
    fun snapshot(): LifeStats = LifeStats(transitions, rejected, dwell.toMap())
}
