package io.legado.app.core.host.cutlabel

/**
 * 标签容字状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：档宽、字高、请求字数 ≥0 合法，负值落 Failed；档宽为 0 或字高为 0 落 Empty；
 * 容量 = 档宽 / 字高（字高先判非零）；请求字数 > 容量判截断并落 Degraded；
 * 截断时建议字号 = 档宽 / 请求字数，下限 MIN_FONT、不超过原字高；未截断建议字号保持原值。
 */
class CutlabelHost {

    /** 当前标签结果（不可变，外部只读）。 */
    var state: LabelSlot = LabelSlot(
        tierWidth = 0,
        fontHeight = 0,
        capacity = 0,
        requested = 0,
        truncated = false,
        suggestedFontHeight = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: LabelStage = LabelStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LabelMark = LabelMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CutlabelStats = CutlabelStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: LabelEvent): LabelSlot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LabelEvent.Fit -> onFit(event)
            LabelEvent.Reset -> onReset()
        }
    }

    private fun onFit(e: LabelEvent.Fit): LabelSlot {
        if (e.tierWidth < 0 || e.fontHeight < 0 || e.requested < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = LabelMark.INVALID
            lastHint = "invalid-label-input"
            reasonCode = CODE_INVALID_INPUT
            stage = LabelStage.Failed
            return state
        }
        if (e.tierWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = LabelMark.WIDTH_ZERO
            lastHint = "label-width-zero"
            reasonCode = 0
            state = LabelSlot(
                tierWidth = 0,
                fontHeight = e.fontHeight,
                capacity = 0,
                requested = e.requested,
                truncated = false,
                suggestedFontHeight = e.fontHeight,
            )
            configured = true
            stage = LabelStage.Empty
            return state
        }
        if (e.fontHeight == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = LabelMark.HEIGHT_ZERO
            lastHint = "label-font-zero"
            reasonCode = 0
            state = LabelSlot(
                tierWidth = e.tierWidth,
                fontHeight = 0,
                capacity = 0,
                requested = e.requested,
                truncated = false,
                suggestedFontHeight = 0,
            )
            configured = true
            stage = LabelStage.Empty
            return state
        }
        val capacity = e.tierWidth / e.fontHeight
        val truncated = e.requested > capacity
        val suggested = suggestHeight(e.tierWidth, e.fontHeight, e.requested, truncated)
        state = LabelSlot(
            tierWidth = e.tierWidth,
            fontHeight = e.fontHeight,
            capacity = capacity,
            requested = e.requested,
            truncated = truncated,
            suggestedFontHeight = suggested,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            truncatedCount = stats.truncatedCount + if (truncated) 1 else 0,
            fitCount = stats.fitCount + if (truncated) 0 else 1,
            capacityTotal = stats.capacityTotal + capacity,
        )
        lastMark = if (truncated) LabelMark.TRUNCATED else LabelMark.READY
        lastHint = if (truncated) "label-truncated" else ""
        refreshStage(truncated)
        return state
    }

    /** 截断才缩字号；请求字数为 0 无需缩；缩后夹在 [MIN_FONT, 原字高] 之间。 */
    private fun suggestHeight(width: Int, fontHeight: Int, requested: Int, truncated: Boolean): Int {
        if (!truncated || requested == 0) return fontHeight
        val raw = width / requested
        val floor = if (raw < MIN_FONT) MIN_FONT else raw
        return if (floor > fontHeight) fontHeight else floor
    }

    private fun onReset(): LabelSlot {
        state = LabelSlot(
            tierWidth = 0,
            fontHeight = 0,
            capacity = 0,
            requested = 0,
            truncated = false,
            suggestedFontHeight = 0,
        )
        configured = false
        stage = LabelStage.Empty
        reasonCode = 0
        lastMark = LabelMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(truncated: Boolean) {
        if (stage == LabelStage.Failed) return
        stage = when {
            !configured -> LabelStage.Empty
            truncated -> LabelStage.Degraded
            else -> LabelStage.Ready
        }
    }

    companion object {
        /** 建议字号下限：再小也保证可读。 */
        const val MIN_FONT = 8
        const val CODE_INVALID_INPUT = 1
    }
}
