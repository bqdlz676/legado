package io.legado.app.core.host.gearwheelstep

/**
 * 分阶统计件：按五阶累加落阶次数，保留最近一次落阶信息。
 * 不手写 copy/equals/hashCode；五阶各用一个整型字段，避免数组在 data class 里的引用比较坑。
 */
data class StepStats(
    val assignedCount: Int,
    val diversionCount: Int,
    val impulseCount: Int,
    val meshCount: Int,
    val upperStoneCount: Int,
    val lowerStoneCount: Int,
    val lastStageIndex: Int,
    val lastRatio: Double
) {

    /** 快照出口：返回自身副本，外部改不到内部字段。 */
    fun snapshot(): StepStats = this.copy()

    /**
     * 占比最高的阶：计数并列时取链条上游阶；一份未落时回 Diversion，不返回 null。
     * 适用条件：批量落阶后看主力阶；并列归上游是保守口径，避免下游虚高。
     */
    fun dominantStage(): Stage {
        if (assignedCount == 0) return Stage.Diversion
        val counts = listOf(
            Stage.Diversion to diversionCount,
            Stage.Impulse to impulseCount,
            Stage.Mesh to meshCount,
            Stage.UpperStone to upperStoneCount,
            Stage.LowerStone to lowerStoneCount
        )
        var best = Stage.Diversion
        var bestCount = -1
        for (entry in counts) {
            if (entry.second > bestCount) {
                bestCount = entry.second
                best = entry.first
            }
        }
        return best
    }

    /** 某一阶的累计次数：序号越界记 0，防外部传错阶号。 */
    fun countOf(stage: Stage): Int = when (stage) {
        Stage.Diversion -> diversionCount
        Stage.Impulse -> impulseCount
        Stage.Mesh -> meshCount
        Stage.UpperStone -> upperStoneCount
        Stage.LowerStone -> lowerStoneCount
    }

    companion object {
        /** 空态基线：计数全 0，最近阶号 -1 表示未落过阶。 */
        val Empty = StepStats(0, 0, 0, 0, 0, 0, -1, 0.0)

        /** 由单次落阶起一份统计：对应阶计数加 1，最近信息记本次。 */
        fun fromAssigned(assigned: StepAssigned): StepStats {
            return when (assigned.stage) {
                Stage.Diversion -> base(assigned, diversionCount = 1)
                Stage.Impulse -> base(assigned, impulseCount = 1)
                Stage.Mesh -> base(assigned, meshCount = 1)
                Stage.UpperStone -> base(assigned, upperStoneCount = 1)
                Stage.LowerStone -> base(assigned, lowerStoneCount = 1)
            }
        }

        private fun base(
            assigned: StepAssigned,
            diversionCount: Int = 0,
            impulseCount: Int = 0,
            meshCount: Int = 0,
            upperStoneCount: Int = 0,
            lowerStoneCount: Int = 0
        ): StepStats {
            return StepStats(
                assignedCount = 1,
                diversionCount = diversionCount,
                impulseCount = impulseCount,
                meshCount = meshCount,
                upperStoneCount = upperStoneCount,
                lowerStoneCount = lowerStoneCount,
                lastStageIndex = assigned.stage.index,
                lastRatio = assigned.ratio
            )
        }

        /** 合并两份统计：五阶计数与总数逐项相加；最近信息取后并入的一份。 */
        fun merge(a: StepStats, b: StepStats): StepStats {
            return StepStats(
                assignedCount = a.assignedCount + b.assignedCount,
                diversionCount = a.diversionCount + b.diversionCount,
                impulseCount = a.impulseCount + b.impulseCount,
                meshCount = a.meshCount + b.meshCount,
                upperStoneCount = a.upperStoneCount + b.upperStoneCount,
                lowerStoneCount = a.lowerStoneCount + b.lowerStoneCount,
                lastStageIndex = b.lastStageIndex,
                lastRatio = b.lastRatio
            )
        }
    }
}
