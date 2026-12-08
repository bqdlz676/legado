package io.legado.app.core.host.embosschar

/**
 * 压凸字排版状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：字数与字号推算字距、总宽，总宽 > 版心判需换行；
 * - 判据②：nowMs 由事件入参携带，快照原样回传，不读系统时钟；
 * - 判据③：纯整数运算，除法除数为常量非零，先判零值再入算；
 * - 判据④：Ready / Degraded / Empty / Failed 四态封闭，字段均非空；
 * - 判据⑤：本包不与其他宿主包间相互 import；
 * - 判据⑥：只新增本包文件，不改既有实现。
 *
 * 时间口径：本包不读系统时钟；时刻序列由事件入参携带。
 */
class EmbosscharHost {

    /** 当前排版快照（不可变，外部只读）。 */
    var state: CharState = CharState(
        reason = CharReason.INITIAL,
        copyKey = CharSpec.KEY_INITIAL,
        charCount = 0,
        sizePx = 0,
        letterGapPx = 0,
        totalWidthPx = 0,
        measureWidthPx = 0,
        needWrap = false,
        nowMs = 0L,
    )
        private set

    /** 宿主显式四态。 */
    var stage: EmbosscharStage = EmbosscharStage.Empty
        private set

    /** Failed 携带的说明；常规态为空串。 */
    var reason: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CharStats = CharStats.Empty
        private set

    /**
     * 事件入口：每条事件先计入事件总数，再分派到排版评估或复位分支。
     * 先计总量是为了让观测打点连同非法与复位事件一起覆盖，不漏统计被拒收的入参。
     */
    fun dispatch(event: CharEvent): CharState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CharEvent.Evaluate -> onEvaluate(event.charCount, event.sizePx, event.measureWidthPx, event.nowMs)
            CharEvent.Reset -> onReset()
        }
    }

    /** 按优先级裁决一次排版评估。 */
    private fun onEvaluate(
        charCount: Int,
        sizePx: Int,
        measureWidthPx: Int,
        nowMs: Long,
    ): CharState {
        if (charCount < 0 || sizePx < 0 || measureWidthPx < 0 || nowMs < 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stage = EmbosscharStage.Failed
            reason = "negative embosschar input"
            state = CharState(
                reason = CharReason.INVALID,
                copyKey = CharSpec.KEY_INVALID,
                charCount = charCount,
                sizePx = 0,
                letterGapPx = 0,
                totalWidthPx = 0,
                measureWidthPx = measureWidthPx,
                needWrap = false,
                nowMs = nowMs,
            )
            return state
        }

        if (charCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            stage = EmbosscharStage.Empty
            reason = ""
            state = CharState(
                reason = CharReason.EMPTY_TEXT,
                copyKey = CharSpec.KEY_EMPTY_TEXT,
                charCount = 0,
                sizePx = 0,
                letterGapPx = 0,
                totalWidthPx = 0,
                measureWidthPx = measureWidthPx,
                needWrap = false,
                nowMs = nowMs,
            )
            return state
        }

        val sizeBad = !CharSpec.sizeInRange(sizePx)
        val widthNarrow = measureWidthPx < CharSpec.MIN_MEASURE_W_PX
        var effectiveSize = sizePx
        if (sizeBad) {
            stats = stats.copy(sizeOORCount = stats.sizeOORCount + 1)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
            effectiveSize = CharSpec.DEFAULT_SIZE_PX
        }
        if (widthNarrow) {
            stats = stats.copy(narrowCount = stats.narrowCount + 1)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
        }

        val letterGapPx = effectiveSize * CharSpec.GAP_RATIO_X100 / 100
        val totalWidthPx = charCount * effectiveSize + (charCount - CharSpec.SINGLE_CHAR) * letterGapPx
        val needWrap = totalWidthPx > measureWidthPx
        if (needWrap) {
            stats = stats.copy(wrapCount = stats.wrapCount + 1)
        }

        when {
            sizeBad -> {
                stage = EmbosscharStage.Degraded
                reason = ""
                state = CharState(
                    reason = CharReason.SIZE_OUT,
                    copyKey = CharSpec.KEY_SIZE_OUT,
                    charCount = charCount,
                    sizePx = effectiveSize,
                    letterGapPx = letterGapPx,
                    totalWidthPx = totalWidthPx,
                    measureWidthPx = measureWidthPx,
                    needWrap = needWrap,
                    nowMs = nowMs,
                )
            }
            widthNarrow -> {
                stage = EmbosscharStage.Degraded
                reason = ""
                state = CharState(
                    reason = CharReason.WIDTH_NARROW,
                    copyKey = CharSpec.KEY_WIDTH_NARROW,
                    charCount = charCount,
                    sizePx = effectiveSize,
                    letterGapPx = letterGapPx,
                    totalWidthPx = totalWidthPx,
                    measureWidthPx = measureWidthPx,
                    needWrap = needWrap,
                    nowMs = nowMs,
                )
            }
            needWrap -> {
                stage = EmbosscharStage.Degraded
                reason = ""
                state = CharState(
                    reason = CharReason.NEED_WRAP,
                    copyKey = CharSpec.KEY_NEED_WRAP,
                    charCount = charCount,
                    sizePx = effectiveSize,
                    letterGapPx = letterGapPx,
                    totalWidthPx = totalWidthPx,
                    measureWidthPx = measureWidthPx,
                    needWrap = needWrap,
                    nowMs = nowMs,
                )
            }
            else -> {
                stats = stats.copy(readyCount = stats.readyCount + 1)
                stage = EmbosscharStage.Ready
                reason = ""
                state = CharState(
                    reason = CharReason.READY,
                    copyKey = CharSpec.KEY_READY,
                    charCount = charCount,
                    sizePx = effectiveSize,
                    letterGapPx = letterGapPx,
                    totalWidthPx = totalWidthPx,
                    measureWidthPx = measureWidthPx,
                    needWrap = needWrap,
                    nowMs = nowMs,
                )
            }
        }
        return state
    }

    /** 复位到初始快照；累计统计不清零。 */
    private fun onReset(): CharState {
        state = CharState(
            reason = CharReason.INITIAL,
            copyKey = CharSpec.KEY_INITIAL,
            charCount = 0,
            sizePx = 0,
            letterGapPx = 0,
            totalWidthPx = 0,
            measureWidthPx = 0,
            needWrap = false,
            nowMs = 0L,
        )
        stage = EmbosscharStage.Empty
        reason = ""
        return state
    }
}
