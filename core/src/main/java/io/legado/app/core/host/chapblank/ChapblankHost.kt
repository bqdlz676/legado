package io.legado.app.core.host.chapblank

/**
 * 章节过渡空态收口器（纯 JVM，可单测；不读系统钟、不取随机数）。
 * 时长非法 / 画布为 0 / 进度越界三种空态，各自给出文案键与建议值；空态消除后统计口径保留。
 */
class ChapblankHost {

    /** 当前帧快照（不可变，外部只读）。 */
    var frame: BlankFrame = BlankFrame(entries = emptyList(), checked = false)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.OFF
        private set

    /** 最近一次可读提示码；无则为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChapblankStats = ChapblankStats.Empty
        private set

    private var entries: List<BlankEntry> = emptyList()
    private var hadBlank: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankFrame {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.CheckDuration -> onCheckDuration(event.durationMs)
            is BlankEvent.CheckCanvas -> onCheckCanvas(event.width, event.height)
            is BlankEvent.CheckProgress -> onCheckProgress(event.progress)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onCheckDuration(durationMs: Long): BlankFrame {
        if (durationMs <= 0L) {
            upsert(BlankKind.BAD_DURATION)
            stats = stats.copy(durationBlankCount = stats.durationBlankCount + 1, blankTotal = stats.blankTotal + 1)
            lastMark = BlankMark.DURATION
            lastHint = "blank-duration"
        } else {
            clear(BlankKind.BAD_DURATION)
            lastMark = BlankMark.PLAIN
            lastHint = ""
        }
        refresh()
        return frame
    }

    private fun onCheckCanvas(width: Int, height: Int): BlankFrame {
        if (width <= 0 || height <= 0) {
            upsert(BlankKind.ZERO_CANVAS)
            stats = stats.copy(canvasBlankCount = stats.canvasBlankCount + 1, blankTotal = stats.blankTotal + 1)
            lastMark = BlankMark.CANVAS
            lastHint = "blank-canvas"
        } else {
            clear(BlankKind.ZERO_CANVAS)
            lastMark = BlankMark.PLAIN
            lastHint = ""
        }
        refresh()
        return frame
    }

    private fun onCheckProgress(progress: Int): BlankFrame {
        if (progress < 0 || progress > 1000) {
            upsert(BlankKind.OUT_OF_RANGE)
            stats = stats.copy(rangeBlankCount = stats.rangeBlankCount + 1, blankTotal = stats.blankTotal + 1)
            lastMark = BlankMark.RANGE
            lastHint = "blank-range"
        } else {
            clear(BlankKind.OUT_OF_RANGE)
            lastMark = BlankMark.PLAIN
            lastHint = ""
        }
        refresh()
        return frame
    }

    private fun onReset(): BlankFrame {
        entries = emptyList()
        hadBlank = false
        frame = BlankFrame(entries = emptyList(), checked = false)
        stage = BlankStage.Empty
        lastMark = BlankMark.OFF
        lastHint = ""
        return frame
    }

    /** 登记一类空态：同种类先去重再补登，保证清单内种类唯一。 */
    private fun upsert(kind: BlankKind) {
        entries = entries.filterNot { it.kind == kind.name } +
            BlankEntry(kind.name, kind.textKey, kind.suggested)
        hadBlank = true
    }

    /** 消除一类空态；确实清掉一条才计入 clearedCount。 */
    private fun clear(kind: BlankKind) {
        val before = entries.size
        entries = entries.filter { it.kind != kind.name }
        if (entries.size < before) {
            stats = stats.copy(clearedCount = stats.clearedCount + 1)
        }
    }

    /** 按活跃空态刷新宿主状态。 */
    private fun refresh() {
        frame = BlankFrame(entries = entries, checked = true)
        stage = when {
            entries.isNotEmpty() -> BlankStage.Empty
            hadBlank -> BlankStage.Degraded
            else -> BlankStage.Ready
        }
    }
}
