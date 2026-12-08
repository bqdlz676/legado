package io.legado.app.core.host.batstep

/**
 * 蝠列间距排布状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：蝠数、间距、框宽 ≥0 合法，负值落 Failed；三者任一为 0 落 Empty；
 * 总占宽 = 蝠数 × 间距；末蝠余宽 = 框宽 − 总占宽，不足截到 0；单侧留白 = 余宽 / 2；
 * 余宽 >0 判需对称留白；总占宽严格大于框宽判超宽并落 Degraded。
 * nowMs 仅入参透传，不取系统时钟；包间互不 import。
 */
class BatstepHost {

    /** 当前排布结果（不可变，外部只读）；变更只能经 dispatch 写入，避免状态被旁路改乱。 */
    var state: StepResult = StepResult(
        batCount = 0,
        pitch = 0,
        frameWidth = 0,
        occupiedWidth = 0,
        remainder = 0,
        sideMargin = 0,
        needSymmetric = false,
        overflow = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed；状态落位固定，渲染层按态取文案而不反推结果字段。 */
    var stage: StepStage = StepStage.Empty
        private set

    /** Failed 原因码；常规态为 0。码值区分非法类别，提示文案只作展示，判定认码不认文案。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记；标记与阶段分开，壳层可按事件类型单独打点而不依赖当前阶段。 */
    var lastMark: StepMark = StepMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。空串即代表无提示，渲染层无需再判空拼文案。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BatstepStats = BatstepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口；所有状态翻转与统计递增都收口到这里，外部不直接改私有字段。 */
    fun dispatch(event: StepEvent): StepResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Adjust -> onAdjust(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onAdjust(e: StepEvent.Adjust): StepResult {
        if (e.batCount < 0 || e.pitch < 0 || e.frameWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "batstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        if (e.batCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.BAT_ZERO
            lastHint = "batstep-bat-zero"
            reasonCode = 0
            state = StepResult(
                batCount = 0,
                pitch = e.pitch,
                frameWidth = e.frameWidth,
                occupiedWidth = 0,
                remainder = 0,
                sideMargin = 0,
                needSymmetric = false,
                overflow = false,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.pitch == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.PITCH_ZERO
            lastHint = "batstep-pitch-zero"
            reasonCode = 0
            state = StepResult(
                batCount = e.batCount,
                pitch = 0,
                frameWidth = e.frameWidth,
                occupiedWidth = 0,
                remainder = 0,
                sideMargin = 0,
                needSymmetric = false,
                overflow = false,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.frameWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.FRAME_ZERO
            lastHint = "batstep-frame-zero"
            reasonCode = 0
            state = StepResult(
                batCount = e.batCount,
                pitch = e.pitch,
                frameWidth = 0,
                occupiedWidth = 0,
                remainder = 0,
                sideMargin = 0,
                needSymmetric = false,
                overflow = false,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        val occupiedWidth = e.batCount * e.pitch
        val remainder = if (e.frameWidth > occupiedWidth) e.frameWidth - occupiedWidth else 0
        val sideMargin = remainder / HALF
        val overflow = occupiedWidth > e.frameWidth
        val needSymmetric = remainder > 0
        state = StepResult(
            batCount = e.batCount,
            pitch = e.pitch,
            frameWidth = e.frameWidth,
            occupiedWidth = occupiedWidth,
            remainder = remainder,
            sideMargin = sideMargin,
            needSymmetric = needSymmetric,
            overflow = overflow,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            overflowCount = stats.overflowCount + if (overflow) 1 else 0,
            batTotal = stats.batTotal + e.batCount,
            widthTotal = stats.widthTotal + occupiedWidth,
        )
        lastMark = if (overflow) StepMark.OVERFLOW else StepMark.READY
        lastHint = if (overflow) "batstep-overflow" else ""
        refreshStage(overflow)
        return state
    }

    private fun onReset(): StepResult {
        state = StepResult(
            batCount = 0,
            pitch = 0,
            frameWidth = 0,
            occupiedWidth = 0,
            remainder = 0,
            sideMargin = 0,
            needSymmetric = false,
            overflow = false,
        )
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(overflow: Boolean) {
        if (stage == StepStage.Failed) return
        stage = when {
            !configured -> StepStage.Empty
            overflow -> StepStage.Degraded
            else -> StepStage.Ready
        }
    }

    companion object {
        /** 留白除数：余宽对折得单侧留白。 */
        const val HALF = 2

        const val CODE_INVALID_INPUT = 1
    }
}
