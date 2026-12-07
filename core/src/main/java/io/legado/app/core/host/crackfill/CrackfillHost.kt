package io.legado.app.core.host.crackfill

/**
 * 冰裂纹填釉 · 迁移器（纯 JVM，可单测；为什么这样做：事件进、整数覆盖率快照出，
 * 千分比、填满、溢釉与建议量规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、全整数运算，总长为 0 先判零再除）。
 *
 * 口径要点：
 * - ① 覆盖率 = 填釉量 × 1000 / 总长；填满 = 覆盖率 > 980；溢釉 = 覆盖率 > 1000。
 * - ② 补到 980 千分比所需量 = 总长 × 980 / 1000；建议量 = 差额，不为负。
 * - ③ 总长为 0 落 Empty；任一侧为负进 Failed；空态 / Failed 下动作被拒。
 * - ④ 覆盖率 < 500 记 UNDER；> 1000 记 OVER；二者均为 Degraded。
 * - ⑤ 连续相同填釉量与总长幂等，不改状态。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭，无 null 兜底。
 */
class CrackfillHost {

    private companion object {
        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前填釉快照（不可变，外部只读）。 */
    var state: CrackfillResult = CrackfillResult(
        glazeAmount = 0,
        crackLength = 0,
        coveragePerMille = 0,
        filled = false,
        overfilled = false,
        suggestedAmount = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: CrackfillStage = CrackfillStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CrackfillMark = CrackfillMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CrackfillStats = CrackfillStats.Empty
        private set

    /** 当前填釉量。 */
    private var glazeAmount: Int = 0

    /** 当前裂纹总长。 */
    private var crackLength: Int = 0

    /** 是否已携入规格（判据③ Empty 口径）。 */
    private var fillKnown: Boolean = false

    /** 上一条原始填釉量；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawGlaze: Int = RAW_NONE

    /** 上一条原始总长；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawLength: Int = RAW_NONE

    /** 降级置位：发生过溢釉或欠釉即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: CrackfillEvent): CrackfillResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CrackfillEvent.FillSet -> onFillSet(event.glazeAmount, event.crackLength, event.nowMs)
            is CrackfillEvent.Reset -> onReset()
        }
    }

    private fun onFillSet(rawGlaze: Int, rawLength: Int, nowMs: Long): CrackfillResult {
        if (stage == CrackfillStage.Failed) {
            return reject()
        }
        if (rawGlaze < 0 || rawLength < 0) {
            fail("填釉规格非法：glazeAmount=$rawGlaze crackLength=$rawLength")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawGlaze == lastRawGlaze && rawLength == lastRawLength) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = CrackfillMark.IDEMPOTENT
            return publish()
        }
        lastRawGlaze = rawGlaze
        lastRawLength = rawLength
        fillKnown = true
        glazeAmount = rawGlaze
        crackLength = rawLength

        if (rawLength == 0) {
            degraded = false
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = CrackfillMark.EMPTY
            refreshStage()
            return publish()
        }

        val coverage = rawGlaze * 1000 / rawLength
        val over = coverage > 1000
        val under = coverage < 500
        degraded = over || under
        if (over) {
            stats = stats.copy(overCount = stats.overCount + 1)
        }
        if (under) {
            stats = stats.copy(underCount = stats.underCount + 1)
        }
        lastMark = when {
            over -> CrackfillMark.OVER
            under -> CrackfillMark.UNDER
            else -> {
                stats = stats.copy(successCount = stats.successCount + 1)
                CrackfillMark.PLAIN
            }
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): CrackfillResult {
        glazeAmount = 0
        crackLength = 0
        fillKnown = false
        lastRawGlaze = RAW_NONE
        lastRawLength = RAW_NONE
        degraded = false
        stage = CrackfillStage.Empty
        reason = ""
        lastMark = CrackfillMark.RESET
        return publish()
    }

    private fun refreshStage() {
        if (stage == CrackfillStage.Failed) {
            return
        }
        stage = when {
            !fillKnown || crackLength == 0 -> CrackfillStage.Empty
            degraded -> CrackfillStage.Degraded
            else -> CrackfillStage.Ready
        }
    }

    private fun reject(): CrackfillResult {
        lastMark = CrackfillMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = CrackfillStage.Failed
        lastMark = CrackfillMark.INVALID
        degraded = false
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): CrackfillResult {
        val coverage = if (crackLength > 0) glazeAmount * 1000 / crackLength else 0
        val filled = coverage > 980
        val over = coverage > 1000
        val needed = if (crackLength > 0) crackLength * 980 / 1000 else 0
        val suggested = if (needed > glazeAmount) needed - glazeAmount else 0
        val result = CrackfillResult(
            glazeAmount = glazeAmount,
            crackLength = crackLength,
            coveragePerMille = coverage,
            filled = filled,
            overfilled = over,
            suggestedAmount = suggested,
        )
        state = result
        return result
    }
}
