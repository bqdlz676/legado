package io.legado.app.core.host.pageblankx

/** 空态探测状态机（纯 JVM，可单测）：章节名空/页码未知/总页为零各给文案键、兜底文案与建议。 */
class PageblankxHost {

    var state: BlankState = BlankState(false, BlankKind.NONE, "", "", "", 0)
        private set
    var stage: BlankStage = BlankStage.Empty
        private set
    var reason: String = ""
        private set
    var lastMark: BlankMark = BlankMark.PLAIN
        private set
    var lastHint: String = ""
        private set
    var stats: BlankStats = BlankStats.Empty
        private set

    /** 事件入口：先累计事件总数再分发；失败态保留已有快照不回滚，便于上层留住最后可读结论。 */
    fun dispatch(event: BlankEvent): BlankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Probe -> onProbe(event.chapterName, event.currentPage, event.totalPages)
            is BlankEvent.Fail -> onFail(event.reason)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onProbe(chapterName: String, currentPage: Int, totalPages: Int): BlankState {
        if (totalPages < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "blank-invalid-total"
            reason = "blank-invalid"
            stage = BlankStage.Failed
            return state
        }
        val chapterBlank = chapterName.trim().isEmpty()
        val pageUnknown = currentPage < 0
        val totalZero = totalPages == 0
        val blankCount = listOf(chapterBlank, pageUnknown, totalZero).count { it }
        val kind = when {
            totalZero -> BlankKind.TOTAL_ZERO
            chapterBlank -> BlankKind.CHAPTER_UNTITLED
            pageUnknown -> BlankKind.PAGE_UNKNOWN
            else -> BlankKind.NONE
        }
        val copy = copyFor(kind)
        state = BlankState(blankCount > 0, kind, copy.first, copy.second, copy.third, blankCount)
        when {
            blankCount == 0 -> {
                lastMark = BlankMark.PLAIN
                lastHint = ""
                stage = BlankStage.Ready
                stats = stats.copy(resolvedCount = stats.resolvedCount + 1)
            }
            blankCount == 1 -> {
                lastMark = BlankMark.BLANK
                lastHint = "blank-single"
                stage = BlankStage.Empty
                stats = stats.copy(blankSingleCount = stats.blankSingleCount + 1)
            }
            else -> {
                lastMark = BlankMark.DEGRADED
                lastHint = "blank-multi"
                stage = BlankStage.Degraded
                stats = stats.copy(blankMultiCount = stats.blankMultiCount + 1)
            }
        }
        reason = ""
        return state
    }

    private fun onFail(reason: String): BlankState {
        stage = BlankStage.Failed
        this.reason = reason
        lastMark = BlankMark.FAILED
        lastHint = "blank-failed"
        return state
    }

    private fun onReset(): BlankState {
        state = BlankState(false, BlankKind.NONE, "", "", "", 0)
        reason = ""
        lastMark = BlankMark.PLAIN
        lastHint = ""
        stage = BlankStage.Empty
        return state
    }

    private fun copyFor(kind: BlankKind): Triple<String, String, String> = when (kind) {
        BlankKind.CHAPTER_UNTITLED -> Triple("blank.chapter.untitled", "未命名章节", "等待章节目录回填")
        BlankKind.PAGE_UNKNOWN -> Triple("blank.page.unknown", "—", "页码待排版回填")
        BlankKind.TOTAL_ZERO -> Triple("blank.total.zero", "0 / 0", "本章尚未分页")
        BlankKind.NONE -> Triple("", "", "")
    }
}
