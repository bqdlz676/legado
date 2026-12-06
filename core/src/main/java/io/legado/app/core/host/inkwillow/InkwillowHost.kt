package io.legado.app.core.host.inkwillow

import io.legado.app.core.host.inkwillow.InkwillowEvent
import io.legado.app.core.host.inkwillow.InkwillowMark
import io.legado.app.core.host.inkwillow.InkwillowStage
import io.legado.app.core.host.inkwillow.InkwillowStats
import io.legado.app.core.host.inkwillow.WillowSpec
import io.legado.app.core.host.inkwillow.WillowState
import kotlin.math.min

/**
 * 墨柳状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，丝数 / 垂度钳制、
 * 风摆姿态折算与垂乱判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① threadCount 钳到 [5, 30]，越界计 clamped。
 * - ② inkDroop 钳到 [0, 1]，越界计 clamped。
 * - ③ sway = min(1, threadCount/30 × 0.5 + inkDroop × 0.5)，钳到 [0, 1]。
 * - ④ inkDroop > 0.85 时 tangled=true，计 tangled。
 * - ⑤ 同丝数同垂度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / tangled）/ Empty（未设柳丝）/ Failed。
 */
class InkwillowHost {

    private companion object {
        /** 柳丝数下限（判据①）。 */
        const val THREAD_MIN = 5

        /** 柳丝数上限（判据①）。 */
        const val THREAD_MAX = 30

        /** 墨垂度下限（判据②）。 */
        const val DROOP_MIN = 0f

        /** 墨垂度上限（判据②）。 */
        const val DROOP_MAX = 1f

        /** 丝数项满档基准（判据③）。 */
        const val THREAD_BASE = 30

        /** 丝数项权重（判据③）。 */
        const val THREAD_WEIGHT = 0.5f

        /** 垂度项权重（判据③）。 */
        const val DROOP_WEIGHT = 0.5f

        /** 风摆姿态下限（判据③）。 */
        const val SWAY_MIN = 0f

        /** 风摆姿态上限（判据③）。 */
        const val SWAY_MAX = 1f

        /** 垂乱闸门：墨垂度严格大于才垂乱（判据④）。 */
        const val TANGLE_DROOP = 0.85f
    }

    /** 当前墨柳快照（不可变，外部只读）。 */
    var state: WillowState = WillowState(
        spec = WillowSpec(threadCount = 0, inkDroop = 0f),
        sway = 0f,
        tangled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkwillowStage = InkwillowStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkwillowMark = InkwillowMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkwillowStats = InkwillowStats.Empty
        private set

    /** 当前丝数（已钳制）。 */
    private var threads: Int = 0

    /** 当前垂度（已钳制）。 */
    private var droop: Float = 0f

    /** 是否已设柳丝（判据⑥ Empty 口径）。 */
    private var threadsKnown: Boolean = false

    /** 当前垂乱标记（快照回读）。 */
    private var tangled: Boolean = false

    /** 当前风摆姿态（快照回读）。 */
    private var sway: Float = 0f

    /** 上一条原始丝数；用于判据⑤幂等比对。 */
    private var rawThreads: Int? = null

    /** 上一条原始垂度；用于判据⑤幂等比对。 */
    private var rawDroop: Float? = null

    /** 降级置位：发生过 clamped / tangled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkwillowEvent): WillowState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkwillowEvent.SetThreads -> onSetThreads(event.n)
            is InkwillowEvent.SetDroop -> onSetDroop(event.d)
            InkwillowEvent.Reset -> onReset()
        }
    }

    private fun onSetThreads(n: Int): WillowState {
        if (stage == InkwillowStage.Failed) {
            return reject()
        }
        threadsKnown = true

        // 判据⑤：连续同丝数同垂度幂等，早退不改状态，避免重复累加垂乱 / 钳制计数。
        val idempotent = rawThreads != null && rawThreads == n &&
            rawDroop != null && rawDroop == droop
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkwillowMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < THREAD_MIN || n > THREAD_MAX
        threads = n.coerceIn(THREAD_MIN, THREAD_MAX)
        rawThreads = n
        rawDroop = droop

        recomputeSway()
        tangled = droop > TANGLE_DROOP
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkwillowMark.CLAMPED
            }
            tangled -> {
                degraded = true
                stats = stats.copy(tangledCount = stats.tangledCount + 1)
                lastMark = InkwillowMark.TANGLED
            }
            else -> lastMark = InkwillowMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDroop(d: Float): WillowState {
        if (stage == InkwillowStage.Failed) {
            return reject()
        }
        // 判据⑥：未设柳丝时垂度上报被拒，快照保持 Empty。
        if (!threadsKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("墨垂度非有限值：$d")
            return state
        }

        // 判据⑤：连续同垂度同丝数幂等，早退不改状态。
        val idempotent = rawThreads != null && rawDroop != null && rawDroop == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkwillowMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DROOP_MIN || d > DROOP_MAX
        droop = d.coerceIn(DROOP_MIN, DROOP_MAX)
        rawDroop = d

        recomputeSway()
        tangled = droop > TANGLE_DROOP
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkwillowMark.CLAMPED
            }
            tangled -> {
                degraded = true
                stats = stats.copy(tangledCount = stats.tangledCount + 1)
                lastMark = InkwillowMark.TANGLED
            }
            else -> lastMark = InkwillowMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): WillowState {
        threads = 0
        droop = 0f
        threadsKnown = false
        tangled = false
        sway = 0f
        rawThreads = null
        rawDroop = null
        degraded = false
        stage = InkwillowStage.Empty
        reason = null
        lastMark = InkwillowMark.PLAIN
        return publish()
    }

    /** 判据③：丝数项 ×0.5 + 垂度项 ×0.5，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeSway() {
        val threadPart = threads.toFloat() / THREAD_BASE * THREAD_WEIGHT
        val droopPart = droop * DROOP_WEIGHT
        val rawSway = threadPart + droopPart
        sway = min(SWAY_MAX, rawSway.coerceIn(SWAY_MIN, SWAY_MAX))
    }

    private fun refreshStage() {
        if (stage == InkwillowStage.Failed) {
            return
        }
        stage = when {
            !threadsKnown -> InkwillowStage.Empty
            degraded -> InkwillowStage.Degraded
            else -> InkwillowStage.Ready
        }
    }

    private fun reject(): WillowState {
        lastMark = InkwillowMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkwillowStage.Failed
        lastMark = InkwillowMark.INVALID
    }

    private fun publish(): WillowState {
        state = WillowState(
            spec = WillowSpec(threadCount = threads, inkDroop = droop),
            sway = sway,
            tangled = tangled,
        )
        return state
    }
}
