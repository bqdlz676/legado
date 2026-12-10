package io.legado.app.core.host.booktassel

import io.legado.app.core.host.booktassel.BooktasselEvent
import io.legado.app.core.host.booktassel.BooktasselMark
import io.legado.app.core.host.booktassel.BooktasselStage
import io.legado.app.core.host.booktassel.BooktasselStats
import io.legado.app.core.host.booktassel.TasselSpec
import io.legado.app.core.host.booktassel.TasselState
import kotlin.math.ceil

/**
 * 书签穗状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，穗长钳制、股数派生与
 * 相位回绕收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① lengthCm 钳到 [2, 12] cm，越界计 clamped。
 * - ② strandCount = ceil(lengthCm)，钳到 [2, 12]。
 * - ③ Swing 累加 phase 并回绕到 [0, 1)，delta ≤ 0 被拒计 rejected。
 * - ④ 丝股 > 8 且穗长 > 10 时 tangled=true，计 tangled。
 * - ⑤ 连续相同 lengthCm 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / tangled）/ Empty（未设穗长）/ Failed。
 */
class BooktasselHost {

    private companion object {
        /** 穗长下限 cm（判据①）。 */
        const val LENGTH_MIN = 2f

        /** 穗长上限 cm（判据①）。 */
        const val LENGTH_MAX = 12f

        /** 股数下限（判据②）。 */
        const val STRAND_MIN = 2

        /** 股数上限（判据②）。 */
        const val STRAND_MAX = 12

        /** 纠缠股数阈值（判据④）。 */
        const val TANGLED_STRANDS = 8

        /** 纠缠穗长阈值 cm（判据④）。 */
        const val TANGLED_LENGTH = 10f
    }

    /** 当前书签穗快照（不可变，外部只读）。 */
    var state: TasselState = TasselState(TasselSpec(strandCount = 0, lengthCm = 0f), phase = 0f, tangled = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BooktasselStage = BooktasselStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BooktasselMark = BooktasselMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BooktasselStats = BooktasselStats.Empty
        private set

    /** 当前穗长 cm；null 表示未设穗长（Empty）。 */
    private var lengthCm: Float? = null

    /** 当前摆动相位，回绕到 [0, 1)。 */
    private var phase: Float = 0f

    /** 当前是否纠缠。 */
    private var tangled: Boolean = false

    /** 上一次 SetLength 的原始入参；相邻相同即幂等（判据⑤）。 */
    private var lastRawLength: Float? = null

    /** 降级置位：发生过 clamped / tangled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；统一收口分派，外部不直接改内部穗规格，钳制与相位回绕口径只此一处。 */
    fun dispatch(event: BooktasselEvent): TasselState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BooktasselEvent.SetLength -> onSetLength(event.v)
            is BooktasselEvent.Swing -> onSwing(event.delta)
            is BooktasselEvent.Reset -> onReset()
        }
    }

    private fun onSetLength(raw: Float): TasselState {
        if (stage == BooktasselStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("穗长含非有限浮点值：$raw")
            return state
        }
        val previous = lastRawLength
        if (previous != null && raw == previous) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = BooktasselMark.IDEMPOTENT
            return publish()
        }
        val clamped = raw < LENGTH_MIN || raw > LENGTH_MAX
        val normalized = raw.coerceIn(LENGTH_MIN, LENGTH_MAX)
        val strandCount = ceil(normalized).toInt().coerceIn(STRAND_MIN, STRAND_MAX)
        tangled = strandCount > TANGLED_STRANDS && normalized > TANGLED_LENGTH
        lengthCm = normalized
        lastRawLength = raw
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (tangled) {
            degraded = true
            stats = stats.copy(tangledCount = stats.tangledCount + 1)
        }
        lastMark = when {
            tangled -> BooktasselMark.TANGLED
            clamped -> BooktasselMark.CLAMPED
            else -> BooktasselMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSwing(delta: Float): TasselState {
        if (stage == BooktasselStage.Failed) {
            return reject()
        }
        if (delta.isNaN() || delta.isInfinite()) {
            fail("摆动增量含非有限浮点值：$delta")
            return state
        }
        if (delta <= 0f) {
            return reject()
        }
        phase = wrap(phase + delta)
        lastMark = BooktasselMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): TasselState {
        lengthCm = null
        phase = 0f
        tangled = false
        lastRawLength = null
        degraded = false
        stage = BooktasselStage.Empty
        reason = null
        lastMark = BooktasselMark.PLAIN
        return publish()
    }

    /** 相位回绕到 [0, 1)；先按 1 取模，负值再补一圈（判据③）。 */
    private fun wrap(value: Float): Float {
        var wrapped = value % 1f
        if (wrapped < 0f) {
            wrapped += 1f
        }
        return wrapped
    }

    private fun refreshStage() {
        if (stage == BooktasselStage.Failed) {
            return
        }
        stage = when {
            lengthCm == null -> BooktasselStage.Empty
            degraded -> BooktasselStage.Degraded
            else -> BooktasselStage.Ready
        }
    }

    private fun reject(): TasselState {
        lastMark = BooktasselMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = BooktasselStage.Failed
        lastMark = BooktasselMark.INVALID
    }

    private fun publish(): TasselState {
        val currentLength = lengthCm
        val strand = if (currentLength == null) {
            0
        } else {
            ceil(currentLength).toInt().coerceIn(STRAND_MIN, STRAND_MAX)
        }
        val spec = TasselSpec(strandCount = strand, lengthCm = currentLength ?: 0f)
        state = TasselState(spec = spec, phase = phase, tangled = tangled)
        return state
    }
}
