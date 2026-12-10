package io.legado.app.core.host.readingvestibule

import io.legado.app.core.host.readingvestibule.ReadingvestibuleEvent
import io.legado.app.core.host.readingvestibule.ReadingvestibuleMark
import io.legado.app.core.host.readingvestibule.ReadingvestibuleStage
import io.legado.app.core.host.readingvestibule.ReadingvestibuleStats
import io.legado.app.core.host.readingvestibule.VestibuleSpec
import io.legado.app.core.host.readingvestibule.VestibuleState
import kotlin.math.min

/**
 * 阅读门厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，进深与换气次数钳制、
 * 过渡舒适折算与闷滞判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① depthDp 钳到 [300, 1500]，越界计 clamped。
 * - ② airChangePerHour 钳到 [0, 12]，越界计 clamped。
 * - ③ transition = min(1, depthDp/1500 × 0.5 + airChangePerHour/12 × 0.5)，钳到 [0, 1]。
 * - ④ airChangePerHour < 2 时 stagnant=true，计 stagnant。
 * - ⑤ 同进深同换气幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / stagnant）/ Empty（未设进深）/ Failed。
 */
class ReadingvestibuleHost {

    private companion object {
        /** 进深下限（判据①）。 */
        const val DEPTH_MIN = 300f

        /** 进深上限（判据①）。 */
        const val DEPTH_MAX = 1500f

        /** 换气次数下限（判据②）。 */
        const val AIR_MIN = 0f

        /** 换气次数上限（判据②）。 */
        const val AIR_MAX = 12f

        /** 过渡舒适归一化进深分母（判据③）。 */
        const val DEPTH_DIVISOR = 1500f

        /** 过渡舒适归一化换气分母（判据③）。 */
        const val AIR_DIVISOR = 12f

        /** 过渡舒适上限（判据③）。 */
        const val TRANSITION_MAX = 1f

        /** 闷滞换气阈值：换气次数低于该值判闷滞（判据④，严格小于）。 */
        const val STAGNANT_AIR = 2f
    }

    /** 当前门厅快照（不可变，外部只读）。 */
    var state: VestibuleState = VestibuleState(
        spec = VestibuleSpec(depthDp = DEPTH_MIN, airChangePerHour = 0f),
        transition = 0f,
        stagnant = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingvestibuleStage = ReadingvestibuleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingvestibuleMark = ReadingvestibuleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingvestibuleStats = ReadingvestibuleStats.Empty
        private set

    /** 当前门厅进深（已钳制）。 */
    private var depthDp: Float = DEPTH_MIN

    /** 当前换气次数（已钳制）。 */
    private var airChangePerHour: Float = 0f

    /** 是否已设进深（判据⑥ Empty 口径）。 */
    private var depthKnown: Boolean = false

    /** 是否已设换气次数；未设前不出闷滞标志，避免默认 0 误判。 */
    private var airKnown: Boolean = false

    /** 当前闷滞标志（快照回读）。 */
    private var stagnant: Boolean = false

    /** 当前过渡舒适（快照回读）。 */
    private var transition: Float = 0f

    /** 上一条原始进深；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 上一条原始换气次数；用于判据⑤幂等比对。 */
    private var rawAir: Float? = null

    /** 降级置位：发生过 clamped / stagnant 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingvestibuleEvent): VestibuleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingvestibuleEvent.SetDepth -> onSetDepth(event.d)
            is ReadingvestibuleEvent.SetAirChange -> onSetAirChange(event.a)
            ReadingvestibuleEvent.Reset -> onReset()
        }
    }

    private fun onSetDepth(d: Float): VestibuleState {
        if (stage == ReadingvestibuleStage.Failed) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("门厅进深非有限值：$d")
            return state
        }
        depthKnown = true

        // 判据⑤：连续同进深同换气幂等，早退不改状态，避免重复累加闷滞计数；
        // 越界重复仍按钳制口径各记一次钳制账（统计口径：越界被钳回即计 clamped）。
        val idempotent = rawDepth != null && rawDepth == d
        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            if (clamped) {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
            }
            lastMark = ReadingvestibuleMark.IDEMPOTENT
            return publish()
        }

        depthDp = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = d

        // 判据④：只在 false→true 跃迁时落一次闷滞账，重复落定事件不重复累计。
        val wasStagnant = stagnant
        recomputeTransition()
        val stagnantNow = airKnown && airChangePerHour < STAGNANT_AIR
        stagnant = stagnantNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingvestibuleMark.CLAMPED
            }
            stagnantNow -> {
                degraded = true
                if (!wasStagnant) {
                    stats = stats.copy(stagnantCount = stats.stagnantCount + 1)
                }
                lastMark = ReadingvestibuleMark.STAGNANT
            }
            else -> lastMark = ReadingvestibuleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAirChange(a: Float): VestibuleState {
        if (stage == ReadingvestibuleStage.Failed) {
            return reject()
        }
        // 判据⑥：未设进深时换气上报被拒，快照保持 Empty。
        if (!depthKnown) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("换气次数非有限值：$a")
            return state
        }

        // 判据⑤：连续同换气同进深幂等，早退不改状态；越界重复仍各记一次钳制账。
        val idempotent = rawAir != null && rawAir == a
        val clamped = a < AIR_MIN || a > AIR_MAX
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            if (clamped) {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
            }
            lastMark = ReadingvestibuleMark.IDEMPOTENT
            return publish()
        }

        airChangePerHour = a.coerceIn(AIR_MIN, AIR_MAX)
        rawAir = a
        airKnown = true

        // 判据④：只在 false→true 跃迁时落一次闷滞账，重复落定事件不重复累计。
        val wasStagnant = stagnant
        recomputeTransition()
        val stagnantNow = airChangePerHour < STAGNANT_AIR
        stagnant = stagnantNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingvestibuleMark.CLAMPED
            }
            stagnantNow -> {
                degraded = true
                if (!wasStagnant) {
                    stats = stats.copy(stagnantCount = stats.stagnantCount + 1)
                }
                lastMark = ReadingvestibuleMark.STAGNANT
            }
            else -> lastMark = ReadingvestibuleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): VestibuleState {
        depthDp = DEPTH_MIN
        airChangePerHour = 0f
        depthKnown = false
        airKnown = false
        stagnant = false
        transition = 0f
        rawDepth = null
        rawAir = null
        degraded = false
        stage = ReadingvestibuleStage.Empty
        reason = null
        lastMark = ReadingvestibuleMark.PLAIN
        return publish()
    }

    /** 判据③：过渡舒适 = min(1, 进深/1500 × 0.5 + 换气/12 × 0.5)，钳到 [0, 1]。 */
    private fun recomputeTransition() {
        val raw = depthDp / DEPTH_DIVISOR * 0.5f + airChangePerHour / AIR_DIVISOR * 0.5f
        transition = min(TRANSITION_MAX, raw.coerceIn(0f, TRANSITION_MAX))
    }

    private fun refreshStage() {
        if (stage == ReadingvestibuleStage.Failed) {
            return
        }
        stage = when {
            !depthKnown -> ReadingvestibuleStage.Empty
            degraded -> ReadingvestibuleStage.Degraded
            else -> ReadingvestibuleStage.Ready
        }
    }

    private fun reject(): VestibuleState {
        lastMark = ReadingvestibuleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingvestibuleStage.Failed
        lastMark = ReadingvestibuleMark.INVALID
    }

    private fun publish(): VestibuleState {
        state = VestibuleState(
            spec = VestibuleSpec(depthDp = depthDp, airChangePerHour = airChangePerHour),
            transition = transition,
            stagnant = stagnant,
        )
        return state
    }
}
