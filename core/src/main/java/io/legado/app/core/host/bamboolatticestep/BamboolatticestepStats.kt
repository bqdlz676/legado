package io.legado.app.core.host.bamboolatticestep

// 统计件：data class 承载分阶累计口径，snapshot() 出快照；companion 给 Empty 初始值。

/** 分阶统计快照：五阶计数、非法件数、最近工序名与最近错误码。 */
data class StepStats(
    val stripCount: Int,
    val bottomCount: Int,
    val ringCount: Int,
    val trayCount: Int,
    val lidCount: Int,
    val invalidCount: Int,
    val lastStageLabel: String?,
    val lastErrorCode: String?,
) {
    /** 出当前快照：字段即口径本身，不再二次加工，保证可逐字回算。 */
    fun snapshot(): StepStats = this

    companion object {
        /** 空态统计：全零、名称与错误码为空，作为累计起点。 */
        val Empty: StepStats = StepStats(
            stripCount = 0,
            bottomCount = 0,
            ringCount = 0,
            trayCount = 0,
            lidCount = 0,
            invalidCount = 0,
            lastStageLabel = null,
            lastErrorCode = null,
        )
    }
}

/** 统计累计器：逐条记录分阶结果，按工序落位；非法项只计错误码。 */
class StepStatsAccumulator(private var stats: StepStats = StepStats.Empty) {

    /** 记录一条分阶结果；Assigned 落对应阶位并刷新最近工序名。 */
    fun record(result: LatticeResult): StepStats {
        stats = when (result) {
            is LatticeResult.Assigned -> when (result.stage) {
                LatticeStage.STRIP -> stats.copy(
                    stripCount = stats.stripCount + 1,
                    lastStageLabel = result.stage.display(),
                    lastErrorCode = null,
                )
                LatticeStage.BOTTOM -> stats.copy(
                    bottomCount = stats.bottomCount + 1,
                    lastStageLabel = result.stage.display(),
                    lastErrorCode = null,
                )
                LatticeStage.RING -> stats.copy(
                    ringCount = stats.ringCount + 1,
                    lastStageLabel = result.stage.display(),
                    lastErrorCode = null,
                )
                LatticeStage.TRAY -> stats.copy(
                    trayCount = stats.trayCount + 1,
                    lastStageLabel = result.stage.display(),
                    lastErrorCode = null,
                )
                LatticeStage.LID -> stats.copy(
                    lidCount = stats.lidCount + 1,
                    lastStageLabel = result.stage.display(),
                    lastErrorCode = null,
                )
            }
            is LatticeResult.Invalid -> stats.copy(
                stripCount = stats.stripCount,
                bottomCount = stats.bottomCount,
                ringCount = stats.ringCount,
                trayCount = stats.trayCount,
                lidCount = stats.lidCount,
                invalidCount = stats.invalidCount + 1,
                lastStageLabel = stats.lastStageLabel,
                lastErrorCode = result.errorCode.code,
            )
        }
        return stats
    }

    /** 批量记录：逐条复用 record，保持单条口径一致。 */
    fun recordAll(results: List<LatticeResult>): StepStats {
        results.forEach { record(it) }
        return stats
    }

    /** 取当前快照。 */
    fun snapshot(): StepStats = stats.snapshot()

    /** 复位到 Empty；便于一轮批次结束后重新累计。 */
    fun reset(): StepStats {
        stats = StepStats.Empty
        return stats
    }

    /** 已落阶总数：五阶相加，不含非法件。 */
    fun assignedTotal(): Int =
        stats.stripCount + stats.bottomCount + stats.ringCount + stats.trayCount + stats.lidCount

    /** 落阶率：已落阶占累计总数比例；无记录时记 0，分母先判零避免除零。 */
    fun assignedRatio(): Double {
        val total = assignedTotal() + stats.invalidCount
        return if (total == 0) 0.0 else assignedTotal().toDouble() / total
    }

    /** 取指定工序的累计计数；按阶位逐项映射，避免外部拆字段。 */
    fun countOf(stage: LatticeStage): Int = when (stage) {
        LatticeStage.STRIP -> stats.stripCount
        LatticeStage.BOTTOM -> stats.bottomCount
        LatticeStage.RING -> stats.ringCount
        LatticeStage.TRAY -> stats.trayCount
        LatticeStage.LID -> stats.lidCount
    }

    /** 峰值工序：计数最高的一阶；五阶全空返回 null，避免空态猜默认阶。 */
    fun peakStage(): LatticeStage? {
        val candidates = listOf(
            LatticeStage.STRIP to stats.stripCount,
            LatticeStage.BOTTOM to stats.bottomCount,
            LatticeStage.RING to stats.ringCount,
            LatticeStage.TRAY to stats.trayCount,
            LatticeStage.LID to stats.lidCount,
        )
        val top = candidates.maxByOrNull { it.second } ?: return null
        return if (top.second == 0) null else top.first
    }
}
