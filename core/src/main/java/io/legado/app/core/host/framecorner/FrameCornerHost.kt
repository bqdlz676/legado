package io.legado.app.core.host.framecorner

/**
 * 角饰占比迁移器（纯 JVM，可单测；为什么这样做：事件进、整数占比快照出，
 * 挤线判定与建议边长收口在本类，接线侧只能发事件不能就地改状态；适用条件：
 * 不依赖系统时钟、不碰平台类型、全整数运算，框宽为除数先判零）。
 *
 * 口径要点：
 * - ① 千分比占比 = 角饰边长 × 1000 / 框宽；框宽非正进 Failed，不做除法。
 * - ② 占比大于挤线阈值即判定挤线，转 Degraded。
 * - ③ 建议边长 = 框宽 × 挤线阈值 / 1000，按阈值千分比反推。
 * - ④ 角饰边长为负、框宽为零或为负进 Failed；尚无角饰时落 Empty；Failed 下动作被拒。
 * - ⑤ 连续相同边长与框宽幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class FrameCornerHost {

    private companion object {
        /** 千分比基准：占比口径乘 1000（判据①）。 */
        const val PERMILLE = 1000

        /** 挤线阈值：占比大于该千分值即挤线（判据②）。 */
        const val CROWD_AT = 250

        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前角饰快照（不可变，外部只读）。 */
    var state: CornerResult = CornerResult(
        cornerLen = 0,
        frameW = 0,
        ratioPermille = 0,
        crowded = false,
        suggestedLen = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FrameCornerStage = FrameCornerStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FrameCornerMark = FrameCornerMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FrameCornerStats = FrameCornerStats.Empty
        private set

    /** 当前角饰边长。 */
    private var cornerLen: Int = 0

    /** 当前框宽。 */
    private var frameW: Int = 0

    /** 是否已携入角饰规格（判据④ Empty 口径）。 */
    private var cornerKnown: Boolean = false

    /** 上一条原始边长；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawLen: Int = RAW_NONE

    /** 上一条原始框宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawW: Int = RAW_NONE

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: FrameCornerEvent): CornerResult {
        return when (event) {
            is FrameCornerEvent.SetCorner -> {
                stats = stats.copy(eventTotal = stats.eventTotal + 1)
                onSetCorner(event.cornerLen, event.frameW, event.nowMs)
            }
            // Reset 只回空快照，不计入事件总数。
            is FrameCornerEvent.Reset -> onReset()
        }
    }

    private fun onSetCorner(rawLen: Int, rawW: Int, nowMs: Long): CornerResult {
        if (stage == FrameCornerStage.Failed) {
            return reject()
        }
        if (rawLen < 0 || rawW <= 0) {
            fail("角饰参数非法：cornerLen=$rawLen frameW=$rawW")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawLen == lastRawLen && rawW == lastRawW) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = FrameCornerMark.IDEMPOTENT
            return publish()
        }
        lastRawLen = rawLen
        lastRawW = rawW
        cornerKnown = true
        cornerLen = rawLen
        frameW = rawW

        val ratio = (rawLen.toLong() * PERMILLE / rawW).toInt()
        val crowded = ratio > CROWD_AT
        if (crowded) {
            stats = stats.copy(crowdedCount = stats.crowdedCount + 1)
            lastMark = FrameCornerMark.CROWDED
        } else {
            lastMark = FrameCornerMark.PLAIN
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage(crowded)
        return publish()
    }

    private fun onReset(): CornerResult {
        cornerLen = 0
        frameW = 0
        cornerKnown = false
        lastRawLen = RAW_NONE
        lastRawW = RAW_NONE
        stage = FrameCornerStage.Empty
        reason = ""
        lastMark = FrameCornerMark.RESET
        return publish()
    }

    private fun refreshStage(crowded: Boolean) {
        if (stage == FrameCornerStage.Failed) {
            return
        }
        stage = when {
            !cornerKnown -> FrameCornerStage.Empty
            crowded -> FrameCornerStage.Degraded
            else -> FrameCornerStage.Ready
        }
    }

    private fun reject(): CornerResult {
        lastMark = FrameCornerMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = FrameCornerStage.Failed
        lastMark = FrameCornerMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): CornerResult {
        val ratio = if (frameW == 0) 0 else (cornerLen.toLong() * PERMILLE / frameW).toInt()
        val crowded = ratio > CROWD_AT
        val suggestedLen = if (frameW == 0) 0 else (frameW.toLong() * CROWD_AT / PERMILLE).toInt()
        state = CornerResult(
            cornerLen = cornerLen,
            frameW = frameW,
            ratioPermille = ratio,
            crowded = crowded,
            suggestedLen = suggestedLen,
        )
        return state
    }
}
