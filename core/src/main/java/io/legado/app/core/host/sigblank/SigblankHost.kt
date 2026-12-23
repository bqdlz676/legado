package io.legado.app.core.host.sigblank

/**
 * 折标空态状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：帖号、每帖页数 ≥0 合法，负值落 Failed；帖号为零落 SIG_ZERO；
 * 每帖页数为零落 PAGES_ZERO；页高 ≤0 落 HEIGHT_ILLEGAL；
 * 三类空态均拦截排版；合法但页高偏矮（小于 20）落 Degraded 提示留边距。
 * 归类优先级：帖号 → 页数 → 页高，命中即收口，不叠加。
 */
class SigblankHost {

    /** 当前判定结果（不可变，外部只读）。 */
    var state: BlankResult = BlankResult(
        sigNo = 0,
        pagesPerSig = 0,
        pageHeight = 0,
        kind = BlankKind.NONE,
        copyKey = "",
        advice = "",
        blocked = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: SigBlankStage = SigBlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SigBlankMark = SigBlankMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SigblankStats = SigblankStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: SigBlankEvent): BlankResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SigBlankEvent.Inspect -> onInspect(event)
            SigBlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: SigBlankEvent.Inspect): BlankResult {
        if (e.sigNo < 0 || e.pagesPerSig < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = SigBlankMark.INVALID
            lastHint = "sig-blank-invalid"
            reasonCode = CODE_INVALID_INPUT
            stage = SigBlankStage.Failed
            return state
        }
        if (e.sigNo == 0) {
            state = BlankResult(
                sigNo = e.sigNo,
                pagesPerSig = e.pagesPerSig,
                pageHeight = e.pageHeight,
                kind = BlankKind.SIG_ZERO,
                copyKey = "sig-blank-sig-zero",
                advice = "请补录帖号后再排折标",
                blocked = true,
            )
            configured = true
            reasonCode = 0
            stats = stats.copy(
                blankCount = stats.blankCount + 1,
                sigZeroCount = stats.sigZeroCount + 1,
            )
            lastMark = SigBlankMark.SIG_ZERO
            lastHint = state.copyKey
            stage = SigBlankStage.Empty
            return state
        }
        if (e.pagesPerSig == 0) {
            state = BlankResult(
                sigNo = e.sigNo,
                pagesPerSig = e.pagesPerSig,
                pageHeight = e.pageHeight,
                kind = BlankKind.PAGES_ZERO,
                copyKey = "sig-blank-pages-zero",
                advice = "请设定每帖页数后再排折标",
                blocked = true,
            )
            configured = true
            reasonCode = 0
            stats = stats.copy(
                blankCount = stats.blankCount + 1,
                pagesZeroCount = stats.pagesZeroCount + 1,
            )
            lastMark = SigBlankMark.PAGES_ZERO
            lastHint = state.copyKey
            stage = SigBlankStage.Empty
            return state
        }
        if (e.pageHeight <= 0) {
            state = BlankResult(
                sigNo = e.sigNo,
                pagesPerSig = e.pagesPerSig,
                pageHeight = e.pageHeight,
                kind = BlankKind.HEIGHT_ILLEGAL,
                copyKey = "sig-blank-height-illegal",
                advice = "页高须为正整数，请复核版面尺寸",
                blocked = true,
            )
            configured = true
            reasonCode = 0
            stats = stats.copy(
                blankCount = stats.blankCount + 1,
                heightBadCount = stats.heightBadCount + 1,
            )
            lastMark = SigBlankMark.HEIGHT_ILLEGAL
            lastHint = state.copyKey
            stage = SigBlankStage.Empty
            return state
        }
        val short = e.pageHeight < MIN_HEIGHT
        val copyKey = if (short) "sig-blank-short-height" else ""
        val advice = if (short) "页高偏小，建议留足上下边距" else ""
        state = BlankResult(
            sigNo = e.sigNo,
            pagesPerSig = e.pagesPerSig,
            pageHeight = e.pageHeight,
            kind = BlankKind.NONE,
            copyKey = copyKey,
            advice = advice,
            blocked = false,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(inspectTotal = stats.inspectTotal + 1)
        lastMark = if (short) SigBlankMark.SHORT else SigBlankMark.READY
        lastHint = copyKey
        refreshStage(short)
        return state
    }

    private fun onReset(): BlankResult {
        state = BlankResult(
            sigNo = 0,
            pagesPerSig = 0,
            pageHeight = 0,
            kind = BlankKind.NONE,
            copyKey = "",
            advice = "",
            blocked = false,
        )
        configured = false
        stage = SigBlankStage.Empty
        reasonCode = 0
        lastMark = SigBlankMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(short: Boolean) {
        if (stage == SigBlankStage.Failed) return
        stage = when {
            !configured -> SigBlankStage.Empty
            short -> SigBlankStage.Degraded
            else -> SigBlankStage.Ready
        }
    }

    companion object {
        /** 偏矮阈值：页高小于该值提示留边距。 */
        const val MIN_HEIGHT = 20

        const val CODE_INVALID_INPUT = 1
    }
}
