package io.legado.app.core.host.shelfhelix

import io.legado.app.core.host.shelfhelix.HelixSpec
import io.legado.app.core.host.shelfhelix.HelixState
import io.legado.app.core.host.shelfhelix.ShelfhelixEvent
import io.legado.app.core.host.shelfhelix.ShelfhelixMark
import io.legado.app.core.host.shelfhelix.ShelfhelixStage
import io.legado.app.core.host.shelfhelix.ShelfhelixStats
import kotlin.math.min

/**
 * 涡卷饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，螺距 / 卷数钳制、
 * 缠绕密度折算与纠缠判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① pitchMm 钳到 [2, 40]，越界计 clamped。
 * - ② turnCount 钳到 [1, 12]，越界计 clamped。
 * - ③ coilDensity = min(1, (1 − 螺距/40)×0.5 + 卷数/12×0.5)，钳到 [0, 1]。
 * - ④ coilDensity > 0.85 时 tangled=true，计 tangled。
 * - ⑤ 同距同卷幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / tangled）/ Empty（未设螺距）/ Failed。
 */
class ShelfhelixHost {

    private companion object {
        /** 螺距下限（毫米，判据①）。 */
        const val PITCH_MIN = 2f

        /** 螺距上限（毫米，判据①）。 */
        const val PITCH_MAX = 40f

        /** 螺距折算基准：40mm 时螺距项为 0（判据③）。 */
        const val PITCH_BASE = 40f

        /** 卷数下限（判据②）。 */
        const val TURN_MIN = 1

        /** 卷数上限（判据②）。 */
        const val TURN_MAX = 12

        /** 卷数折算基准：12 卷时卷数项为 1（判据③）。 */
        const val TURN_BASE = 12f

        /** 螺距项权重（判据③）。 */
        const val PITCH_WEIGHT = 0.5f

        /** 卷数项权重（判据③）。 */
        const val TURN_WEIGHT = 0.5f

        /** 缠绕密度下限（判据③）。 */
        const val DENSITY_MIN = 0f

        /** 缠绕密度上限（判据③）。 */
        const val DENSITY_MAX = 1f

        /** 纠缠闸门：密度严格大于 0.85 才计入（判据④）。 */
        const val TANGLE_GATE = 0.85f
    }

    /** 当前涡卷饰快照（不可变，外部只读）。 */
    var state: HelixState = HelixState(
        spec = HelixSpec(pitchMm = PITCH_MIN, turnCount = TURN_MIN),
        coilDensity = 0f,
        tangled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfhelixStage = ShelfhelixStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfhelixMark = ShelfhelixMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfhelixStats = ShelfhelixStats.Empty
        private set

    /** 当前螺距（已钳制）。 */
    private var pitch: Float = PITCH_MIN

    /** 当前卷数（已钳制）。 */
    private var turns: Int = TURN_MIN

    /** 是否已设螺距（判据⑥ Empty 口径）。 */
    private var pitchKnown: Boolean = false

    /** 当前纠缠标记（快照回读）。 */
    private var tangled: Boolean = false

    /** 当前缠绕密度（快照回读）。 */
    private var coilDensity: Float = 0f

    /** 上一条原始螺距；用于判据⑤幂等比对。 */
    private var rawPitch: Float? = null

    /** 上一条原始卷数；用于判据⑤幂等比对。 */
    private var rawTurns: Int? = null

    /** 降级置位：发生过 clamped / tangled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfhelixEvent): HelixState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfhelixEvent.SetPitch -> onSetPitch(event.p)
            is ShelfhelixEvent.SetTurns -> onSetTurns(event.n)
            ShelfhelixEvent.Reset -> onReset()
        }
    }

    private fun onSetPitch(p: Float): HelixState {
        if (stage == ShelfhelixStage.Failed) {
            return reject()
        }
        if (p.isNaN() || p.isInfinite()) {
            fail("螺距非有限值：$p")
            return state
        }
        pitchKnown = true

        // 判据⑤：连续同距同卷幂等，早退不改状态，避免重复累加纠缠 / 钳制计数。
        val idempotent = rawPitch != null && rawPitch == p && rawTurns != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfhelixMark.IDEMPOTENT
            return publish()
        }

        val clamped = p < PITCH_MIN || p > PITCH_MAX
        pitch = p.coerceIn(PITCH_MIN, PITCH_MAX)
        rawPitch = p

        recomputeDensity()
        // 纠缠由密度闸门判定：螺距事件只回读快照标记，不重复累计纠缠计数，避免同态双计。
        tangled = coilDensity > TANGLE_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfhelixMark.CLAMPED
        } else {
            lastMark = ShelfhelixMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTurns(n: Int): HelixState {
        if (stage == ShelfhelixStage.Failed) {
            return reject()
        }
        // 判据⑥：未设螺距时卷数上报被拒，快照保持 Empty。
        if (!pitchKnown) {
            return reject()
        }

        // 判据⑤：连续同卷同距幂等，早退不改状态。
        val idempotent = rawPitch != null && rawTurns != null && rawTurns == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfhelixMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TURN_MIN || n > TURN_MAX
        turns = n.coerceIn(TURN_MIN, TURN_MAX)
        rawTurns = n

        recomputeDensity()
        tangled = coilDensity > TANGLE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfhelixMark.CLAMPED
            }
            tangled -> {
                degraded = true
                stats = stats.copy(tangledCount = stats.tangledCount + 1)
                lastMark = ShelfhelixMark.TANGLED
            }
            else -> lastMark = ShelfhelixMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：缠绕密度 = min(1, (1 − 螺距/40)×0.5 + 卷数/12×0.5)，再钳到 [0, 1]。 */
    private fun recomputeDensity() {
        val pitchPart = (1 - pitch / PITCH_BASE) * PITCH_WEIGHT
        val turnPart = turns.toFloat() / TURN_BASE * TURN_WEIGHT
        val rawDensity = pitchPart + turnPart
        coilDensity = min(DENSITY_MAX, rawDensity.coerceIn(DENSITY_MIN, DENSITY_MAX))
    }

    private fun onReset(): HelixState {
        pitch = PITCH_MIN
        turns = TURN_MIN
        pitchKnown = false
        tangled = false
        coilDensity = 0f
        rawPitch = null
        rawTurns = null
        degraded = false
        stage = ShelfhelixStage.Empty
        reason = null
        lastMark = ShelfhelixMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfhelixStage.Failed) {
            return
        }
        stage = when {
            !pitchKnown -> ShelfhelixStage.Empty
            degraded -> ShelfhelixStage.Degraded
            else -> ShelfhelixStage.Ready
        }
    }

    private fun reject(): HelixState {
        lastMark = ShelfhelixMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfhelixStage.Failed
        lastMark = ShelfhelixMark.INVALID
    }

    private fun publish(): HelixState {
        state = HelixState(
            spec = HelixSpec(pitchMm = pitch, turnCount = turns),
            coilDensity = coilDensity,
            tangled = tangled,
        )
        return state
    }
}
