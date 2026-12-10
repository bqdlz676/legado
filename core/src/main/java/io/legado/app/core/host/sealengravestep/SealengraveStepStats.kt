package io.legado.app.core.host.sealengravestep

/**
 * 刻印分阶统计件：累计落阶/拒绝次数、五阶分流与最近一次刻深快照。
 * 为什么用 data class：统计件只做值携带，equals/hashCode 交给编译器，禁止手写。
 * 空态用 NaN 作为缺省刻深哨兵，而不是 null，保证字段永不悬空。
 */
data class SealengraveStepStats(
    val totalAssign: Int,
    val assignedCount: Int,
    val rejectedCount: Int,
    val grindCount: Int,
    val draftCount: Int,
    val punchCount: Int,
    val trimCount: Int,
    val impressCount: Int,
    val boundaryHitCount: Int,
    val sumDepthMm: Double,
    val lastDepthMm: Double,
    val lastStage: CarveStage?,
    val lastRejectedCode: StepErrorCode?
) {

    /** 落阶率：分母为总次数；totalAssign 为 0 时直接返回 0，避免除零。 */
    fun assignRate(): Double {
        if (totalAssign <= 0) return 0.0
        return assignedCount.toDouble() / totalAssign.toDouble()
    }

    /** 拒绝率：与落阶率互补，口径同为 totalAssign 作分母。 */
    fun rejectRate(): Double {
        if (totalAssign <= 0) return 0.0
        return rejectedCount.toDouble() / totalAssign.toDouble()
    }

    /** 平均刻深：仅累计落阶结论；无落阶记录时返回 NaN 哨兵。 */
    fun averageDepthMm(): Double {
        if (assignedCount <= 0) return Double.NaN
        return sumDepthMm / assignedCount.toDouble()
    }

    /** 单阶计数查询：供看板按工序取数，返回对应阶的累计次数。 */
    fun stageCount(stage: CarveStage): Int {
        return when (stage) {
            CarveStage.GRIND -> grindCount
            CarveStage.DRAFT -> draftCount
            CarveStage.PUNCH -> punchCount
            CarveStage.TRIM -> trimCount
            CarveStage.IMPRESS -> impressCount
        }
    }

    /** 压界率：落阶结论中正压边界的比例，分母为落阶次数。 */
    fun boundaryHitRate(): Double {
        if (assignedCount <= 0) return 0.0
        return boundaryHitCount.toDouble() / assignedCount.toDouble()
    }

    /** 快照自身：统计件不可变，对外返回当前值副本。 */
    fun snapshot(): SealengraveStepStats = this

    companion object {

        /** 空统计：零计数，刻深用 NaN 哨兵，工序与错误码缺省。 */
        val Empty = SealengraveStepStats(
            totalAssign = 0,
            assignedCount = 0,
            rejectedCount = 0,
            grindCount = 0,
            draftCount = 0,
            punchCount = 0,
            trimCount = 0,
            impressCount = 0,
            boundaryHitCount = 0,
            sumDepthMm = 0.0,
            lastDepthMm = Double.NaN,
            lastStage = null,
            lastRejectedCode = null
        )

        /**
         * 按一次分阶结果累计出新统计。
         * 为什么返回新对象而不是就地改：保持统计件值语义，回放与比对时不会串改历史。
         */
        fun record(prev: SealengraveStepStats, result: StepResult): SealengraveStepStats {
            return when (result) {
                is StepResult.Assigned -> {
                    val a = result.assignment
                    val counts = stageCounts(prev, a.stage)
                    SealengraveStepStats(
                        totalAssign = prev.totalAssign + 1,
                        assignedCount = prev.assignedCount + 1,
                        rejectedCount = prev.rejectedCount,
                        grindCount = counts.first,
                        draftCount = counts.second,
                        punchCount = counts.third,
                        trimCount = counts.fourth,
                        impressCount = counts.fifth,
                        boundaryHitCount = prev.boundaryHitCount + if (a.boundaryHit) 1 else 0,
                        sumDepthMm = prev.sumDepthMm + a.depthMm,
                        lastDepthMm = a.depthMm,
                        lastStage = a.stage,
                        lastRejectedCode = null
                    )
                }
                is StepResult.Rejected -> SealengraveStepStats(
                    totalAssign = prev.totalAssign + 1,
                    assignedCount = prev.assignedCount,
                    rejectedCount = prev.rejectedCount + 1,
                    grindCount = prev.grindCount,
                    draftCount = prev.draftCount,
                    punchCount = prev.punchCount,
                    trimCount = prev.trimCount,
                    impressCount = prev.impressCount,
                    boundaryHitCount = prev.boundaryHitCount,
                    sumDepthMm = prev.sumDepthMm,
                    lastDepthMm = prev.lastDepthMm,
                    lastStage = prev.lastStage,
                    lastRejectedCode = result.code
                )
            }
        }

        /** 五阶分流内部载体：按工序序次携带五个累计桶。 */
        private data class StageCounts(
            val first: Int,
            val second: Int,
            val third: Int,
            val fourth: Int,
            val fifth: Int
        )

        /** 把本次落阶工序累加到对应桶，其余桶沿用旧值。 */
        private fun stageCounts(prev: SealengraveStepStats, stage: CarveStage): StageCounts {
            return when (stage) {
                CarveStage.GRIND -> StageCounts(prev.grindCount + 1, prev.draftCount,
                    prev.punchCount, prev.trimCount, prev.impressCount)
                CarveStage.DRAFT -> StageCounts(prev.grindCount, prev.draftCount + 1,
                    prev.punchCount, prev.trimCount, prev.impressCount)
                CarveStage.PUNCH -> StageCounts(prev.grindCount, prev.draftCount,
                    prev.punchCount + 1, prev.trimCount, prev.impressCount)
                CarveStage.TRIM -> StageCounts(prev.grindCount, prev.draftCount,
                    prev.punchCount, prev.trimCount + 1, prev.impressCount)
                CarveStage.IMPRESS -> StageCounts(prev.grindCount, prev.draftCount,
                    prev.punchCount, prev.trimCount, prev.impressCount + 1)
            }
        }
    }
}
