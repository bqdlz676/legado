package io.legado.app.core.host.earfold

/**
 * 书耳折口 · 几何迁移器（纯 JVM，可单测；为什么这样做：事件进、整数几何快照出，
 * 折入深与可见宽规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、全整数运算，除法先判零）。
 *
 * 口径要点：
 * - ① 折入深 = min(耳宽, 封宽)，折入后不越过封面内缘。
 * - ② 折后可见宽 = 耳宽 − 折入深，恒为非负；耳宽超封宽时残余部分露在封口外。
 * - ③ 耳宽为 0 或封宽为 0 落 Empty；宽为负进 Failed；空态 / Failed 下动作被拒。
 * - ④ 耳宽低于 20px 判 needWiden，记窄耳降级。
 * - ⑤ 连续相同耳宽与封宽幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class EarfoldHost {

    private companion object {
        /** 加宽阈值 px：耳宽低于该值视为容不下一行题签，需加宽（判据④）。 */
        const val EAR_MIN = 20

        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前几何快照（不可变，外部只读）。 */
    var state: EarfoldResult = EarfoldResult(
        earW = 0,
        coverW = 0,
        foldDepth = 0,
        visibleW = 0,
        needWiden = false,
        clamped = false,
        narrow = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: EarfoldStage = EarfoldStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: EarfoldMark = EarfoldMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: EarfoldStats = EarfoldStats.Empty
        private set

    /** 当前耳宽 px。 */
    private var earW: Int = 0

    /** 当前封宽 px。 */
    private var coverW: Int = 0

    /** 是否已携入耳宽规格（判据③ Empty 口径）。 */
    private var earKnown: Boolean = false

    /** 上一条原始耳宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawEar: Int = RAW_NONE

    /** 上一条原始封宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawCover: Int = RAW_NONE

    /** 降级置位：发生过夹紧或窄耳即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: EarfoldEvent): EarfoldResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is EarfoldEvent.SetEar -> onSetEar(event.earW, event.coverW, event.nowMs)
            is EarfoldEvent.Reset -> onReset()
        }
    }

    private fun onSetEar(rawEar: Int, rawCover: Int, nowMs: Long): EarfoldResult {
        if (stage == EarfoldStage.Failed) {
            return reject()
        }
        if (rawEar < 0 || rawCover < 0) {
            fail("耳宽封宽非法：earW=$rawEar coverW=$rawCover")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawEar == lastRawEar && rawCover == lastRawCover) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = EarfoldMark.IDEMPOTENT
            return publish()
        }
        lastRawEar = rawEar
        lastRawCover = rawCover
        earKnown = true
        earW = rawEar
        coverW = rawCover

        if (rawEar == 0 || rawCover == 0) {
            degraded = false
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = EarfoldMark.EMPTY
            refreshStage()
            return publish()
        }

        val clamped = rawEar > rawCover
        val narrow = rawEar < EAR_MIN
        degraded = clamped || narrow

        if (clamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (narrow) {
            stats = stats.copy(narrowCount = stats.narrowCount + 1)
        }
        lastMark = when {
            clamped -> EarfoldMark.CLAMPED
            narrow -> EarfoldMark.NARROW
            else -> EarfoldMark.PLAIN
        }
        if (!clamped && !narrow) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): EarfoldResult {
        earW = 0
        coverW = 0
        earKnown = false
        lastRawEar = RAW_NONE
        lastRawCover = RAW_NONE
        degraded = false
        stage = EarfoldStage.Empty
        reason = ""
        lastMark = EarfoldMark.RESET
        return publish()
    }

    private fun refreshStage() {
        if (stage == EarfoldStage.Failed) {
            return
        }
        stage = when {
            !earKnown || earW == 0 || coverW == 0 -> EarfoldStage.Empty
            degraded -> EarfoldStage.Degraded
            else -> EarfoldStage.Ready
        }
    }

    private fun reject(): EarfoldResult {
        lastMark = EarfoldMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = EarfoldStage.Failed
        lastMark = EarfoldMark.INVALID
        degraded = false
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): EarfoldResult {
        val depth = if (earW < coverW) earW else coverW
        val visible = earW - depth
        val result = EarfoldResult(
            earW = earW,
            coverW = coverW,
            foldDepth = depth,
            visibleW = visible,
            needWiden = earW < EAR_MIN && earW > 0,
            clamped = earW > coverW && coverW > 0,
            narrow = earW < EAR_MIN && earW > 0,
        )
        state = result
        return result
    }
}
