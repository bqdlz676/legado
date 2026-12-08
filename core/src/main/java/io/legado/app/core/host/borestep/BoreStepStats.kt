package io.legado.app.core.host.borestep

/**
 * 分阶统计：计数四类状态、最近落阶工序与更新时间。
 * 为什么用 data class：字段都是可序列化的量度，自动生成 equals/hashCode 便于快照对照；
 * 禁手写 copy/equals/hashCode，避免和自动实现打架。
 */
data class BoreStepStats(
    val callCount: Int,
    val readyCount: Int,
    val degradedCount: Int,
    val failedCount: Int,
    val emptyCount: Int,
    val selectWoodCount: Int,
    val cutBlankCount: Int,
    val boreCavityCount: Int,
    val reedSetCount: Int,
    val polishCount: Int,
    val boundaryHitCount: Int,
    val lastStage: String,
    val lastBandText: String,
    val lastUpdateMs: Long
) {

    /** 汇总快照：对外只暴露一份不可变计数。 */
    fun snapshot(): BoreStepStats = this

    /**
     * 按新状态累加计数；Ready 态顺带记下落阶工序名，便于回看最近一次排产。
     * 适用条件：每次 classify 只调一次，计数单调增长；复位另走 Empty 基线。
     */
    fun record(state: BoreStepState, nowMs: Long): BoreStepStats {
        val ready = if (state is BoreStepState.Ready) readyCount + 1 else readyCount
        val degraded = if (state is BoreStepState.Degraded) degradedCount + 1 else degradedCount
        val failed = if (state is BoreStepState.Failed) failedCount + 1 else failedCount
        val empty = if (state is BoreStepState.Empty) emptyCount + 1 else emptyCount
        val stage = when (state) {
            is BoreStepState.Ready -> state.result.stageLabel
            else -> lastStage
        }
        val bandText = when (state) {
            is BoreStepState.Ready -> state.result.bandText
            else -> lastBandText
        }
        // 分档命中计数：Ready 态按落阶工序进对应桶，便于回看各档坯料分布。
        val (sel, cut, bore, reed, polish) = when (state) {
            is BoreStepState.Ready -> when (state.result.stage) {
                BoreStage.SELECT_WOOD -> listOf(selectWoodCount + 1, cutBlankCount, boreCavityCount, reedSetCount, polishCount)
                BoreStage.CUT_BLANK -> listOf(selectWoodCount, cutBlankCount + 1, boreCavityCount, reedSetCount, polishCount)
                BoreStage.BORE_CAVITY -> listOf(selectWoodCount, cutBlankCount, boreCavityCount + 1, reedSetCount, polishCount)
                BoreStage.REED_SET -> listOf(selectWoodCount, cutBlankCount, boreCavityCount, reedSetCount + 1, polishCount)
                BoreStage.POLISH -> listOf(selectWoodCount, cutBlankCount, boreCavityCount, reedSetCount, polishCount + 1)
            }
            else -> listOf(selectWoodCount, cutBlankCount, boreCavityCount, reedSetCount, polishCount)
        }
        // 边界命中计数：恰好落在四道边界上的判定单独累计，便于回看边界归属争议量。
        val boundaryHits = if (state is BoreStepState.Ready && state.result.exactBoundary) {
            boundaryHitCount + 1
        } else {
            boundaryHitCount
        }
        return copy(
            callCount = callCount + 1,
            readyCount = ready,
            degradedCount = degraded,
            failedCount = failed,
            emptyCount = empty,
            selectWoodCount = sel,
            cutBlankCount = cut,
            boreCavityCount = bore,
            reedSetCount = reed,
            polishCount = polish,
            boundaryHitCount = boundaryHits,
            lastStage = stage,
            lastBandText = bandText,
            lastUpdateMs = nowMs
        )
    }

    /** 带更新时间的副本：复位后用入参时间戳刷新，不读系统钟。 */
    fun withUpdate(nowMs: Long): BoreStepStats = copy(lastUpdateMs = nowMs)

    companion object {
        /** 空态基线：全零计数，工序占位为空串。 */
        val Empty = BoreStepStats(
            callCount = 0,
            readyCount = 0,
            degradedCount = 0,
            failedCount = 0,
            emptyCount = 0,
            selectWoodCount = 0,
            cutBlankCount = 0,
            boreCavityCount = 0,
            reedSetCount = 0,
            polishCount = 0,
            boundaryHitCount = 0,
            lastStage = "",
            lastBandText = "",
            lastUpdateMs = 0L
        )
    }
}
