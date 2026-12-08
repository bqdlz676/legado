package io.legado.app.core.host.rubspread

/**
 * 碑帖覆纸测算状态机（纯 JVM；事件进结论出）。
 * 判据：① 尺寸为负或行高非正判 Failed ② 碑面为零判 Empty ③ 纸幅双轴均盖住判 Ready
 * ④ 任一轴缺边判 Degraded 并给出换纸建议 ⑤ 覆盖行数 = 碑面高 / 行高（除法先判零）
 * ⑥ Ready/Degraded/Empty/Failed 四态封闭。
 */
class RubspreadHost {

    var state: SpreadResult = SpreadResult(0, 0, 0, 0, 0, false, SpreadKind.Covered, "", "", 0L)
        private set
    var stage: RubspreadStage = RubspreadStage.Ready
        private set
    var reason: String = ""
        private set
    var lastMark: SpreadMark = SpreadMark.OK
        private set
    var stats: RubspreadStats = RubspreadStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RubspreadEvent): SpreadResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RubspreadEvent.Assess -> onAssess(
                event.paperWidth,
                event.paperHeight,
                event.stoneWidth,
                event.stoneHeight,
                event.lineHeight,
                event.nowMs,
            )
            is RubspreadEvent.Reset -> onReset()
        }
    }

    private fun onAssess(
        paperWidth: Int,
        paperHeight: Int,
        stoneWidth: Int,
        stoneHeight: Int,
        lineHeight: Int,
        nowMs: Long,
    ): SpreadResult {
        if (stage == RubspreadStage.Failed) return reject()
        if (paperWidth < 0 || paperHeight < 0 || stoneWidth < 0 || stoneHeight < 0 || lineHeight <= 0) {
            fail("尺寸非法：paper=$paperWidth x $paperHeight stone=$stoneWidth x $stoneHeight lineHeight=$lineHeight")
            return publish(nowMs)
        }
        if (stoneWidth == 0 || stoneHeight == 0) {
            publishEmpty(nowMs)
            return state
        }
        val gapWidth = maxOf(0, stoneWidth - paperWidth)
        val gapHeight = maxOf(0, stoneHeight - paperHeight)
        val spareWidth = maxOf(0, paperWidth - stoneWidth)
        val spareHeight = maxOf(0, paperHeight - stoneHeight)
        val coveredLines = if (lineHeight == 0) 0 else stoneHeight / lineHeight
        when {
            gapWidth == 0 && gapHeight == 0 -> publishReady(gapWidth, gapHeight, spareWidth, spareHeight, coveredLines, nowMs)
            else -> publishPartial(gapWidth, gapHeight, spareWidth, spareHeight, coveredLines, nowMs)
        }
        return state
    }

    private fun publishReady(
        gapWidth: Int,
        gapHeight: Int,
        spareWidth: Int,
        spareHeight: Int,
        coveredLines: Int,
        nowMs: Long,
    ) {
        state = SpreadResult(
            coveredLines,
            gapWidth,
            gapHeight,
            spareWidth,
            spareHeight,
            false,
            SpreadKind.Covered,
            "",
            "纸幅全幅盖住碑面，可上纸拓印",
            nowMs,
        )
        lastMark = SpreadMark.OK
        stage = RubspreadStage.Ready
        stats = stats.copy(readyCount = stats.readyCount + 1)
    }

    private fun publishPartial(
        gapWidth: Int,
        gapHeight: Int,
        spareWidth: Int,
        spareHeight: Int,
        coveredLines: Int,
        nowMs: Long,
    ) {
        state = SpreadResult(
            coveredLines,
            gapWidth,
            gapHeight,
            spareWidth,
            spareHeight,
            true,
            SpreadKind.Partial,
            "spread.degraded.paper_short",
            "纸幅不足：建议换更大纸幅，或分纸接拓补齐缺边",
            nowMs,
        )
        lastMark = SpreadMark.PARTIAL
        stage = RubspreadStage.Degraded
        stats = stats.copy(degradedCount = stats.degradedCount + 1)
    }

    private fun publishEmpty(nowMs: Long) {
        state = SpreadResult(
            0,
            0,
            0,
            0,
            0,
            false,
            SpreadKind.StoneEmpty,
            "spread.empty.stone_zero",
            "碑面尺寸为零：请先确认碑面宽高有效后再上纸",
            nowMs,
        )
        lastMark = SpreadMark.STONE_EMPTY
        stage = RubspreadStage.Empty
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
    }

    private fun onReset(): SpreadResult {
        reason = ""
        stage = RubspreadStage.Ready
        lastMark = SpreadMark.OK
        state = SpreadResult(0, 0, 0, 0, 0, false, SpreadKind.Covered, "", "", 0L)
        return publish(0L)
    }

    private fun reject(): SpreadResult {
        lastMark = SpreadMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = RubspreadStage.Failed
        lastMark = SpreadMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): SpreadResult {
        state = state.copy(nowMs = nowMs)
        return state
    }
}
