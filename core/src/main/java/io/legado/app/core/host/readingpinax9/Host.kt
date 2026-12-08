package io.legado.app.core.host.readingpinax9

/** 域内边界、折算系数与得分基数：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */
private const val SLIPS_MIN: Int = 0
private const val SLIPS_MAX: Int = 36
private const val COEFFICIENT: Int = 250
private const val STAGE_FULL: Int = 3
private const val STAGE_SCORE_BASE: Int = 1000
private const val SCORE_DIVISOR: Int = 10

/**
 * 闸门分阶宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 三阶段闸门口径：每次提交把 slips 乘系数得 v（0..10000）；
 * 若 v >= gates[stage] 则 stage 进一级；stage 到 3 时 completedCount+1 且 stage 归 0。
 * scoreMilli = 1000 * stage + v / 10（Int 整除）。
 */
class SlipGateStageHost {

    private var model: SlipGateStageModel = SlipGateStageModel()
    private val stats: SlipGateStageStats = SlipGateStageStats()
    private var lastValue: Int = 0

    /** 对外只读快照；键序固定：lastValueMilli、stageIndex、completedCount、scoreMilli。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "lastValueMilli" to lastValue,
        "stageIndex" to model.stage,
        "completedCount" to model.completedCount,
        "scoreMilli" to model.scoreMilli,
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "slipsClampCount" to stats.slipsClampCount,
        "advanceCount" to stats.advanceCount,
        "completionCount" to stats.completionCount,
        "successCount" to stats.successCount,
    )

    /** 当前不可变状态。 */
    fun state(): SlipGateStageModel = model

    /** 投递一个事件；eventTotal 先记。 */
    fun dispatch(event: SlipGateStageEvent) {
        stats.eventTotal++
        when (event) {
            is SlipGateStageEvent.Submit -> onSubmit(event.slips)
            SlipGateStageEvent.Reset -> onReset()
        }
    }

    private fun onSubmit(rawSlips: Int) {
        val clampedSlips = rawSlips.coerceIn(SLIPS_MIN, SLIPS_MAX)
        if (clampedSlips != rawSlips) {
            stats.slipsClampCount++
        }
        val v = clampedSlips * COEFFICIENT
        var nextStage = model.stage
        var nextCompleted = model.completedCount
        if (v >= gates[nextStage]) {
            nextStage = nextStage + 1
            stats.advanceCount++
            if (nextStage == STAGE_FULL) {
                nextCompleted = nextCompleted + 1
                nextStage = 0
                stats.completionCount++
            }
        }
        val scoreMilli = STAGE_SCORE_BASE * nextStage + v / SCORE_DIVISOR
        lastValue = v
        model = SlipGateStageModel(clampedSlips, nextStage, nextCompleted, scoreMilli)
        stats.successCount++
    }

    private fun onReset() {
        lastValue = 0
        model = SlipGateStageModel()
    }

    companion object {
        /** 空基线宿主。 */
        val Empty = SlipGateStageHost()
    }

    private val gates: List<Int> = listOf(2000, 4000, 7000)
}
