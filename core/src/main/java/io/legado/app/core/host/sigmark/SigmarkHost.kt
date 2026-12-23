package io.legado.app.core.host.sigmark

/**
 * 折标档位状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：帖号、每帖页数 ≥0 合法，负值落 Failed；帖号为 0 或页数为 0 落 Empty；
 * 折标位按 16 页阶梯取整档；帖号 >32 记需重标并落 Degraded；
 * 除法除数恒为常量 16，入参为零的空态在除法之前收口。
 */
class SigmarkHost {

    /** 当前折标结果（不可变，外部只读）。 */
    var state: MarkResult = MarkResult(
        sigNo = 0,
        pagesPerSig = 0,
        pagesBefore = 0,
        markSlot = 0,
        tier = MarkTier(step = 0, lower = 0, upper = 0, name = ""),
        remarkNeeded = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: SigMarkStage = SigMarkStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SigMarkMark = SigMarkMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SigmarkStats = SigmarkStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: SigMarkEvent): MarkResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SigMarkEvent.Layout -> onLayout(event)
            SigMarkEvent.Reset -> onReset()
        }
    }

    private fun onLayout(e: SigMarkEvent.Layout): MarkResult {
        if (e.sigNo < 0 || e.pagesPerSig < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = SigMarkMark.INVALID
            lastHint = "sig-mark-invalid"
            reasonCode = CODE_INVALID_INPUT
            stage = SigMarkStage.Failed
            return state
        }
        if (e.sigNo == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = SigMarkMark.SIG_ZERO
            lastHint = "sig-mark-sig-zero"
            reasonCode = 0
            state = MarkResult(
                sigNo = 0,
                pagesPerSig = e.pagesPerSig,
                pagesBefore = 0,
                markSlot = 0,
                tier = MarkTier(step = 0, lower = 0, upper = 0, name = ""),
                remarkNeeded = false,
            )
            configured = true
            stage = SigMarkStage.Empty
            return state
        }
        if (e.pagesPerSig == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = SigMarkMark.PAGES_ZERO
            lastHint = "sig-mark-pages-zero"
            reasonCode = 0
            state = MarkResult(
                sigNo = e.sigNo,
                pagesPerSig = 0,
                pagesBefore = 0,
                markSlot = 0,
                tier = MarkTier(step = 0, lower = 0, upper = 0, name = ""),
                remarkNeeded = false,
            )
            configured = true
            stage = SigMarkStage.Empty
            return state
        }
        val pagesBefore = (e.sigNo - 1) * e.pagesPerSig
        val markSlot = pagesBefore / LADDER + 1
        val ladderStep = (e.pagesPerSig - 1) / LADDER + 1
        val lower = (ladderStep - 1) * LADDER + 1
        val upper = ladderStep * LADDER
        val tierName = "${ladderStep}×16页档"
        val tier = MarkTier(step = ladderStep, lower = lower, upper = upper, name = tierName)
        val remarkNeeded = e.sigNo > REMARK_LIMIT
        state = MarkResult(
            sigNo = e.sigNo,
            pagesPerSig = e.pagesPerSig,
            pagesBefore = pagesBefore,
            markSlot = markSlot,
            tier = tier,
            remarkNeeded = remarkNeeded,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            remarkCount = stats.remarkCount + if (remarkNeeded) 1 else 0,
            sigTotal = stats.sigTotal + 1,
            pageTotal = stats.pageTotal + e.pagesPerSig,
        )
        lastMark = if (remarkNeeded) SigMarkMark.REMARK else SigMarkMark.READY
        lastHint = if (remarkNeeded) "sig-mark-remark" else ""
        refreshStage(remarkNeeded)
        return state
    }

    private fun onReset(): MarkResult {
        state = MarkResult(
            sigNo = 0,
            pagesPerSig = 0,
            pagesBefore = 0,
            markSlot = 0,
            tier = MarkTier(step = 0, lower = 0, upper = 0, name = ""),
            remarkNeeded = false,
        )
        configured = false
        stage = SigMarkStage.Empty
        reasonCode = 0
        lastMark = SigMarkMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(remark: Boolean) {
        if (stage == SigMarkStage.Failed) return
        stage = when {
            !configured -> SigMarkStage.Empty
            remark -> SigMarkStage.Degraded
            else -> SigMarkStage.Ready
        }
    }

    companion object {
        /** 阶梯档宽：每 16 页一档。 */
        const val LADDER = 16

        /** 重标上限：帖号大于该值需重标。 */
        const val REMARK_LIMIT = 32

        const val CODE_INVALID_INPUT = 1
    }
}
