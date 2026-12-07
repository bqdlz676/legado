package io.legado.app.core.host.petalstep

/**
 * 花瓣宽幅测算状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：花瓣数、步长、边宽 ≥0 合法，负值落 Failed；花瓣数为 0 或步长为 0 落 Empty；
 * 单花宽 = 花瓣数 × 步长，总宽与单花宽同口径；总宽严格大于边宽记需缩瓣并落 Degraded；
 * 缩瓣建议步长 = 边宽 / 花瓣数，除法前先判花瓣数非零。
 */
class PetalstepHost {

    /** 当前测算结果（不可变，外部只读）。 */
    var state: StepResult = StepResult(
        petalCount = 0,
        step = 0,
        edgeWidth = 0,
        flowerWidth = 0,
        totalWidth = 0,
        needShrink = false,
        fitStep = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: StepStage = StepStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StepMark = StepMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PetalstepStats = PetalstepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: StepEvent): StepResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Adjust -> onAdjust(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onAdjust(e: StepEvent.Adjust): StepResult {
        if (e.petalCount < 0 || e.step < 0 || e.edgeWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "step-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.petalCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.PETALS_ZERO
            lastHint = "step-no-petals"
            reasonCode = 0
            state = StepResult(
                petalCount = 0,
                step = e.step,
                edgeWidth = e.edgeWidth,
                flowerWidth = 0,
                totalWidth = 0,
                needShrink = false,
                fitStep = 0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.step == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.STEP_ZERO
            lastHint = "step-no-step"
            reasonCode = 0
            state = StepResult(
                petalCount = e.petalCount,
                step = 0,
                edgeWidth = e.edgeWidth,
                flowerWidth = 0,
                totalWidth = 0,
                needShrink = false,
                fitStep = 0,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val flowerWidth = e.petalCount * e.step
        val totalWidth = flowerWidth
        val needShrink = totalWidth > e.edgeWidth
        val fitStep = if (needShrink) e.edgeWidth / e.petalCount else e.step
        state = StepResult(
            petalCount = e.petalCount,
            step = e.step,
            edgeWidth = e.edgeWidth,
            flowerWidth = flowerWidth,
            totalWidth = totalWidth,
            needShrink = needShrink,
            fitStep = fitStep,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            shrinkCount = stats.shrinkCount + if (needShrink) 1 else 0,
            petalTotal = stats.petalTotal + e.petalCount,
            widthTotal = stats.widthTotal + totalWidth,
        )
        lastMark = if (needShrink) StepMark.SHRINK else StepMark.READY
        lastHint = if (needShrink) "step-shrink-needed" else ""
        refreshStage(needShrink)
        return state
    }

    private fun onReset(): StepResult {
        state = StepResult(
            petalCount = 0,
            step = 0,
            edgeWidth = 0,
            flowerWidth = 0,
            totalWidth = 0,
            needShrink = false,
            fitStep = 0,
        )
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(shrink: Boolean) {
        if (stage == StepStage.Failed) return
        stage = when {
            !configured -> StepStage.Empty
            shrink -> StepStage.Degraded
            else -> StepStage.Ready
        }
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
    }
}
