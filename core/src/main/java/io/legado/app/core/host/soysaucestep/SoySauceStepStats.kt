package io.legado.app.core.host.soysaucestep

/**
 * 分阶判定累计统计：判定次数、成功次数、被酸度降级次数、落入陈酿阶次数、分阶段计数。
 * 为什么用 data class：统计件不手写 copy/equals/hashCode，由编译器生成；Map 计数随 data class 一并比对。
 */
data class SoySauceStepStats(
    val decisions: Int,
    val okCount: Int,
    val demotedCount: Int,
    val agingCount: Int,
    val byStage: Map<StepStage, Int>
) {

    /** 快照：统计对象即不可变状态，snapshot 原样返回供上层留档。 */
    fun snapshot(): SoySauceStepStats = this

    /**
     * 累计一条判定结果，返回新统计对象。
     * 为什么降级与陈酿单列：这两项是工艺风险与成熟度的直接信号，单列后无需回扫明细即可汇总。
     * 为什么分阶段成表：各阶段停留批次量反映工艺堵点在哪一阶，是排产跟进的直接依据。
     */
    fun apply(decision: StepDecision): SoySauceStepStats {
        val nextDecisions = decisions + 1
        val nextOk = okCount + if (decision.errorCode == StepErrorCode.OK) 1 else 0
        val nextDemoted = demotedCount + if (decision.demotedByAcid) 1 else 0
        val nextAging = agingCount + if (decision.stage == StepStage.AGING) 1 else 0
        val nextMap = byStage.toMutableMap()
        nextMap[decision.stage] = (nextMap[decision.stage] ?: 0) + 1
        return SoySauceStepStats(
            decisions = nextDecisions,
            okCount = nextOk,
            demotedCount = nextDemoted,
            agingCount = nextAging,
            byStage = nextMap
        )
    }

    companion object {
        /** 空态统计：尚无任何判定，计数为零、分阶段为空表。 */
        val Empty = SoySauceStepStats(0, 0, 0, 0, emptyMap())
    }
}
