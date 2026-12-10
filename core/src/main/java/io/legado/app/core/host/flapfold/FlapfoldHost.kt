package io.legado.app.core.host.flapfold

/**
 * 护封折口 · 几何迁移器（纯 JVM，可单测；为什么这样做：事件进、整数几何快照出，
 * 展开宽与折线规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、全整数运算，除法先判零）。
 *
 * 口径要点：
 * - ① 展开总宽 = 封面宽 + 2 × 折口宽；左折线 x = 折口宽，右折线 x = 折口宽 + 封面宽。
 * - ② 折口宽超过封面宽时夹紧到封面宽，记 oversize，转 Degraded。
 * - ③ 封面宽为 0 落 Empty；宽为负进 Failed；Failed 下后续动作被拒，Empty 可再携入覆盖。
 * - ④ 折口宽达到压线阈值才判 scoreNeeded。
 * - ⑤ 连续相同封面宽与折口宽幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class FlapfoldHost {

    private companion object {
        /** 压线阈值 px：折口宽达到该值视为需要压折痕线（判据④）。 */
        const val SCORE_MIN = 12

        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前几何快照（不可变，外部只读）。 */
    var state: FoldResult = FoldResult(
        coverW = 0,
        flapW = 0,
        totalW = 0,
        leftFoldX = 0,
        rightFoldX = 0,
        scoreNeeded = false,
        oversize = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FlapfoldStage = FlapfoldStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FlapfoldMark = FlapfoldMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FlapfoldStats = FlapfoldStats.Empty
        private set

    /** 当前封面宽 px。 */
    private var coverW: Int = 0

    /** 当前生效折口宽 px（夹紧后）。 */
    private var flapW: Int = 0

    /** 是否已携入封面规格（判据③ Empty 口径）。 */
    private var coverKnown: Boolean = false

    /** 上一条原始封面宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawCover: Int = RAW_NONE

    /** 上一条原始折口宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawFlap: Int = RAW_NONE

    /** 降级置位：发生过夹紧即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: FlapfoldEvent): FoldResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FlapfoldEvent.SetCover -> onSetCover(event.coverW, event.flapW, event.nowMs)
            is FlapfoldEvent.Reset -> onReset()
        }
    }

    private fun onSetCover(rawCover: Int, rawFlap: Int, nowMs: Long): FoldResult {
        if (stage == FlapfoldStage.Failed) {
            return reject()
        }
        if (rawCover < 0 || rawFlap < 0) {
            fail("封面折口宽非法：coverW=$rawCover flapW=$rawFlap")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawCover == lastRawCover && rawFlap == lastRawFlap) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = FlapfoldMark.IDEMPOTENT
            return publish()
        }
        lastRawCover = rawCover
        lastRawFlap = rawFlap
        coverKnown = true
        coverW = rawCover

        if (rawCover == 0) {
            flapW = 0
            degraded = false
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = FlapfoldMark.EMPTY
            refreshStage()
            return publish()
        }

        val clamped = rawFlap > rawCover
        val eff = if (clamped) rawCover else rawFlap
        flapW = eff

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        } else {
            degraded = false
        }
        lastMark = if (clamped) FlapfoldMark.CLAMPED else FlapfoldMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): FoldResult {
        coverW = 0
        flapW = 0
        coverKnown = false
        lastRawCover = RAW_NONE
        lastRawFlap = RAW_NONE
        degraded = false
        stage = FlapfoldStage.Empty
        reason = ""
        lastMark = FlapfoldMark.RESET
        return publish()
    }

    private fun refreshStage() {
        if (stage == FlapfoldStage.Failed) {
            return
        }
        stage = when {
            !coverKnown || coverW == 0 -> FlapfoldStage.Empty
            degraded -> FlapfoldStage.Degraded
            else -> FlapfoldStage.Ready
        }
    }

    private fun reject(): FoldResult {
        lastMark = FlapfoldMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = FlapfoldStage.Failed
        lastMark = FlapfoldMark.INVALID
        degraded = false
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): FoldResult {
        val totalW = coverW + flapW + flapW
        val leftFoldX = flapW
        val rightFoldX = flapW + coverW
        val scoreNeeded = flapW >= SCORE_MIN && coverW > 0
        state = FoldResult(
            coverW = coverW,
            flapW = flapW,
            totalW = totalW,
            leftFoldX = leftFoldX,
            rightFoldX = rightFoldX,
            scoreNeeded = scoreNeeded,
            oversize = degraded,
        )
        return state
    }
}
