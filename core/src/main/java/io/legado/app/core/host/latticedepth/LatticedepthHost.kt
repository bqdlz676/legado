package io.legado.app.core.host.latticedepth

/**
 * 菱格压印 · 压深测算状态机迁移器（纯 JVM 整数，可单测）。
 *
 * 迁移要点（对应派单主题：压深与纸厚 → 凸起高、是否压穿、建议压深）：
 * - 压深为 0 落 [DepthStage.Empty]；纸厚非正或压深为负落 [DepthStage.Failed]，先判零再做除法；
 * - 压穿阈值 = 纸厚 × 3 / 5，压深严格大于阈值判压穿；
 * - 凸起高 = 压深 × 2 / 3；压穿时建议压深回收到阈值，否则保持原压深；
 * - 未压穿落 [DepthStage.Ready]，压穿落 [DepthStage.Degraded]；Reset 清空结果。
 */
class LatticedepthHost {

    /** 当前压深快照（不可变，外部只读）。 */
    var state: DepthLayout = DepthLayout(
        depth = 0,
        paper = 0,
        bumpHeight = 0,
        through = false,
        suggestDepth = 0,
        nowMs = 0L,
    )
        private set

    /** 宿主显式状态。 */
    var stage: DepthStage = DepthStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串哨兵，不做 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DepthVerdict = DepthVerdict.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LatticedepthStats = LatticedepthStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: DepthEvent): DepthLayout {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is DepthEvent.Press -> onPress(event.depth, event.paper, event.nowMs)
            is DepthEvent.Fault -> onFault(event.reason, event.nowMs)
            DepthEvent.Reset -> onReset()
        }
        return state
    }

    private fun onPress(depth: Int, paper: Int, nowMs: Long) {
        if (depth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, pressCount = stats.pressCount + 1)
            stage = DepthStage.Empty
            lastMark = DepthVerdict.INVALID
            reason = ""
            publish(0, paper, 0, through = false, suggest = 0, nowMs)
            return
        }
        if (paper <= 0 || depth < 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1, pressCount = stats.pressCount + 1)
            stage = DepthStage.Failed
            lastMark = DepthVerdict.INVALID
            reason = "paper thickness non-positive or depth negative"
            publish(depth, paper, 0, through = false, suggest = 0, nowMs)
            return
        }
        val threshold = (paper.toLong() * THROUGH_NUMERATOR / THROUGH_DENOMINATOR).toInt()
        val through = depth > threshold
        val bump = (depth.toLong() * BUMP_NUMERATOR / BUMP_DENOMINATOR).toInt()
        val suggest = if (through) threshold else depth
        stats = stats.copy(
            pressCount = stats.pressCount + 1,
            throughCount = stats.throughCount + if (through) 1 else 0,
        )
        stage = if (through) DepthStage.Degraded else DepthStage.Ready
        lastMark = if (through) DepthVerdict.THROUGH else DepthVerdict.PLAIN
        reason = ""
        publish(depth, paper, bump, through, suggest, nowMs)
    }

    private fun onFault(reason: String, nowMs: Long) {
        stats = stats.copy(failedCount = stats.failedCount + 1)
        stage = DepthStage.Failed
        lastMark = DepthVerdict.INVALID
        this.reason = reason
        publish(0, 0, 0, through = false, suggest = 0, nowMs)
    }

    private fun onReset() {
        stage = DepthStage.Empty
        lastMark = DepthVerdict.PLAIN
        reason = ""
        publish(0, 0, 0, through = false, suggest = 0, nowMs = 0L)
    }

    private fun publish(depth: Int, paper: Int, bump: Int, through: Boolean, suggest: Int, nowMs: Long) {
        state = DepthLayout(
            depth = depth,
            paper = paper,
            bumpHeight = bump,
            through = through,
            suggestDepth = suggest,
            nowMs = nowMs,
        )
    }

    private companion object {
        /** 压穿阈值系数：纸厚 × 3 / 5。 */
        const val THROUGH_NUMERATOR = 3
        const val THROUGH_DENOMINATOR = 5

        /** 凸起高折算系数：压深 × 2 / 3。 */
        const val BUMP_NUMERATOR = 2
        const val BUMP_DENOMINATOR = 3
    }
}
