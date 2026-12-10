package io.legado.app.core.host.embossblank2

/**
 * 三态空态状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：字号为 0 / 笔画非法 / 凸高为 0 分别给出文案键与建议档位；
 * - 判据②：nowMs 由事件入参携带，快照原样回传，不读系统时钟；
 * - 判据③：纯整数运算，零值先判再入算；
 * - 判据④：Ready / Degraded / Empty / Failed 四态封闭，字段均非空；
 * - 判据⑤：本包不与其他宿主包间相互 import；
 * - 判据⑥：只新增本包文件，不改既有实现。
 */
class Embossblank2Host {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: Blank2State = Blank2State(
        reason = Blank2Reason.INITIAL,
        copyKey = Blank2Spec.KEY_INITIAL,
        sizePx = 0,
        strokeWidth = 0,
        reliefHeightX10 = 0,
        suggestSizePx = 0,
        suggestStroke = 0,
        suggestReliefX10 = 0,
        nowMs = 0L,
    )
        private set

    /** 宿主显式四态。 */
    var stage: Embossblank2Stage = Embossblank2Stage.Empty
        private set

    /** Failed 携带的说明；常规态为空串。 */
    var reason: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Blank2Stats = Blank2Stats.Empty
        private set

    /**
     * 事件入口：每条事件先计入事件总数，再分派到空态评估或复位分支。
     * 先计总量是为了让观测打点连同非法与复位事件一起覆盖，不漏统计被拒收的入参。
     */
    fun dispatch(event: Blank2Event): Blank2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Blank2Event.Evaluate -> onEvaluate(event.sizePx, event.strokeWidth, event.reliefHeightX10, event.nowMs)
            Blank2Event.Reset -> onReset()
        }
    }

    /** 按优先级裁决一次空态评估。 */
    private fun onEvaluate(
        sizePx: Int,
        strokeWidth: Int,
        reliefHeightX10: Int,
        nowMs: Long,
    ): Blank2State {
        if (sizePx < 0 || strokeWidth < 0 || reliefHeightX10 < 0 || nowMs < 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = Embossblank2Stage.Failed
            reason = "negative embossblank2 input"
            state = Blank2State(
                reason = Blank2Reason.INVALID,
                copyKey = Blank2Spec.KEY_INVALID,
                sizePx = sizePx,
                strokeWidth = strokeWidth,
                reliefHeightX10 = reliefHeightX10,
                suggestSizePx = 0,
                suggestStroke = 0,
                suggestReliefX10 = 0,
                nowMs = nowMs,
            )
            return state
        }

        if (sizePx == 0) {
            stats = stats.copy(sizeZeroCount = stats.sizeZeroCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
            stage = Embossblank2Stage.Empty
            reason = ""
            state = Blank2State(
                reason = Blank2Reason.EMPTY_SIZE,
                copyKey = Blank2Spec.KEY_SIZE_ZERO,
                sizePx = sizePx,
                strokeWidth = strokeWidth,
                reliefHeightX10 = reliefHeightX10,
                suggestSizePx = Blank2Spec.DEFAULT_SIZE_PX,
                suggestStroke = Blank2Spec.DEFAULT_STROKE,
                suggestReliefX10 = Blank2Spec.DEFAULT_RELIEF_X10,
                nowMs = nowMs,
            )
            return state
        }

        if (strokeWidth == 0) {
            stats = stats.copy(strokeZeroCount = stats.strokeZeroCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
            stage = Embossblank2Stage.Empty
            reason = ""
            state = Blank2State(
                reason = Blank2Reason.EMPTY_STROKE,
                copyKey = Blank2Spec.KEY_STROKE_ILLEGAL,
                sizePx = sizePx,
                strokeWidth = strokeWidth,
                reliefHeightX10 = reliefHeightX10,
                suggestSizePx = Blank2Spec.DEFAULT_SIZE_PX,
                suggestStroke = Blank2Spec.DEFAULT_STROKE,
                suggestReliefX10 = Blank2Spec.DEFAULT_RELIEF_X10,
                nowMs = nowMs,
            )
            return state
        }

        if (reliefHeightX10 == 0) {
            stats = stats.copy(reliefZeroCount = stats.reliefZeroCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
            stage = Embossblank2Stage.Empty
            reason = ""
            state = Blank2State(
                reason = Blank2Reason.EMPTY_RELIEF,
                copyKey = Blank2Spec.KEY_RELIEF_ZERO,
                sizePx = sizePx,
                strokeWidth = strokeWidth,
                reliefHeightX10 = reliefHeightX10,
                suggestSizePx = Blank2Spec.DEFAULT_SIZE_PX,
                suggestStroke = Blank2Spec.DEFAULT_STROKE,
                suggestReliefX10 = Blank2Spec.DEFAULT_RELIEF_X10,
                nowMs = nowMs,
            )
            return state
        }

        stats = stats.copy(readyCount = stats.readyCount + 1)
        stage = Embossblank2Stage.Ready
        reason = ""
        state = Blank2State(
            reason = Blank2Reason.READY,
            copyKey = Blank2Spec.KEY_READY,
            sizePx = sizePx,
            strokeWidth = strokeWidth,
            reliefHeightX10 = reliefHeightX10,
            suggestSizePx = sizePx,
            suggestStroke = strokeWidth,
            suggestReliefX10 = reliefHeightX10,
            nowMs = nowMs,
        )
        return state
    }

    /** 复位到初始快照；累计统计不清零。 */
    private fun onReset(): Blank2State {
        state = Blank2State(
            reason = Blank2Reason.INITIAL,
            copyKey = Blank2Spec.KEY_INITIAL,
            sizePx = 0,
            strokeWidth = 0,
            reliefHeightX10 = 0,
            suggestSizePx = 0,
            suggestStroke = 0,
            suggestReliefX10 = 0,
            nowMs = 0L,
        )
        stage = Embossblank2Stage.Empty
        reason = ""
        return state
    }
}
