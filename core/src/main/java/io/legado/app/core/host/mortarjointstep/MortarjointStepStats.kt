package io.legado.app.core.host.mortarjointstep

/**
 * 凿刻分阶统计快照：汇总成功/非法调用、当前阶序号、累计工时系数与各阶命中次数。
 *
 * Stats 为纯 data class，不手写 copy/equals/hashCode；
 * Empty 为全零初始态，分阶表为空映射。
 */
data class MortarjointStepStats(
    val assignedCalls: Int,
    val invalidCalls: Int,
    val currentStageIndex: Int,
    val effortTotal: Double,
    val stageHits: Map<String, Int>
) {

    /** 快照即自身。 */
    fun snapshot(): MortarjointStepStats = this

    companion object {
        /** 初始空态：未做任何落阶。 */
        val Empty = MortarjointStepStats(0, 0, -1, 0.0, emptyMap())
    }
}

/** 由 Host 当前状态拼装统计快照。 */
fun MortarjointStepHost.toStats(): MortarjointStepStats = MortarjointStepStats(
    assignedCalls = assignCallCount(),
    invalidCalls = invalidCallCount(),
    currentStageIndex = currentStageIndex(),
    effortTotal = effortTotal(),
    stageHits = stageHitMap()
)
