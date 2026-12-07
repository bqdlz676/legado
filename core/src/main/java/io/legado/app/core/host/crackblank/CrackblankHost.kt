package io.legado.app.core.host.crackblank

/**
 * 冰裂纹空态 · 迁移器（纯 JVM，可单测；为什么这样做：事件进、文案键与建议快照出，
 * 三种空态的文案映射收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、全整数判定，不引入浮点）。
 *
 * 口径要点：
 * - ① kind 0 主裂为 0；kind 1 分叉非法；kind 2 线宽为 0；文案键与建议只按 kind 取。
 * - ② 伴随值 value 仅回显；value < 0 记 Degraded，文案不丢。
 * - ③ kind 越出 0–2 进 Failed；Failed 下动作被拒；复位回到 Empty。
 * - ④ 连续相同 kind 与 value 幂等，不改状态。
 * - ⑤ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class CrackblankHost {

    private companion object {
        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1

        /** 主裂为 0 的文案键。 */
        const val KEY_MAIN_ZERO = "icecrack.blank.main_zero"

        /** 分叉非法的文案键。 */
        const val KEY_FORK_INVALID = "icecrack.blank.fork_invalid"

        /** 线宽为 0 的文案键。 */
        const val KEY_LINE_ZERO = "icecrack.blank.line_zero"
    }

    /** 当前空态快照（不可变，外部只读）。 */
    var state: CrackblankResult = CrackblankResult(
        kind = 0,
        textKey = "",
        suggestion = "",
        hintValue = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: CrackblankStage = CrackblankStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CrackblankMark = CrackblankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CrackblankStats = CrackblankStats.Empty
        private set

    /** 当前空态编号。 */
    private var kind: Int = 0

    /** 当前伴随值。 */
    private var hintValue: Int = 0

    /** 是否已携入空态（判据③ Empty 口径）。 */
    private var blankKnown: Boolean = false

    /** 上一条原始编号；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawKind: Int = RAW_NONE

    /** 上一条原始伴随值；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawValue: Int = RAW_NONE

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CrackblankEvent): CrackblankResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CrackblankEvent.ShowBlank -> onShowBlank(event.kind, event.value, event.nowMs)
            is CrackblankEvent.Reset -> onReset()
        }
    }

    private fun onShowBlank(rawKind: Int, rawValue: Int, nowMs: Long): CrackblankResult {
        if (stage == CrackblankStage.Failed) {
            return reject()
        }
        if (rawKind < 0 || rawKind > 2) {
            fail("空态编号非法：kind=$rawKind")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawKind == lastRawKind && rawValue == lastRawValue) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = CrackblankMark.IDEMPOTENT
            return publish()
        }
        lastRawKind = rawKind
        lastRawValue = rawValue
        blankKnown = true
        kind = rawKind
        hintValue = rawValue

        val degraded = rawValue < 0
        if (degraded) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            lastMark = CrackblankMark.DEGRADED
        } else {
            stats = stats.copy(renderedCount = stats.renderedCount + 1)
            lastMark = CrackblankMark.PLAIN
        }
        refreshStage(degraded)
        return publish()
    }

    private fun onReset(): CrackblankResult {
        kind = 0
        hintValue = 0
        blankKnown = false
        lastRawKind = RAW_NONE
        lastRawValue = RAW_NONE
        stage = CrackblankStage.Empty
        reason = ""
        lastMark = CrackblankMark.RESET
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
        return publish()
    }

    private fun refreshStage(degraded: Boolean) {
        if (stage == CrackblankStage.Failed) {
            return
        }
        stage = when {
            !blankKnown -> CrackblankStage.Empty
            degraded -> CrackblankStage.Degraded
            else -> CrackblankStage.Ready
        }
    }

    private fun reject(): CrackblankResult {
        lastMark = CrackblankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = CrackblankStage.Failed
        lastMark = CrackblankMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): CrackblankResult {
        val key = when (kind) {
            0 -> KEY_MAIN_ZERO
            1 -> KEY_FORK_INVALID
            2 -> KEY_LINE_ZERO
            else -> ""
        }
        val suggestion = when (kind) {
            0 -> "重印主裂：沿坯面压出一条主裂纹"
            1 -> "校正分叉：角度须落在 0 至 180 度"
            2 -> "回退线宽：描绘线宽不得为零"
            else -> ""
        }
        val result = CrackblankResult(
            kind = kind,
            textKey = if (blankKnown) key else "",
            suggestion = if (blankKnown) suggestion else "",
            hintValue = hintValue,
        )
        state = result
        return result
    }
}
