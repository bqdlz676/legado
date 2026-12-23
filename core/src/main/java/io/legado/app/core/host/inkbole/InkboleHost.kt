package io.legado.app.core.host.inkbole

import kotlin.math.min

/**
 * 红土墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，土量钳制、
 * 匀净度折算与夹砂判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① boleG 钳到 [0, 120]，越界计 clamped。
 * - ② washingTimes 钳到 [0, 6]，越界计 clamped。
 * - ③ fineness = min(1, 土量/120×0.4 + 淘洗/6×0.6)，钳到 [0, 1]。
 * - ④ washingTimes <= 1 时 sandy=true，计 sandy。
 * - ⑤ 同土量同淘洗幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / sandy）/ Empty（未设红土）/ Failed。
 */
class InkboleHost {

    private companion object {
        /** 土量下限（判据①）。 */
        const val BOLE_MIN = 0f

        /** 土量上限（判据①）。 */
        const val BOLE_MAX = 120f

        /** 淘洗次数下限（判据②）。 */
        const val WASH_MIN = 0

        /** 淘洗次数上限（判据②）。 */
        const val WASH_MAX = 6

        /** 土量折算分母：满匀净度对应红土 120g（判据③）。 */
        const val BOLE_BASE = 120f

        /** 淘洗折算分母：满匀净度对应淘洗 6 次（判据③）。 */
        const val WASH_BASE = 6f

        /** 土量权重（判据③）。 */
        const val BOLE_WEIGHT = 0.4f

        /** 淘洗权重（判据③）。 */
        const val WASH_WEIGHT = 0.6f

        /** 匀净度归一上限（判据③）。 */
        const val FINENESS_MAX = 1f

        /** 夹砂阈值：淘洗次数不大于该值判夹砂（判据④）。 */
        const val SANDY_THRESHOLD = 1
    }

    /** 当前红土墨快照（不可变，外部只读）。 */
    var state: BoleState = BoleState(
        spec = BoleSpec(boleG = 0f, washingTimes = 0),
        fineness = 0f,
        sandy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkboleStage = InkboleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkboleMark = InkboleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkboleStats = InkboleStats.Empty
        private set

    /** 当前土量（已钳制）。 */
    private var boleG: Float = 0f

    /** 当前淘洗次数（已钳制）。 */
    private var washTimes: Int = 0

    /** 是否已设红土（判据⑥ Empty 口径）。 */
    private var boleKnown: Boolean = false

    /** 当前夹砂标记（快照回读）。 */
    private var sandy: Boolean = false

    /** 当前匀净度（快照回读）。 */
    private var fineness: Float = 0f

    /** 上一条原始土量；用于判据⑤幂等比对。 */
    private var rawBole: Float? = null

    /** 上一条原始淘洗次数；用于判据⑤幂等比对。 */
    private var rawWash: Int? = null

    /** 淘洗维度是否已上报；未上报前首条淘洗事件不判幂等（判据⑤）。 */
    private var washKnown: Boolean = false

    /** 降级置位：发生过 clamped / sandy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkboleEvent): BoleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkboleEvent.SetBole -> onSetBole(event.g)
            is InkboleEvent.SetWash -> onSetWash(event.n)
            InkboleEvent.Reset -> onReset()
        }
    }

    private fun onSetBole(g: Float): BoleState {
        if (stage == InkboleStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("红土量非有限值：$g")
            return state
        }
        boleKnown = true

        // 判据⑤：连续同土量同淘洗幂等，早退不改状态，避免重复累加夹砂 / 钳制计数。
        val idempotent = rawBole != null && rawBole == g && rawWash != null && rawWash == washTimes
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkboleMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < BOLE_MIN || g > BOLE_MAX
        boleG = g.coerceIn(BOLE_MIN, BOLE_MAX)
        rawBole = g
        rawWash = washTimes

        recomputeFineness()
        sandy = washTimes <= SANDY_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkboleMark.CLAMPED
            }
            else -> lastMark = InkboleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWash(n: Int): BoleState {
        if (stage == InkboleStage.Failed) {
            return reject()
        }
        // 判据⑥：未设红土时淘洗上报被拒，快照保持 Empty。
        if (!boleKnown) {
            return reject()
        }

        // 判据⑤：连续同淘洗同土量幂等，早退不改状态；淘洗维度未上报前不判幂等。
        val idempotent = washKnown && rawBole != null && rawWash != null && rawWash == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkboleMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < WASH_MIN || n > WASH_MAX
        washTimes = n.coerceIn(WASH_MIN, WASH_MAX)
        rawWash = n
        washKnown = true

        recomputeFineness()
        sandy = washTimes <= SANDY_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkboleMark.CLAMPED
            }
            sandy -> {
                degraded = true
                stats = stats.copy(sandyCount = stats.sandyCount + 1)
                lastMark = InkboleMark.SANDY
            }
            else -> lastMark = InkboleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BoleState {
        boleG = 0f
        washTimes = 0
        boleKnown = false
        sandy = false
        fineness = 0f
        rawBole = null
        rawWash = null
        washKnown = false
        degraded = false
        stage = InkboleStage.Empty
        reason = null
        lastMark = InkboleMark.PLAIN
        return publish()
    }

    /** 判据③：匀净度 = min(1, 土量/120×0.4 + 淘洗/6×0.6)，再钳到 [0, 1]。 */
    private fun recomputeFineness() {
        val boleRatio = boleG / BOLE_BASE
        val washRatio = washTimes.toFloat() / WASH_BASE
        val raw = boleRatio * BOLE_WEIGHT + washRatio * WASH_WEIGHT
        fineness = min(FINENESS_MAX, raw.coerceIn(0f, FINENESS_MAX))
    }

    private fun refreshStage() {
        if (stage == InkboleStage.Failed) {
            return
        }
        stage = when {
            !boleKnown -> InkboleStage.Empty
            degraded -> InkboleStage.Degraded
            else -> InkboleStage.Ready
        }
    }

    private fun reject(): BoleState {
        lastMark = InkboleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkboleStage.Failed
        lastMark = InkboleMark.INVALID
    }

    private fun publish(): BoleState {
        state = BoleState(
            spec = BoleSpec(boleG = boleG, washingTimes = washTimes),
            fineness = fineness,
            sandy = sandy,
        )
        return state
    }
}
