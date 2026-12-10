package io.legado.app.core.host.embossstroke

/**
 * 笔画压深状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：笔宽与压深推算立体高整数近似，笔宽 < 3 判糊笔；
 * - 判据②：nowMs 由事件入参携带，快照原样回传，不读系统时钟；
 * - 判据③：纯整数运算，除数为常量非零，零值先判再除；
 * - 判据④：Ready / Degraded / Empty / Failed 四态封闭，字段均非空；
 * - 判据⑤：本包不与其他宿主包间相互 import；
 * - 判据⑥：只新增本包文件，不改既有实现。
 */
class EmbossstrokeHost {

    /** 当前笔画快照（不可变，外部只读）。 */
    var state: StrokeState = StrokeState(
        reason = StrokeReason.INITIAL,
        copyKey = StrokeSpec.KEY_INITIAL,
        strokeWidth = 0,
        depthX10 = 0,
        reliefHeightX10 = 0,
        blurred = false,
        suggestedDepthX10 = 0,
        nowMs = 0L,
    )
        private set

    /** 宿主显式四态。 */
    var stage: EmbossstrokeStage = EmbossstrokeStage.Empty
        private set

    /** Failed 携带的说明；常规态为空串。 */
    var reason: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: StrokeStats = StrokeStats.Empty
        private set

    /**
     * 事件入口：每条事件先计入事件总数，再分派到笔画评估或复位分支。
     * 先计总量是为了让观测打点连同非法与复位事件一起覆盖，不漏统计被拒收的入参。
     */
    fun dispatch(event: StrokeEvent): StrokeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StrokeEvent.Evaluate -> onEvaluate(event.strokeWidth, event.depthX10, event.nowMs)
            StrokeEvent.Reset -> onReset()
        }
    }

    /** 按优先级裁决一次笔画评估。 */
    private fun onEvaluate(strokeWidth: Int, depthX10: Int, nowMs: Long): StrokeState {
        if (strokeWidth < 0 || depthX10 < 0 || nowMs < 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = EmbossstrokeStage.Failed
            reason = "negative embossstroke input"
            state = StrokeState(
                reason = StrokeReason.INVALID,
                copyKey = StrokeSpec.KEY_INVALID,
                strokeWidth = strokeWidth,
                depthX10 = depthX10,
                reliefHeightX10 = 0,
                blurred = false,
                suggestedDepthX10 = 0,
                nowMs = nowMs,
            )
            return state
        }

        if (strokeWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            stage = EmbossstrokeStage.Empty
            reason = ""
            state = StrokeState(
                reason = StrokeReason.EMPTY_STROKE,
                copyKey = StrokeSpec.KEY_EMPTY_STROKE,
                strokeWidth = 0,
                depthX10 = depthX10,
                reliefHeightX10 = 0,
                blurred = false,
                suggestedDepthX10 = 0,
                nowMs = nowMs,
            )
            return state
        }

        val strokeBad = !StrokeSpec.strokeInRange(strokeWidth)
        val depthBad = !StrokeSpec.depthInRange(depthX10)
        var effectiveStroke = strokeWidth
        var effectiveDepth = depthX10
        if (strokeBad) {
            stats = stats.copy(strokeOutCount = stats.strokeOutCount + 1)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
            effectiveStroke = StrokeSpec.DEFAULT_STROKE
        }
        if (depthBad) {
            stats = stats.copy(depthOutCount = stats.depthOutCount + 1)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
            effectiveDepth = StrokeSpec.DEFAULT_DEPTH_X10
        }

        val reliefHeightX10 = effectiveStroke * effectiveDepth / StrokeSpec.RELIEF_DIVISOR
        val blurred = effectiveStroke < StrokeSpec.BLUR_BELOW
        val tall = reliefHeightX10 > effectiveStroke * StrokeSpec.TALL_MULT_X100 / 100

        val suggestedDepthX10 = when {
            blurred -> effectiveDepth * StrokeSpec.SUGGEST_BLUR_RATIO / 100
            tall -> effectiveDepth * StrokeSpec.SUGGEST_TALL_RATIO / 100
            else -> effectiveDepth
        }

        when {
            strokeBad -> {
                stage = EmbossstrokeStage.Degraded
                reason = ""
                state = StrokeState(
                    reason = StrokeReason.STROKE_OUT,
                    copyKey = StrokeSpec.KEY_STROKE_OUT,
                    strokeWidth = effectiveStroke,
                    depthX10 = effectiveDepth,
                    reliefHeightX10 = reliefHeightX10,
                    blurred = blurred,
                    suggestedDepthX10 = suggestedDepthX10,
                    nowMs = nowMs,
                )
            }
            depthBad -> {
                stage = EmbossstrokeStage.Degraded
                reason = ""
                state = StrokeState(
                    reason = StrokeReason.DEPTH_OUT,
                    copyKey = StrokeSpec.KEY_DEPTH_OUT,
                    strokeWidth = effectiveStroke,
                    depthX10 = effectiveDepth,
                    reliefHeightX10 = reliefHeightX10,
                    blurred = blurred,
                    suggestedDepthX10 = suggestedDepthX10,
                    nowMs = nowMs,
                )
            }
            blurred -> {
                stats = stats.copy(blurCount = stats.blurCount + 1)
                stage = EmbossstrokeStage.Degraded
                reason = ""
                state = StrokeState(
                    reason = StrokeReason.BLURRED,
                    copyKey = StrokeSpec.KEY_BLURRED,
                    strokeWidth = effectiveStroke,
                    depthX10 = effectiveDepth,
                    reliefHeightX10 = reliefHeightX10,
                    blurred = blurred,
                    suggestedDepthX10 = suggestedDepthX10,
                    nowMs = nowMs,
                )
            }
            tall -> {
                stats = stats.copy(tallCount = stats.tallCount + 1)
                stage = EmbossstrokeStage.Degraded
                reason = ""
                state = StrokeState(
                    reason = StrokeReason.RELIEF_TALL,
                    copyKey = StrokeSpec.KEY_RELIEF_TALL,
                    strokeWidth = effectiveStroke,
                    depthX10 = effectiveDepth,
                    reliefHeightX10 = reliefHeightX10,
                    blurred = blurred,
                    suggestedDepthX10 = suggestedDepthX10,
                    nowMs = nowMs,
                )
            }
            else -> {
                stats = stats.copy(readyCount = stats.readyCount + 1)
                stage = EmbossstrokeStage.Ready
                reason = ""
                state = StrokeState(
                    reason = StrokeReason.READY,
                    copyKey = StrokeSpec.KEY_READY,
                    strokeWidth = effectiveStroke,
                    depthX10 = effectiveDepth,
                    reliefHeightX10 = reliefHeightX10,
                    blurred = blurred,
                    suggestedDepthX10 = suggestedDepthX10,
                    nowMs = nowMs,
                )
            }
        }
        return state
    }

    /** 复位到初始快照；累计统计不清零。 */
    private fun onReset(): StrokeState {
        state = StrokeState(
            reason = StrokeReason.INITIAL,
            copyKey = StrokeSpec.KEY_INITIAL,
            strokeWidth = 0,
            depthX10 = 0,
            reliefHeightX10 = 0,
            blurred = false,
            suggestedDepthX10 = 0,
            nowMs = 0L,
        )
        stage = EmbossstrokeStage.Empty
        reason = ""
        return state
    }
}
