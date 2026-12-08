package io.legado.app.core.host.pageheader

/** 页眉装配状态机（纯 JVM 整数算术，可单测）：书名/章节名/章节序按槽位取舍，锚点段截断给截断位。 */
class PageheaderHost {

    var state: HeaderState = HeaderState(false, emptyList(), "", emptyList(), 0)
        private set
    var stage: HeaderStage = HeaderStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: HeaderMark = HeaderMark.PLAIN
        private set
    var lastHint: String = ""
        private set
    var stats: HeaderStats = HeaderStats.Empty
        private set

    /** 事件入口：先累计事件总数再分发；失败态保留已有段不回滚，窄槽按优先级从章节锚点起取舍。 */
    fun dispatch(event: HeaderEvent): HeaderState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is HeaderEvent.Assemble -> onAssemble(
                event.bookName,
                event.chapterName,
                event.chapterOrder,
                event.screenWidth,
                event.fontSize,
            )
            is HeaderEvent.Fail -> onFail(event.reason)
            HeaderEvent.Reset -> onReset()
        }
    }

    private fun onAssemble(
        bookName: String,
        chapterName: String,
        chapterOrder: Int,
        screenWidth: Int,
        fontSize: Int,
    ): HeaderState {
        if (screenWidth < 0 || fontSize <= 0 || chapterOrder < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = HeaderMark.INVALID
            lastHint = "header-invalid-input"
            reason = "header-invalid"
            stage = HeaderStage.Failed
            return state
        }
        val avail = screenWidth / fontSize
        if (avail <= 0) {
            state = HeaderState(false, emptyList(), "", emptyList(), avail)
            lastMark = HeaderMark.EMPTY
            lastHint = "header-zero-width"
            stage = HeaderStage.Empty
            reason = ""
            return state
        }
        val book = bookName.trim()
        val chapter = chapterName.trim()
        val order = if (chapterOrder >= 1) "第${chapterOrder}章" else ""
        val candidates = ArrayList<Candidate>()
        if (chapter.isNotEmpty()) candidates.add(Candidate("chapter", chapter, 0))
        if (book.isNotEmpty()) candidates.add(Candidate("book", book, 1))
        if (order.isNotEmpty()) candidates.add(Candidate("order", order, 2))
        if (candidates.isEmpty()) {
            state = HeaderState(false, emptyList(), "", emptyList(), avail)
            lastMark = HeaderMark.EMPTY
            lastHint = "header-all-empty"
            stage = HeaderStage.Empty
            reason = ""
            return state
        }
        val prioritySorted = candidates.sortedBy { it.priority }
        val retained = ArrayList<Retained>()
        val dropped = ArrayList<String>()
        var used = 0
        var anchorDone = false
        for (cand in prioritySorted) {
            if (!anchorDone) {
                anchorDone = true
                if (cand.text.length > avail) {
                    retained.add(Retained(cand.role, cand.text, avail, true))
                    used = avail
                } else {
                    retained.add(Retained(cand.role, cand.text, cand.text.length, false))
                    used = cand.text.length
                }
            } else {
                if (used + 1 + cand.text.length <= avail) {
                    retained.add(Retained(cand.role, cand.text, cand.text.length, false))
                    used += 1 + cand.text.length
                } else {
                    dropped.add(cand.role)
                }
            }
        }
        val ordered = retained.sortedBy { displayRank(it.role) }
        val segments = ordered.map { seg ->
            HeaderSegment(seg.role, seg.original, seg.kept, seg.kept, seg.truncated)
        }
        val composed = ordered.joinToString(" ") { it.original.substring(0, it.kept) }
        val truncatedAny = retained.any { it.truncated }
        val droppedAny = dropped.isNotEmpty()
        state = HeaderState(true, segments, composed, dropped.toList(), avail)
        stats = stats.copy(
            retainedCount = stats.retainedCount + retained.size,
            segmentCount = stats.segmentCount + segments.size,
            droppedCount = stats.droppedCount + dropped.size,
            truncatedCount = stats.truncatedCount + retained.count { it.truncated },
        )
        when {
            truncatedAny -> {
                lastMark = HeaderMark.TRUNCATED
                lastHint = "header-segment-truncated"
                stage = HeaderStage.Degraded
            }
            droppedAny -> {
                lastMark = HeaderMark.DROPPED
                lastHint = "header-segment-dropped"
                stage = HeaderStage.Degraded
            }
            else -> {
                lastMark = HeaderMark.PLAIN
                lastHint = ""
                stage = HeaderStage.Ready
            }
        }
        reason = ""
        return state
    }

    private fun onFail(reason: String): HeaderState {
        stage = HeaderStage.Failed
        this.reason = reason
        lastMark = HeaderMark.FAILED
        lastHint = "header-failed"
        return state
    }

    private fun onReset(): HeaderState {
        state = HeaderState(false, emptyList(), "", emptyList(), 0)
        reason = ""
        lastMark = HeaderMark.PLAIN
        lastHint = ""
        stage = HeaderStage.Empty
        return state
    }

    private fun displayRank(role: String): Int = when (role) {
        "book" -> 0
        "chapter" -> 1
        else -> 2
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
    )
}
