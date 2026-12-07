package io.legado.app.core.host.folioblank

/**
 * 对开折页 · 空态分流迁移器（纯 JVM，可单测；为什么这样做：事件进、空态快照出，
 * 三类空态的文案键与建议收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型、全整数运算，除法先判零）。
 *
 * 口径要点：
 * - ① 分流优先级：全张宽为 0 → 折数为 0 → 版心左界大于右界；先命中先归类。
 * - ② 每类空态各自计数，文案键稳定，壳层按键取展示文案。
 * - ③ 任一坐标为负进 Failed；Failed 下后续探入被拒。
 * - ④ 连续相同探入幂等，不改状态。
 * - ⑤ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底；本包 Degraded 不置位。
 */
class BlankHost {

    private companion object {
        /** 幂等比对哨兵：尚未携入规格时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前分流快照（不可变，外部只读）。 */
    var state: BlankResult = BlankResult(
        kind = KIND_NONE,
        messageKey = "",
        suggestion = "",
        fullW = 0,
        folds = 0,
        bodyL = 0,
        bodyR = 0,
    )
        private set

    /** 宿主显式状态：Ready / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BlankStats = BlankStats.Empty
        private set

    /** 是否已携入规格（Empty 口径）。 */
    private var specKnown: Boolean = false

    /** 上一条原始全张宽；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawW: Int = RAW_NONE

    /** 上一条原始折数；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawFolds: Int = RAW_NONE

    /** 上一条原始左界；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawL: Int = RAW_NONE

    /** 上一条原始右界；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawR: Int = RAW_NONE

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BlankEvent): BlankResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Probe -> onProbe(event.fullW, event.folds, event.bodyL, event.bodyR, event.nowMs)
            is BlankEvent.Reset -> onReset()
        }
    }

    private fun onProbe(rawW: Int, rawFolds: Int, rawL: Int, rawR: Int, nowMs: Long): BlankResult {
        if (stage == BlankStage.Failed) {
            return reject()
        }
        if (rawW < 0 || rawFolds < 0 || rawL < 0 || rawR < 0) {
            fail("探入坐标非法：宽 $rawW，折 $rawFolds，版心 $rawL–$rawR")
            return state
        }
        specKnown = true
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawW == lastRawW && rawFolds == lastRawFolds && rawL == lastRawL && rawR == lastRawR) {
            lastMark = BlankMark.IDEMPOTENT
            return publish(rawW, rawFolds, rawL, rawR)
        }
        lastRawW = rawW
        lastRawFolds = rawFolds
        lastRawL = rawL
        lastRawR = rawR

        val kind = classify(rawW, rawFolds, rawL, rawR)
        when (kind) {
            KIND_FULL_ZERO -> stats = stats.copy(fullZeroCount = stats.fullZeroCount + 1)
            KIND_FOLDS_ZERO -> stats = stats.copy(foldsZeroCount = stats.foldsZeroCount + 1)
            KIND_BODY_ILLEGAL -> stats = stats.copy(bodyIllegalCount = stats.bodyIllegalCount + 1)
            else -> stats = stats.copy(successCount = stats.successCount + 1)
        }
        lastMark = if (kind == KIND_NONE) BlankMark.PLAIN else BlankMark.EMPTY
        refreshStage(kind)
        return publish(rawW, rawFolds, rawL, rawR)
    }

    private fun onReset(): BlankResult {
        specKnown = false
        lastRawW = RAW_NONE
        lastRawFolds = RAW_NONE
        lastRawL = RAW_NONE
        lastRawR = RAW_NONE
        stage = BlankStage.Empty
        reason = ""
        lastMark = BlankMark.RESET
        return publish(0, 0, 0, 0)
    }

    /** 分流优先级：全张宽 0 → 折数 0 → 版心左界大于右界；其余为有效。 */
    private fun classify(fullW: Int, folds: Int, bodyL: Int, bodyR: Int): Int = when {
        fullW == 0 -> KIND_FULL_ZERO
        folds == 0 -> KIND_FOLDS_ZERO
        bodyL > bodyR -> KIND_BODY_ILLEGAL
        else -> KIND_NONE
    }

    private fun refreshStage(kind: Int) {
        stage = when {
            kind == KIND_NONE -> BlankStage.Ready
            else -> BlankStage.Empty
        }
    }

    private fun reject(): BlankResult {
        lastMark = BlankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(0, 0, 0, 0)
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = BlankStage.Failed
        lastMark = BlankMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun keyOf(kind: Int): String = when (kind) {
        KIND_FULL_ZERO -> "folio.blank.full_zero"
        KIND_FOLDS_ZERO -> "folio.blank.folds_zero"
        KIND_BODY_ILLEGAL -> "folio.blank.body_illegal"
        else -> "folio.ready"
    }

    private fun suggestionOf(kind: Int): String = when (kind) {
        KIND_FULL_ZERO -> "全张宽度为 0，请先录入纸张宽度"
        KIND_FOLDS_ZERO -> "分折数为 0，请补充分折数量"
        KIND_BODY_ILLEGAL -> "版心左右界矛盾，请校正版心范围"
        else -> "规格有效，可进入折页排版"
    }

    private fun publish(fullW: Int, folds: Int, bodyL: Int, bodyR: Int): BlankResult {
        val kind = if (!specKnown) KIND_NONE else classify(fullW, folds, bodyL, bodyR)
        state = BlankResult(
            kind = kind,
            messageKey = keyOf(kind),
            suggestion = suggestionOf(kind),
            fullW = fullW,
            folds = folds,
            bodyL = bodyL,
            bodyR = bodyR,
        )
        return state
    }
}
