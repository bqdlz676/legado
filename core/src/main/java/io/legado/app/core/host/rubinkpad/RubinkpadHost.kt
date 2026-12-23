package io.legado.app.core.host.rubinkpad

/**
 * 拓包排布测算状态机（纯 JVM；事件进结论出）。
 * 判据：① 直径/步长/行宽/行数非法判 Failed（步长为零先判零防除零）② 行宽或行数为零判 Empty
 * ③ 步长小于直径判 Overlap 压叠 ④ 步长大于直径判 Gap 露白 ⑤ 每行拍数 = ceil(行宽/步长)，总拍数 = 每行拍数 x 行数
 * ⑥ Ready/Degraded/Empty/Failed 四态封闭。
 */
class RubinkpadHost {

    var state: PadResult = PadResult(0, 0, 0, 0, false, false, PadKind.Even, "", "", 0L)
        private set
    var stage: RubinkpadStage = RubinkpadStage.Ready
        private set
    var reason: String = ""
        private set
    var lastMark: PadMark = PadMark.OK
        private set
    var stats: RubinkpadStats = RubinkpadStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RubinkpadEvent): PadResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RubinkpadEvent.Assess -> onAssess(
                event.padDiameter,
                event.stepLength,
                event.rowWidth,
                event.lineCount,
                event.nowMs,
            )
            is RubinkpadEvent.Reset -> onReset()
        }
    }

    private fun onAssess(
        padDiameter: Int,
        stepLength: Int,
        rowWidth: Int,
        lineCount: Int,
        nowMs: Long,
    ): PadResult {
        if (stage == RubinkpadStage.Failed) return reject()
        if (padDiameter <= 0 || stepLength < 0 || stepLength == 0 || rowWidth < 0 || lineCount < 0) {
            fail("排布参数非法：diameter=$padDiameter step=$stepLength rowWidth=$rowWidth lineCount=$lineCount")
            return publish(nowMs)
        }
        if (rowWidth == 0 || lineCount == 0) {
            publishEmpty(padDiameter, stepLength, nowMs)
            return state
        }
        val tapsPerRow = if (stepLength == 0) 0 else (rowWidth + stepLength - 1) / stepLength
        val totalTaps = tapsPerRow * lineCount
        val isOverlap = stepLength < padDiameter
        val isGap = stepLength > padDiameter
        when {
            isOverlap -> publishOverlap(padDiameter, stepLength, tapsPerRow, totalTaps, nowMs)
            isGap -> publishGap(padDiameter, stepLength, tapsPerRow, totalTaps, nowMs)
            else -> publishEven(padDiameter, stepLength, tapsPerRow, totalTaps, nowMs)
        }
        return state
    }

    private fun publishEven(
        padDiameter: Int,
        stepLength: Int,
        tapsPerRow: Int,
        totalTaps: Int,
        nowMs: Long,
    ) {
        state = PadResult(
            padDiameter,
            stepLength,
            tapsPerRow,
            totalTaps,
            false,
            false,
            PadKind.Even,
            "",
            "步长与直径相切，排布均匀，可逐行拍拓",
            nowMs,
        )
        lastMark = PadMark.OK
        stage = RubinkpadStage.Ready
        stats = stats.copy(readyCount = stats.readyCount + 1)
    }

    private fun publishOverlap(
        padDiameter: Int,
        stepLength: Int,
        tapsPerRow: Int,
        totalTaps: Int,
        nowMs: Long,
    ) {
        state = PadResult(
            padDiameter,
            stepLength,
            tapsPerRow,
            totalTaps,
            true,
            false,
            PadKind.Overlap,
            "inkpad.degraded.overlap",
            "步长小于直径：建议加大步长或减小拓包，避免墨色堆叠",
            nowMs,
        )
        lastMark = PadMark.OVERLAP
        stage = RubinkpadStage.Degraded
        stats = stats.copy(degradedCount = stats.degradedCount + 1)
    }

    private fun publishGap(
        padDiameter: Int,
        stepLength: Int,
        tapsPerRow: Int,
        totalTaps: Int,
        nowMs: Long,
    ) {
        state = PadResult(
            padDiameter,
            stepLength,
            tapsPerRow,
            totalTaps,
            false,
            true,
            PadKind.Gap,
            "inkpad.degraded.gap",
            "步长大于直径：建议缩小步长或加大拓包，避免碑面露白",
            nowMs,
        )
        lastMark = PadMark.GAP
        stage = RubinkpadStage.Degraded
        stats = stats.copy(degradedCount = stats.degradedCount + 1)
    }

    private fun publishEmpty(padDiameter: Int, stepLength: Int, nowMs: Long) {
        state = PadResult(
            padDiameter,
            stepLength,
            0,
            0,
            false,
            false,
            PadKind.LineEmpty,
            "inkpad.empty.no_line",
            "无行可拍：请先确认碑面行宽与行数有效",
            nowMs,
        )
        lastMark = PadMark.LINE_EMPTY
        stage = RubinkpadStage.Empty
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
    }

    private fun onReset(): PadResult {
        reason = ""
        stage = RubinkpadStage.Ready
        lastMark = PadMark.OK
        state = PadResult(0, 0, 0, 0, false, false, PadKind.Even, "", "", 0L)
        return publish(0L)
    }

    private fun reject(): PadResult {
        lastMark = PadMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = RubinkpadStage.Failed
        lastMark = PadMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): PadResult {
        state = state.copy(nowMs = nowMs)
        return state
    }
}
