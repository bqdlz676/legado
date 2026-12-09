package io.legado.app.core.host.shelfabacus12

/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val SPAN_MIN: Int = 0
private const val SPAN_MAX: Int = 20
private const val COEFFICIENT: Int = 500
private const val STAGE_FULL: Int = 3
private const val STAGE_SCORE_BASE: Int = 1000
private const val SCORE_DIVISOR: Int = 10

/**
 * 闸门分阶宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 三阶段闸门口径：每次提交把 span 乘系数得 v（0..10000）；
 * 若 v >= gates[stage] 则 stage 进一级；stage 到 3 时 completedCount+1 且 stage 归 0。
 * scoreMilli = 1000 * stage + v / 10（Int 整除）。
 */
class SpanGateStageHost {

    private var model: SpanGateStageModel = SpanGateStageModel()
    private val stats: SpanGateStageStats = SpanGateStageStats()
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
        "spanClampCount" to stats.spanClampCount,
        "advanceCount" to stats.advanceCount,
        "completionCount" to stats.completionCount,
        "successCount" to stats.successCount,
    )

    /** 当前不可变状态。 */
    fun state(): SpanGateStageModel = model

    /** 投递一个事件；eventTotal 先记。 */
    fun dispatch(event: SpanGateStageEvent) {
        stats.eventTotal++
        when (event) {
            is SpanGateStageEvent.Submit -> onSubmit(event.span)
            SpanGateStageEvent.Reset -> onReset()
        }
    }

    private fun onSubmit(rawSpan: Int) {
        val clampedSpan = rawSpan.coerceIn(SPAN_MIN, SPAN_MAX)
        if (clampedSpan != rawSpan) {
            stats.spanClampCount++
        }
        val v = clampedSpan * COEFFICIENT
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
        model = SpanGateStageModel(clampedSpan, nextStage, nextCompleted, scoreMilli)
        stats.successCount++
    }

    private fun onReset() {
        lastValue = 0
        model = SpanGateStageModel()
    }

    companion object {
        /** 空基线宿主。 */
        val Empty = SpanGateStageHost()
    }

    private val gates: List<Int> = listOf(2500, 5000, 7500)
}
