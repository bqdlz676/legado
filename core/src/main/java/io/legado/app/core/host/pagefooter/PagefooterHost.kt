package io.legado.app.core.host.pagefooter

/** 页脚装配状态机（纯 JVM 整数算术，可单测）：页码/进度/剩余分钟按优先级取舍，锚点段截断给截断位。 */
class PagefooterHost {

    var state: FooterState = FooterState(false, emptyList(), "", emptyList(), 0)
        private set
    var stage: FooterStage = FooterStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: FooterMark = FooterMark.PLAIN
        private set
    var lastHint: String = ""
        private set
    var stats: FooterStats = FooterStats.Empty
        private set

    /** 事件入口：先累计事件总数再分发；失败态保留已有段不回滚，窄槽按优先级从锚点起取舍。 */
    fun dispatch(event: FooterEvent): FooterState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FooterEvent.Assemble -> onAssemble(
                event.currentPage,
                event.totalPages,
                event.chapterProgress,
                event.remainMinutes,
                event.screenWidth,
                event.fontSize,
            )
            is FooterEvent.Fail -> onFail(event.reason)
            FooterEvent.Reset -> onReset()
        }
    }

    private fun onAssemble(
        currentPage: Int,
        totalPages: Int,
        chapterProgress: Int,
        remainMinutes: Int,
        screenWidth: Int,
        fontSize: Int,
    ): FooterState {
        if (screenWidth < 0 || fontSize <= 0 || currentPage < 0 || totalPages < 0 ||
            chapterProgress < 0 || chapterProgress > 1000 || remainMinutes < 0
        ) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FooterMark.INVALID
            lastHint = "footer-invalid-input"
            reason = "footer-invalid"
            stage = FooterStage.Failed
            return state
        }
        if (totalPages == 0) {
            state = FooterState(false, emptyList(), "", emptyList(), 0)
            lastMark = FooterMark.EMPTY
            lastHint = "footer-total-zero"
            stage = FooterStage.Empty
            reason = ""
            return state
        }
        val avail = screenWidth / fontSize
        if (avail <= 0) {
            state = FooterState(false, emptyList(), "", emptyList(), avail)
            lastMark = FooterMark.EMPTY
            lastHint = "footer-zero-width"
            stage = FooterStage.Empty
            reason = ""
            return state
        }
        val pageLabel = "p${currentPage}/${totalPages}"
        val progressLabel = "${chapterProgress * 100 / 1000}%"
        val remainLabel = "剩${remainMinutes}分"
        val candidates = ArrayList<Candidate>()
        candidates.add(Candidate("page", pageLabel, 0))
        candidates.add(Candidate("progress", progressLabel, 1))
        candidates.add(Candidate("remain", remainLabel, 2))
        val retained = ArrayList<Retained>()
        val dropped = ArrayList<String>()
        var used = 0
        var anchorDone = false
        for (cand in candidates.sortedBy { it.priority }) {
            if (!anchorDone) {
                anchorDone = true
                if (cand.text.length > avail) {
                    retained.add(Retained(cand.role, cand.text, avail, true, cand.priority))
                    used = avail
                } else {
                    retained.add(Retained(cand.role, cand.text, cand.text.length, false, cand.priority))
                    used = cand.text.length
                }
            } else {
                if (used + 1 + cand.text.length <= avail) {
                    retained.add(Retained(cand.role, cand.text, cand.text.length, false, cand.priority))
                    used += 1 + cand.text.length
                } else {
                    dropped.add(cand.role)
                }
            }
        }
        val ordered = retained.sortedBy { it.priority }
        val segments = ordered.map { seg ->
            FooterSegment(seg.role, seg.original, seg.kept, seg.kept, seg.truncated)
        }
        val composed = ordered.joinToString(" ") { it.original.substring(0, it.kept) }
        val truncatedAny = retained.any { it.truncated }
        val droppedAny = dropped.isNotEmpty()
        state = FooterState(true, segments, composed, dropped.toList(), avail)
        stats = stats.copy(
            retainedCount = stats.retainedCount + retained.size,
            segmentCount = stats.segmentCount + segments.size,
            droppedCount = stats.droppedCount + dropped.size,
            truncatedCount = stats.truncatedCount + retained.count { it.truncated },
        )
        when {
            truncatedAny -> {
                lastMark = FooterMark.TRUNCATED
                lastHint = "footer-segment-truncated"
                stage = FooterStage.Degraded
            }
            droppedAny -> {
                lastMark = FooterMark.DROPPED
                lastHint = "footer-segment-dropped"
                stage = FooterStage.Degraded
            }
            else -> {
                lastMark = FooterMark.PLAIN
                lastHint = ""
                stage = FooterStage.Ready
            }
        }
        reason = ""
        return state
    }

    private fun onFail(reason: String): FooterState {
        stage = FooterStage.Failed
        this.reason = reason
        lastMark = FooterMark.FAILED
        lastHint = "footer-failed"
        return state
    }

    private fun onReset(): FooterState {
        state = FooterState(false, emptyList(), "", emptyList(), 0)
        reason = ""
        lastMark = FooterMark.PLAIN
        lastHint = ""
        stage = FooterStage.Empty
        return state
    }

    private data class Candidate(
        val role: String,
        val text: String,
        val priority: Int,
    )

    private data class Retained(
        val role: String,
        val original: String,
        val kept: Int,
        val truncated: Boolean,
        val priority: Int,
    )
}
