package io.legado.app.core.host.thumbblank

/**
 * 进度条空态判定状态机（纯 JVM，可单测；不读系统钟、不取随机数）。
 * 总页数为 0、轨道为 0、页码越界三种空态各带文案键与兜底建议；负参数落 Failed，不用 null 兜底。
 */
class ThumbblankHost {

    /** 当前帧快照（不可变，外部只读）。 */
    var frame: BlankFrame = BlankFrame(BlankKind.OK, "", "", 0, 0, 0)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.PLAIN
        private set

    /** 最近一次可读提示码；无则为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ThumbblankStats = ThumbblankStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankFrame {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Evaluate -> onEvaluate(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onEvaluate(e: BlankEvent.Evaluate): BlankFrame {
        val negative = e.totalPages < 0 || e.trackLength < 0
        when {
            negative -> {
                stats = stats.copy(failedCount = stats.failedCount + 1)
                lastMark = BlankMark.FAILED
                lastHint = "blank-failed"
                stage = BlankStage.Failed
                reason = "totalPages or trackLength negative"
                frame = BlankFrame(
                    kind = BlankKind.FAILED,
                    copyKey = "blank.failed",
                    suggestion = "参数异常，已中止本次渲染，请重新打开书籍",
                    totalPages = e.totalPages,
                    trackLength = e.trackLength,
                    currentPage = e.currentPage,
                )
            }
            e.totalPages == 0 -> {
                stats = stats.copy(emptyCount = stats.emptyCount + 1)
                lastMark = BlankMark.EMPTY
                lastHint = "blank-no-pages"
                stage = BlankStage.Empty
                frame = BlankFrame(
                    kind = BlankKind.NO_PAGES,
                    copyKey = "blank.no-pages",
                    suggestion = "先导入或生成本书章节列表，再展开阅读进度条",
                    totalPages = e.totalPages,
                    trackLength = e.trackLength,
                    currentPage = e.currentPage,
                )
            }
            e.trackLength == 0 -> {
                stats = stats.copy(emptyCount = stats.emptyCount + 1)
                lastMark = BlankMark.EMPTY
                lastHint = "blank-no-track"
                stage = BlankStage.Empty
                frame = BlankFrame(
                    kind = BlankKind.NO_TRACK,
                    copyKey = "blank.no-track",
                    suggestion = "等待版面测量完成，轨道长度就绪后再渲染滑块",
                    totalPages = e.totalPages,
                    trackLength = e.trackLength,
                    currentPage = e.currentPage,
                )
            }
            e.currentPage < 1 || e.currentPage > e.totalPages -> {
                stats = stats.copy(outOfRangeCount = stats.outOfRangeCount + 1)
                lastMark = BlankMark.OUT
                lastHint = "blank-page-out-of-range"
                stage = BlankStage.Degraded
                frame = BlankFrame(
                    kind = BlankKind.OUT_OF_RANGE,
                    copyKey = "blank.page-out-of-range",
                    suggestion = "回到首页或重新打开书籍，越界页码已被兜住",
                    totalPages = e.totalPages,
                    trackLength = e.trackLength,
                    currentPage = e.currentPage,
                )
            }
            else -> {
                stats = stats.copy(readyCount = stats.readyCount + 1)
                lastMark = BlankMark.PLAIN
                lastHint = ""
                stage = BlankStage.Ready
                frame = BlankFrame(
                    kind = BlankKind.OK,
                    copyKey = "slider.normal",
                    suggestion = "",
                    totalPages = e.totalPages,
                    trackLength = e.trackLength,
                    currentPage = e.currentPage,
                )
            }
        }
        return frame
    }

    private fun onReset(): BlankFrame {
        frame = BlankFrame(BlankKind.OK, "", "", 0, 0, 0)
        stage = BlankStage.Empty
        reason = ""
        lastMark = BlankMark.PLAIN
        lastHint = ""
        return frame
    }
}
