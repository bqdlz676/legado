package io.legado.app.core.host.sigalign

/**
 * 折标对位状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：折标位、页高、字高 ≥0 合法，负值落 Failed；页高为 0 落 Empty；
 * 字高为 0 在整除之前落 Failed 防除零；距下切口 = 页高 − 折标位；
 * 距下切口 < 字高一半判压字；建议位 = 页高 −（半字高 + 安全边距），夹在 [0, 页高]。
 */
class SigalignHost {

    /** 当前对位结果（不可变，外部只读）。 */
    var state: AlignResult = AlignResult(
        markPos = 0,
        pageHeight = 0,
        glyphHeight = 0,
        distanceToCut = 0,
        glyphHalf = 0,
        pressGlyph = false,
        suggestedPos = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: SigAlignStage = SigAlignStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SigAlignMark = SigAlignMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SigalignStats = SigalignStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: SigAlignEvent): AlignResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SigAlignEvent.Align -> onAlign(event)
            SigAlignEvent.Reset -> onReset()
        }
    }

    private fun onAlign(e: SigAlignEvent.Align): AlignResult {
        if (e.markPos < 0 || e.pageHeight < 0 || e.glyphHeight < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = SigAlignMark.INVALID
            lastHint = "sig-align-invalid"
            reasonCode = CODE_INVALID_INPUT
            stage = SigAlignStage.Failed
            return state
        }
        if (e.pageHeight == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = SigAlignMark.HEIGHT_ZERO
            lastHint = "sig-align-height-zero"
            reasonCode = 0
            state = AlignResult(
                markPos = e.markPos,
                pageHeight = 0,
                glyphHeight = e.glyphHeight,
                distanceToCut = 0,
                glyphHalf = 0,
                pressGlyph = false,
                suggestedPos = 0,
            )
            configured = true
            stage = SigAlignStage.Empty
            return state
        }
        if (e.glyphHeight == 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = SigAlignMark.GLYPH_ZERO
            lastHint = "sig-align-glyph-zero"
            reasonCode = CODE_GLYPH_ZERO
            stage = SigAlignStage.Failed
            return state
        }
        val distanceToCut = e.pageHeight - e.markPos
        val glyphHalf = e.glyphHeight / 2
        val pressGlyph = distanceToCut < glyphHalf
        val rawSuggested = e.pageHeight - (glyphHalf + MARGIN)
        val suggestedPos = when {
            rawSuggested < 0 -> 0
            rawSuggested > e.pageHeight -> e.pageHeight
            else -> rawSuggested
        }
        state = AlignResult(
            markPos = e.markPos,
            pageHeight = e.pageHeight,
            glyphHeight = e.glyphHeight,
            distanceToCut = distanceToCut,
            glyphHalf = glyphHalf,
            pressGlyph = pressGlyph,
            suggestedPos = suggestedPos,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            pressCount = stats.pressCount + if (pressGlyph) 1 else 0,
            alignTotal = stats.alignTotal + 1,
            glyphTotal = stats.glyphTotal + e.glyphHeight,
        )
        lastMark = if (pressGlyph) SigAlignMark.PRESS else SigAlignMark.READY
        lastHint = if (pressGlyph) "sig-align-press" else ""
        refreshStage(pressGlyph)
        return state
    }

    private fun onReset(): AlignResult {
        state = AlignResult(
            markPos = 0,
            pageHeight = 0,
            glyphHeight = 0,
            distanceToCut = 0,
            glyphHalf = 0,
            pressGlyph = false,
            suggestedPos = 0,
        )
        configured = false
        stage = SigAlignStage.Empty
        reasonCode = 0
        lastMark = SigAlignMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(press: Boolean) {
        if (stage == SigAlignStage.Failed) return
        stage = when {
            !configured -> SigAlignStage.Empty
            press -> SigAlignStage.Degraded
            else -> SigAlignStage.Ready
        }
    }

    companion object {
        /** 建议位安全边距：半字高之外再留出的单位数。 */
        const val MARGIN = 8

        const val CODE_INVALID_INPUT = 1
        const val CODE_GLYPH_ZERO = 2
    }
}
