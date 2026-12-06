package io.legado.app.core.host.readingambulacrum

import io.legado.app.core.host.readingambulacrum.AmbulacrumSpec
import io.legado.app.core.host.readingambulacrum.AmbulacrumState
import io.legado.app.core.host.readingambulacrum.ReadingambulacrumEvent
import io.legado.app.core.host.readingambulacrum.ReadingambulacrumMark
import io.legado.app.core.host.readingambulacrum.ReadingambulacrumStage
import io.legado.app.core.host.readingambulacrum.ReadingambulacrumStats
import kotlin.math.min

/**
 * 廊段通行状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，廊段数 / 转角节点
 * 钳制、回廊流畅度折算与淤塞判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：
 * 不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bays 钳到 [1, 80]，越界计 clamped。
 * - ② turnNodes 钳到 [0, 16]，越界计 clamped。
 * - ③ flow = min(1, 廊段数/80×0.55 + (16−转角数)/16×0.45)，钳到 [0, 1]。
 * - ④ turnNodes > 12 时 congested=true，计 congested。
 * - ⑤ 同廊段同转角幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / congested）/ Empty（未设廊段）/ Failed。
 */
class ReadingambulacrumHost {

    private companion object {
        /** 廊段数下限（判据①）。 */
        const val BAYS_MIN = 1

        /** 廊段数上限（判据①）。 */
        const val BAYS_MAX = 80

        /** 廊段项权重（判据③）。 */
        const val BAYS_WEIGHT = 0.55f

        /** 转角节点数下限（判据②）。 */
        const val TURNS_MIN = 0

        /** 转角节点数上限（判据②）。 */
        const val TURNS_MAX = 16

        /** 转角项权重（判据③）。 */
        const val TURNS_WEIGHT = 0.45f

        /** 流畅度归一下限（判据③）。 */
        const val FLOW_MIN = 0f

        /** 流畅度归一上限（判据③）。 */
        const val FLOW_MAX = 1f

        /** 淤塞闸门：转角节点数严格大于 12 才判淤塞（判据④）。 */
        const val CONGESTED_GATE = 12
    }

    /** 当前廊段快照（不可变，外部只读）。 */
    var state: AmbulacrumState = AmbulacrumState(
        spec = AmbulacrumSpec(bays = BAYS_MIN, turnNodes = TURNS_MIN),
        flow = 0f,
        congested = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingambulacrumStage = ReadingambulacrumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingambulacrumMark = ReadingambulacrumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingambulacrumStats = ReadingambulacrumStats.Empty
        private set

    /** 当前廊段数（已钳制）。 */
    private var bays: Int = BAYS_MIN

    /** 当前转角节点数（已钳制）。 */
    private var turns: Int = TURNS_MIN

    /** 是否已设廊段（判据⑥ Empty 口径）。 */
    private var baysKnown: Boolean = false

    /** 是否已设转角；未设前不触发淤塞标记，避免空数据误报。 */
    private var turnsKnown: Boolean = false

    /** 当前淤塞标记（快照回读）。 */
    private var congested: Boolean = false

    /** 当前回廊流畅度（快照回读）。 */
    private var flow: Float = 0f

    /** 上一条原始廊段数；用于判据⑤幂等比对。 */
    private var rawBays: Int? = null

    /** 上一条原始转角数；用于判据⑤幂等比对。 */
    private var rawTurns: Int? = null

    /** 降级置位：发生过 clamped / congested 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingambulacrumEvent): AmbulacrumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingambulacrumEvent.SetBays -> onSetBays(event.n)
            is ReadingambulacrumEvent.SetTurns -> onSetTurns(event.n)
            ReadingambulacrumEvent.Reset -> onReset()
        }
    }

    private fun onSetBays(n: Int): AmbulacrumState {
        if (stage == ReadingambulacrumStage.Failed) {
            return reject()
        }
        baysKnown = true

        // 判据⑤：连续同廊段同转角幂等，早退不改状态，避免重复累加淤塞 / 钳制计数。
        val idempotent = rawBays != null && rawBays == n &&
            rawTurns != null && rawTurns == turns
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingambulacrumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BAYS_MIN || n > BAYS_MAX
        bays = n.coerceIn(BAYS_MIN, BAYS_MAX)
        rawBays = n
        rawTurns = turns

        recomputeFlow()
        // 淤塞由转角闸门判定；廊段事件只回读快照标记，不重复累计淤塞计数，避免同态双计。
        congested = turnsKnown && turns > CONGESTED_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingambulacrumMark.CLAMPED
            }
            congested -> {
                degraded = true
                stats = stats.copy(congestedCount = stats.congestedCount + 1)
                lastMark = ReadingambulacrumMark.CONGESTED
            }
            else -> lastMark = ReadingambulacrumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTurns(n: Int): AmbulacrumState {
        if (stage == ReadingambulacrumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设廊段时转角上报被拒，快照保持 Empty。
        if (!baysKnown) {
            return reject()
        }

        // 判据⑤：连续同转角同廊段幂等，早退不改状态。
        val idempotent = rawBays != null && rawTurns != null && rawTurns == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingambulacrumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TURNS_MIN || n > TURNS_MAX
        turns = n.coerceIn(TURNS_MIN, TURNS_MAX)
        turnsKnown = true
        rawTurns = n

        recomputeFlow()
        congested = turns > CONGESTED_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingambulacrumMark.CLAMPED
        } else if (congested) {
            degraded = true
            stats = stats.copy(congestedCount = stats.congestedCount + 1)
            lastMark = ReadingambulacrumMark.CONGESTED
        } else {
            lastMark = ReadingambulacrumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：流畅度 = min(1, 廊段/80×0.55 + (16−转角)/16×0.45)，再钳到 [0, 1]。 */
    private fun recomputeFlow() {
        val baysPart = bays.toFloat() / BAYS_MAX.toFloat() * BAYS_WEIGHT
        val turnsPart = (TURNS_MAX - turns).toFloat() / TURNS_MAX.toFloat() * TURNS_WEIGHT
        val rawFlow = baysPart + turnsPart
        flow = min(FLOW_MAX, rawFlow.coerceIn(FLOW_MIN, FLOW_MAX))
    }

    private fun onReset(): AmbulacrumState {
        bays = BAYS_MIN
        turns = TURNS_MIN
        baysKnown = false
        turnsKnown = false
        congested = false
        flow = 0f
        rawBays = null
        rawTurns = null
        degraded = false
        stage = ReadingambulacrumStage.Empty
        reason = null
        lastMark = ReadingambulacrumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingambulacrumStage.Failed) {
            return
        }
        stage = when {
            !baysKnown -> ReadingambulacrumStage.Empty
            degraded -> ReadingambulacrumStage.Degraded
            else -> ReadingambulacrumStage.Ready
        }
    }

    private fun reject(): AmbulacrumState {
        lastMark = ReadingambulacrumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): AmbulacrumState {
        state = AmbulacrumState(
            spec = AmbulacrumSpec(bays = bays, turnNodes = turns),
            flow = flow,
            congested = congested,
        )
        return state
    }
}
