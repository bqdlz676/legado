package io.legado.app.core.host.fontsize

/**
 * 字号档位状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：八档字号与步进 ±[FontsizeSpec.STEP_X10]，步进超出上下界钳位；
 * - 判据②：字号越界先钳位到界内，计 clamped；屏宽过窄计 invalid 并回落默认档；
 * - 判据③：字号与屏宽组合折算每行字数，低于最小字数视为组合不合法；
 * - 判据④：屏宽非正数拒收并落 Empty；负值输入落 Failed；
 * - 判据⑤：步进上 / 下分别累计，复位不清累计统计；
 * - 判据⑥：Ready / Degraded(有越界或过窄) / Empty(未拿屏宽) / Failed。
 *
 * 时间口径：本包不读系统时钟；如需时刻序列由事件入参携带。
 */
class FontsizeHost {

    /** 当前字号快照（不可变，外部只读）。 */
    var state: FontsizeState = FontsizeState(
        sizeX10 = FontsizeSpec.DEFAULT_SIZE_X10,
        screenWidthPx = 0,
        charsPerLine = 0,
        ladderIndex = FontsizeSpec.ladderIndex(FontsizeSpec.DEFAULT_SIZE_X10),
    )
        private set

    /** 宿主显式四态。 */
    var stage: FontsizeStage = FontsizeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件处置标记。 */
    var lastMark: FontsizeMark = FontsizeMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FontsizeStats = FontsizeStats.Empty
        private set

    /** 是否出现过越界 / 过窄（Degraded 口径，一旦落定不被常规事件覆盖）。 */
    private var hasDegraded: Boolean = false

    /** 是否已拿到有效屏宽。 */
    private var widthSet: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；设置、重排、步进与复位在此收口，避免旁路直接改态。 */
    fun dispatch(event: FontsizeEvent): FontsizeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FontsizeEvent.SetSize -> onSetSize(event.sizeX10)
            is FontsizeEvent.Resize -> onResize(event.widthPx)
            FontsizeEvent.StepUp -> onStep(+1)
            FontsizeEvent.StepDown -> onStep(-1)
            FontsizeEvent.Reset -> onReset()
        }
    }

    /** 判据①②：下发字号，越界钳位并计降级；负值落 Failed。 */
    private fun onSetSize(sizeX10: Int): FontsizeState {
        if (sizeX10 < 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stage = FontsizeStage.Failed
            reason = "size negative"
            lastMark = FontsizeMark.INVALID
            lastHint = "negative-size"
            return state
        }
        val clamped = FontsizeSpec.clamp(sizeX10)
        if (clamped != sizeX10) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            hasDegraded = true
        }
        if (!FontsizeSpec.inRange(sizeX10)) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            hasDegraded = true
        }
        applySize(clamped)
        lastMark = if (clamped != sizeX10) FontsizeMark.CLAMPED else FontsizeMark.PLAIN
        lastHint = if (clamped != sizeX10) "clamped-size" else null
        refreshStage()
        return state
    }

    /** 判据③④：下发屏宽，过窄降级并回落；非正数拒收落 Empty。 */
    private fun onResize(widthPx: Int): FontsizeState {
        if (widthPx < 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stage = FontsizeStage.Failed
            reason = "width negative"
            lastMark = FontsizeMark.INVALID
            lastHint = "negative-width"
            return state
        }
        if (widthPx == 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            widthSet = false
            stage = FontsizeStage.Empty
            lastMark = FontsizeMark.REJECTED
            lastHint = "no-width"
            state = recompute(state.sizeX10, 0)
            return state
        }
        widthSet = true
        if (widthPx < FontsizeSpec.MIN_WIDTH_PX) {
            stats = stats.copy(narrowCount = stats.narrowCount + 1)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
            hasDegraded = true
            val fallback = FontsizeSpec.DEFAULT_SIZE_X10
            applySize(fallback)
            lastMark = FontsizeMark.FALLBACK
            lastHint = "width-narrow"
            refreshStage()
            return state
        }
        state = recompute(state.sizeX10, widthPx)
        lastMark = FontsizeMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    /** 判据①⑤：步进一档，触界钳位；分别累计上 / 下次数。 */
    private fun onStep(dir: Int): FontsizeState {
        val target = state.sizeX10 + dir * FontsizeSpec.STEP_X10
        val clamped = FontsizeSpec.clamp(target)
        if (clamped != target) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            hasDegraded = true
        }
        stats = if (dir > 0) {
            stats.copy(stepUpCount = stats.stepUpCount + 1)
        } else {
            stats.copy(stepDownCount = stats.stepDownCount + 1)
        }
        applySize(clamped)
        lastMark = if (clamped != target) FontsizeMark.CLAMPED else FontsizeMark.PLAIN
        lastHint = if (clamped != target) "step-clamped" else null
        refreshStage()
        return state
    }

    /** 复位到初始快照；累计统计不清零。 */
    private fun onReset(): FontsizeState {
        state = FontsizeState(
            sizeX10 = FontsizeSpec.DEFAULT_SIZE_X10,
            screenWidthPx = 0,
            charsPerLine = 0,
            ladderIndex = FontsizeSpec.ladderIndex(FontsizeSpec.DEFAULT_SIZE_X10),
        )
        widthSet = false
        hasDegraded = false
        stage = FontsizeStage.Empty
        reason = null
        lastMark = FontsizeMark.PLAIN
        lastHint = null
        return state
    }

    /** 落字号并重算行容量；组合不合法（字数不足）回落默认档并计兜底。 */
    private fun applySize(sizeX10: Int) {
        val width = state.screenWidthPx
        if (widthSet && width > 0) {
            val chars = FontsizeSpec.charsPerLine(sizeX10, width)
            if (chars < FontsizeSpec.MIN_CHARS_PER_LINE) {
                stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
                hasDegraded = true
                state = recompute(FontsizeSpec.DEFAULT_SIZE_X10, width)
                return
            }
        }
        state = recompute(sizeX10, width)
    }

    /** 按字号与屏宽重算快照；无屏宽时字数记 0。 */
    private fun recompute(sizeX10: Int, widthPx: Int): FontsizeState {
        val chars = if (widthPx > 0 && sizeX10 > 0) {
            FontsizeSpec.charsPerLine(sizeX10, widthPx)
        } else {
            0
        }
        return FontsizeState(
            sizeX10 = sizeX10,
            screenWidthPx = widthPx,
            charsPerLine = chars,
            ladderIndex = FontsizeSpec.ladderIndex(sizeX10),
        )
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == FontsizeStage.Failed) return
        stage = when {
            hasDegraded -> FontsizeStage.Degraded
            !widthSet -> FontsizeStage.Empty
            else -> FontsizeStage.Ready
        }
    }
}
