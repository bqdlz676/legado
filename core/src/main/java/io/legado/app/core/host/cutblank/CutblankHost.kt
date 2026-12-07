package io.legado.app.core.host.cutblank

/**
 * 空态诊断状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：页数、档数、档宽 ≥0 合法，负值落 Failed；优先级 页数为零 → 档数为零 → 档宽为零；
 * 档宽大于 0 但小于 MIN_WIDTH 落 Degraded（偏窄）；其余落 Ready；
 * 每种空态各出稳定文案键与建议键，壳层只做翻译。
 */
class CutblankHost {

    /** 当前诊断报告（不可变，外部只读）。 */
    var state: BlankReport = BlankReport(
        pages = 0,
        tiers = 0,
        width = 0,
        reason = BlankReason.NONE,
        reasonKey = "blank-empty",
        adviceKey = "",
        nowMs = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.READY
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CutblankStats = CutblankStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankReport {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankReport {
        if (e.pages < 0 || e.tiers < 0 || e.width < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            reasonCode = CODE_INVALID_INPUT
            state = BlankReport(
                pages = e.pages,
                tiers = e.tiers,
                width = e.width,
                reason = BlankReason.NONE,
                reasonKey = "blank-invalid",
                adviceKey = "check-input",
                nowMs = e.nowMs,
            )
            configured = true
            stage = BlankStage.Failed
            return state
        }
        if (e.pages == 0) {
            stats = stats.copy(noPagesCount = stats.noPagesCount + 1)
            lastMark = BlankMark.NO_PAGES
            reasonCode = 0
            state = BlankReport(
                pages = 0,
                tiers = e.tiers,
                width = e.width,
                reason = BlankReason.NO_PAGES,
                reasonKey = "blank-no-pages",
                adviceKey = "add-book-first",
                nowMs = e.nowMs,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.tiers == 0) {
            stats = stats.copy(noTiersCount = stats.noTiersCount + 1)
            lastMark = BlankMark.NO_TIERS
            reasonCode = 0
            state = BlankReport(
                pages = e.pages,
                tiers = 0,
                width = e.width,
                reason = BlankReason.NO_TIERS,
                reasonKey = "blank-no-tiers",
                adviceKey = "split-chapters",
                nowMs = e.nowMs,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.width == 0) {
            stats = stats.copy(badWidthCount = stats.badWidthCount + 1)
            lastMark = BlankMark.BAD_WIDTH
            reasonCode = 0
            state = BlankReport(
                pages = e.pages,
                tiers = e.tiers,
                width = 0,
                reason = BlankReason.BAD_WIDTH,
                reasonKey = "blank-bad-width",
                adviceKey = "check-margin",
                nowMs = e.nowMs,
            )
            configured = true
            stage = BlankStage.Empty
            return state
        }
        if (e.width < MIN_WIDTH) {
            stats = stats.copy(narrowCount = stats.narrowCount + 1)
            lastMark = BlankMark.NARROW
            reasonCode = 0
            state = BlankReport(
                pages = e.pages,
                tiers = e.tiers,
                width = e.width,
                reason = BlankReason.NONE,
                reasonKey = "blank-narrow-width",
                adviceKey = "widen-margin",
                nowMs = e.nowMs,
            )
            configured = true
            stage = BlankStage.Degraded
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BlankMark.READY
        reasonCode = 0
        state = BlankReport(
            pages = e.pages,
            tiers = e.tiers,
            width = e.width,
            reason = BlankReason.NONE,
            reasonKey = "blank-ready",
            adviceKey = "none",
            nowMs = e.nowMs,
        )
        configured = true
        stage = BlankStage.Ready
        return state
    }

    private fun onReset(): BlankReport {
        state = BlankReport(
            pages = 0,
            tiers = 0,
            width = 0,
            reason = BlankReason.NONE,
            reasonKey = "blank-empty",
            adviceKey = "",
            nowMs = 0,
        )
        configured = false
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.READY
        return state
    }

    companion object {
        /** 档宽下限：小于该值判偏窄。 */
        const val MIN_WIDTH = 8
        const val CODE_INVALID_INPUT = 1
    }
}
