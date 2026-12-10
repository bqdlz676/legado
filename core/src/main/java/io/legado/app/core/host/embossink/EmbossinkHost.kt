package io.legado.app.core.host.embossink

/**
 * 上墨状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：墨量与凸高推算落墨覆盖率，覆盖率 > 860 判溢墨；
 * - 判据②：nowMs 由事件入参携带，快照原样回传，不读系统时钟；
 * - 判据③：纯整数运算，除数为常量非零，零值先判再除；
 * - 判据④：Ready / Degraded / Empty / Failed 四态封闭，字段均非空；
 * - 判据⑤：本包不与其他宿主包间相互 import；
 * - 判据⑥：只新增本包文件，不改既有实现。
 */
class EmbossinkHost {

    /** 当前上墨快照（不可变，外部只读）。 */
    var state: InkState = InkState(
        reason = InkReason.INITIAL,
        copyKey = InkSpec.KEY_INITIAL,
        inkLevel = 0,
        reliefHeightX10 = 0,
        coverageX1000 = 0,
        overflow = false,
        lowInk = false,
        suggestedInk = 0,
        nowMs = 0L,
    )
        private set

    /** 宿主显式四态。 */
    var stage: EmbossinkStage = EmbossinkStage.Empty
        private set

    /** Failed 携带的说明；常规态为空串。 */
    var reason: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkStats = InkStats.Empty
        private set

    /**
     * 事件入口：每条事件先计入事件总数，再分派到上墨评估或复位分支。
     * 先计总量是为了让观测打点连同非法与复位事件一起覆盖，不漏统计被拒收的入参。
     */
    fun dispatch(event: InkEvent): InkState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkEvent.Evaluate -> onEvaluate(event.inkLevel, event.reliefHeightX10, event.nowMs)
            InkEvent.Reset -> onReset()
        }
    }

    /** 按优先级裁决一次上墨评估。 */
    private fun onEvaluate(inkLevel: Int, reliefHeightX10: Int, nowMs: Long): InkState {
        if (inkLevel < 0 || reliefHeightX10 < 0 || nowMs < 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = EmbossinkStage.Failed
            reason = "negative embossink input"
            state = InkState(
                reason = InkReason.INVALID,
                copyKey = InkSpec.KEY_INVALID,
                inkLevel = inkLevel,
                reliefHeightX10 = reliefHeightX10,
                coverageX1000 = 0,
                overflow = false,
                lowInk = false,
                suggestedInk = 0,
                nowMs = nowMs,
            )
            return state
        }

        if (inkLevel == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            stage = EmbossinkStage.Empty
            reason = ""
            state = InkState(
                reason = InkReason.EMPTY_INK,
                copyKey = InkSpec.KEY_EMPTY_INK,
                inkLevel = 0,
                reliefHeightX10 = reliefHeightX10,
                coverageX1000 = 0,
                overflow = false,
                lowInk = false,
                suggestedInk = 0,
                nowMs = nowMs,
            )
            return state
        }

        val inkBad = !InkSpec.inkInRange(inkLevel)
        val reliefBad = !InkSpec.reliefInRange(reliefHeightX10)
        var effectiveInk = inkLevel
        var effectiveRelief = reliefHeightX10
        if (inkBad) {
            stats = stats.copy(inkOutCount = stats.inkOutCount + 1)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
            effectiveInk = InkSpec.MAX_INK
        }
        if (reliefBad) {
            stats = stats.copy(reliefOutCount = stats.reliefOutCount + 1)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
            effectiveRelief = InkSpec.MAX_RELIEF_X10
        }

        val reliefBonus = effectiveRelief / InkSpec.BONUS_DIVISOR
        val rawCoverage = effectiveInk * (InkSpec.COVERAGE_DIVISOR + reliefBonus) / InkSpec.COVERAGE_DIVISOR
        val coverageX1000 = rawCoverage.coerceIn(InkSpec.MIN_INK, InkSpec.MAX_INK)
        val overflow = coverageX1000 > InkSpec.OVERFLOW_AT
        val lowInk = coverageX1000 < InkSpec.LOW_AT

        val suggestedInk = when {
            overflow -> InkSpec.OVERFLOW_SUGGEST
            lowInk -> (effectiveInk + InkSpec.LOW_BUMP).coerceAtMost(InkSpec.MAX_INK)
            else -> effectiveInk
        }

        when {
            inkBad -> {
                stage = EmbossinkStage.Degraded
                reason = ""
                state = InkState(
                    reason = InkReason.INK_OUT,
                    copyKey = InkSpec.KEY_INK_OUT,
                    inkLevel = effectiveInk,
                    reliefHeightX10 = effectiveRelief,
                    coverageX1000 = coverageX1000,
                    overflow = overflow,
                    lowInk = lowInk,
                    suggestedInk = suggestedInk,
                    nowMs = nowMs,
                )
            }
            reliefBad -> {
                stage = EmbossinkStage.Degraded
                reason = ""
                state = InkState(
                    reason = InkReason.RELIEF_OUT,
                    copyKey = InkSpec.KEY_RELIEF_OUT,
                    inkLevel = effectiveInk,
                    reliefHeightX10 = effectiveRelief,
                    coverageX1000 = coverageX1000,
                    overflow = overflow,
                    lowInk = lowInk,
                    suggestedInk = suggestedInk,
                    nowMs = nowMs,
                )
            }
            overflow -> {
                stats = stats.copy(overflowCount = stats.overflowCount + 1)
                stage = EmbossinkStage.Degraded
                reason = ""
                state = InkState(
                    reason = InkReason.OVERFLOW,
                    copyKey = InkSpec.KEY_OVERFLOW,
                    inkLevel = effectiveInk,
                    reliefHeightX10 = effectiveRelief,
                    coverageX1000 = coverageX1000,
                    overflow = overflow,
                    lowInk = lowInk,
                    suggestedInk = suggestedInk,
                    nowMs = nowMs,
                )
            }
            lowInk -> {
                stats = stats.copy(lowCount = stats.lowCount + 1)
                stage = EmbossinkStage.Degraded
                reason = ""
                state = InkState(
                    reason = InkReason.LOW_INK,
                    copyKey = InkSpec.KEY_LOW_INK,
                    inkLevel = effectiveInk,
                    reliefHeightX10 = effectiveRelief,
                    coverageX1000 = coverageX1000,
                    overflow = overflow,
                    lowInk = lowInk,
                    suggestedInk = suggestedInk,
                    nowMs = nowMs,
                )
            }
            else -> {
                stats = stats.copy(readyCount = stats.readyCount + 1)
                stage = EmbossinkStage.Ready
                reason = ""
                state = InkState(
                    reason = InkReason.READY,
                    copyKey = InkSpec.KEY_READY,
                    inkLevel = effectiveInk,
                    reliefHeightX10 = effectiveRelief,
                    coverageX1000 = coverageX1000,
                    overflow = overflow,
                    lowInk = lowInk,
                    suggestedInk = suggestedInk,
                    nowMs = nowMs,
                )
            }
        }
        return state
    }

    /** 复位到初始快照；累计统计不清零。 */
    private fun onReset(): InkState {
        state = InkState(
            reason = InkReason.INITIAL,
            copyKey = InkSpec.KEY_INITIAL,
            inkLevel = 0,
            reliefHeightX10 = 0,
            coverageX1000 = 0,
            overflow = false,
            lowInk = false,
            suggestedInk = 0,
            nowMs = 0L,
        )
        stage = EmbossinkStage.Empty
        reason = ""
        return state
    }
}
