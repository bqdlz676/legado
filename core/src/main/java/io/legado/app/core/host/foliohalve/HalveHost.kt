package io.legado.app.core.host.foliohalve

/**
 * 对开折页 · 分折迁移器（纯 JVM，可单测；为什么这样做：事件进、整数分折快照出，
 * 每折宽度、余数与建议折数收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、全整数运算，除法先判零）。
 *
 * 口径要点：
 * - ① 每折宽度 = 全张宽 ÷ 折数（整除），余数 = 全张宽 mod 折数；余数 0 判仍整。
 * - ② 折数超出全张宽时夹紧到全张宽（保证每折至少 1px），记夹紧，转 Degraded。
 * - ③ 全张宽或折数为 0 落 Empty；负宽 / 负折数进 Failed；空态 / Failed 下动作被拒。
 * - ④ 建议折数 = 不超过生效折数且能整除全张宽的最大折数；1 恒为候选。
 * - ⑤ 连续相同规格幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class HalveHost {

    private companion object {
        /** 幂等比对哨兵：尚未携入规格时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前分折快照（不可变，外部只读）。 */
    var state: HalveResult = HalveResult(
        fullW = 0,
        folds = 0,
        foldW = 0,
        remainder = 0,
        stillIntegral = false,
        suggestedFolds = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: HalveStage = HalveStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: HalveMark = HalveMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: HalveStats = HalveStats.Empty
        private set

    /** 当前全张宽 px。 */
    private var fullW: Int = 0

    /** 当前生效折数（夹紧后）。 */
    private var folds: Int = 0

    /** 是否已携入规格（判据③ Empty 口径）。 */
    private var specKnown: Boolean = false

    /** 上一条原始全张宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawW: Int = RAW_NONE

    /** 上一条原始折数；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawFolds: Int = RAW_NONE

    /** 降级置位：发生过夹紧即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：合法规格事件先计入事件总数，再按封闭集合分发；Reset 不进事件总数。 */
    fun dispatch(event: HalveEvent): HalveResult {
        when (event) {
            is HalveEvent.SetSheet -> stats = stats.copy(eventTotal = stats.eventTotal + 1)
            is HalveEvent.Reset -> Unit
        }
        return when (event) {
            is HalveEvent.SetSheet -> onSetSheet(event.fullW, event.folds, event.nowMs)
            is HalveEvent.Reset -> onReset()
        }
    }

    private fun onSetSheet(rawW: Int, rawFolds: Int, nowMs: Long): HalveResult {
        if (stage == HalveStage.Failed) {
            return reject()
        }
        if (rawW < 0 || rawFolds < 0) {
            fail("规格非法：全张宽 $rawW，折数 $rawFolds")
            return state
        }
        specKnown = true
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawW == 0 || rawFolds == 0) {
            fullW = rawW
            folds = 0
            lastRawW = rawW
            lastRawFolds = rawFolds
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = HalveMark.EMPTY
            refreshStage()
            return publish()
        }

        if (rawW == lastRawW && rawFolds == lastRawFolds) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = HalveMark.IDEMPOTENT
            return publish()
        }
        lastRawW = rawW
        lastRawFolds = rawFolds

        val clamped = rawFolds > rawW
        val effFolds = if (clamped) rawW else rawFolds
        fullW = rawW
        folds = effFolds

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) HalveMark.CLAMPED else HalveMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): HalveResult {
        fullW = 0
        folds = 0
        specKnown = false
        lastRawW = RAW_NONE
        lastRawFolds = RAW_NONE
        degraded = false
        stage = HalveStage.Empty
        reason = ""
        lastMark = HalveMark.RESET
        return publish()
    }

    private fun refreshStage() {
        if (stage == HalveStage.Failed) {
            return
        }
        stage = when {
            !specKnown || fullW == 0 || folds == 0 -> HalveStage.Empty
            degraded -> HalveStage.Degraded
            else -> HalveStage.Ready
        }
    }

    private fun reject(): HalveResult {
        lastMark = HalveMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = HalveStage.Failed
        lastMark = HalveMark.INVALID
        degraded = false
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    /** 建议折数：从上限向下找第一个能整除全张宽的整数；1 恒整除，故至少为 1。 */
    private fun suggestFolds(width: Int, max: Int): Int {
        if (width <= 0 || max <= 0) {
            return 0
        }
        var k = max
        while (k > 1) {
            if (width % k == 0) {
                return k
            }
            k -= 1
        }
        return 1
    }

    private fun publish(): HalveResult {
        val foldW = if (folds == 0) 0 else fullW / folds
        val remainder = if (folds == 0) 0 else fullW % folds
        val suggested = suggestFolds(fullW, folds)
        state = HalveResult(
            fullW = fullW,
            folds = folds,
            foldW = foldW,
            remainder = remainder,
            stillIntegral = remainder == 0,
            suggestedFolds = suggested,
        )
        return state
    }
}
