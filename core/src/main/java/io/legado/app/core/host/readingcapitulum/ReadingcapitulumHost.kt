package io.legado.app.core.host.readingcapitulum

import io.legado.app.core.host.readingcapitulum.CapitulumSpec
import io.legado.app.core.host.readingcapitulum.CapitulumState
import io.legado.app.core.host.readingcapitulum.ReadingcapitulumEvent
import io.legado.app.core.host.readingcapitulum.ReadingcapitulumMark
import io.legado.app.core.host.readingcapitulum.ReadingcapitulumStage
import io.legado.app.core.host.readingcapitulum.ReadingcapitulumStats
import kotlin.math.min

/**
 * 议事厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，环数 / 时长钳制、
 * 定议折算与僵持判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① seatRings 钳到 [1, 8]，越界计 clamped。
 * - ② sessionMinutes 钳到 [15, 240]，越界计 clamped。
 * - ③ consensus = min(1, (8-环)/7×0.5 + 时长/240×0.5)，钳到 [0, 1]。
 * - ④ sessionMinutes > 180 时 deadlock=true，计 deadlock。
 * - ⑤ 同环数同时长幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / deadlock）/ Empty（未设座次）/ Failed。
 *
 * 预留说明：本包两字段恒为 Int，不存在 NaN / 无穷大入口；[fail] / INVALID / Failed
 * 为对齐三包四态契约的预留收口，当前公共事件不可达，后续若接入浮点事件须先补有限值校验。
 */
class ReadingcapitulumHost {

    private companion object {
        /** 座次环数下限（判据①）。 */
        const val RINGS_MIN = 1

        /** 座次环数上限（判据①）。 */
        const val RINGS_MAX = 8

        /** 环数折算基准：8 环时环数项为 0（判据③）。 */
        const val RINGS_BASE = 8f

        /** 环数归一跨度：8 到 1 差 7（判据③）。 */
        const val RINGS_SPAN = 7f

        /** 环数项权重（判据③）。 */
        const val RINGS_WEIGHT = 0.5f

        /** 议事时长下限（分钟，判据②）。 */
        const val MINUTES_MIN = 15

        /** 议事时长上限（分钟，判据②）。 */
        const val MINUTES_MAX = 240

        /** 时长折算基准：240 分钟时时长期为满幅（判据③）。 */
        const val MINUTES_BASE = 240f

        /** 时长项权重（判据③）。 */
        const val MINUTES_WEIGHT = 0.5f

        /** 定议归一下限（判据③）。 */
        const val CONSENSUS_MIN = 0f

        /** 定议归一上限（判据③）。 */
        const val CONSENSUS_MAX = 1f

        /** 僵持闸门：时长严格大于 180 分钟才判僵持（判据④）。 */
        const val DEADLOCK_GATE = 180
    }

    /** 当前议事厅快照（不可变，外部只读）。 */
    var state: CapitulumState = CapitulumState(
        spec = CapitulumSpec(seatRings = RINGS_MIN, sessionMinutes = MINUTES_MIN),
        consensus = 0f,
        deadlock = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcapitulumStage = ReadingcapitulumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcapitulumMark = ReadingcapitulumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcapitulumStats = ReadingcapitulumStats.Empty
        private set

    /** 当前座次环数（已钳制）。 */
    private var rings: Int = RINGS_MIN

    /** 当前议事时长（已钳制，分钟）。 */
    private var minutes: Int = MINUTES_MIN

    /** 是否已设座次（判据⑥ Empty 口径）。 */
    private var ringsKnown: Boolean = false

    /** 是否已设时长；未设前不触发僵持标记，避免空数据误报。 */
    private var minutesKnown: Boolean = false

    /** 当前僵持标记（快照回读）。 */
    private var deadlock: Boolean = false

    /** 当前定议效率（快照回读）。 */
    private var consensus: Float = 0f

    /** 上一条原始环数；用于判据⑤幂等比对。 */
    private var rawRings: Int? = null

    /** 上一条原始时长；用于判据⑤幂等比对。 */
    private var rawMinutes: Int? = null

    /** 降级置位：发生过 clamped / deadlock 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcapitulumEvent): CapitulumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcapitulumEvent.SetRings -> onSetRings(event.n)
            is ReadingcapitulumEvent.SetMinutes -> onSetMinutes(event.n)
            ReadingcapitulumEvent.Reset -> onReset()
        }
    }

    private fun onSetRings(n: Int): CapitulumState {
        if (stage == ReadingcapitulumStage.Failed) {
            return reject()
        }
        ringsKnown = true

        // 判据⑤：连续同环数同时长幂等，早退不改状态，避免重复累加僵持 / 钳制计数。
        val idempotent = rawRings != null && rawRings == n && rawMinutes != null && rawMinutes == minutes
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcapitulumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < RINGS_MIN || n > RINGS_MAX
        rings = n.coerceIn(RINGS_MIN, RINGS_MAX)
        rawRings = n
        // 时长尚未上报时不得用占位 0 充当原始分钟，否则首条时长被误判幂等而漏计钳制。

        recomputeConsensus()
        // 僵持由时长闸门判定；环数事件只回读快照标记，不重复累计僵持计数，避免同态双计。
        deadlock = minutesKnown && minutes > DEADLOCK_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcapitulumMark.CLAMPED
            }
            deadlock -> {
                degraded = true
                stats = stats.copy(deadlockCount = stats.deadlockCount + 1)
                lastMark = ReadingcapitulumMark.DEADLOCK
            }
            else -> lastMark = ReadingcapitulumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMinutes(n: Int): CapitulumState {
        if (stage == ReadingcapitulumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设座次时时长上报被拒，快照保持 Empty。
        if (!ringsKnown) {
            return reject()
        }
        minutesKnown = true

        // 判据⑤：连续同时长同环数幂等，早退不改状态。
        val idempotent = rawMinutes != null && rawMinutes == n && rawRings != null && rawRings == rings
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcapitulumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < MINUTES_MIN || n > MINUTES_MAX
        minutes = n.coerceIn(MINUTES_MIN, MINUTES_MAX)
        rawMinutes = n

        recomputeConsensus()
        deadlock = minutes > DEADLOCK_GATE
        // 钳制与僵持为两条独立支路：同时命中时各自落账，互不抢占。
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (deadlock) {
            degraded = true
            stats = stats.copy(deadlockCount = stats.deadlockCount + 1)
        }
        lastMark = when {
            clamped -> ReadingcapitulumMark.CLAMPED
            deadlock -> ReadingcapitulumMark.DEADLOCK
            else -> ReadingcapitulumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：定议 = min(1, (8-环)/7×0.5 + 时长/240×0.5)，再钳到 [0, 1]。 */
    private fun recomputeConsensus() {
        val ringsPart = (RINGS_BASE - rings.toFloat()) / RINGS_SPAN * RINGS_WEIGHT
        val minutesPart = minutes.toFloat() / MINUTES_BASE * MINUTES_WEIGHT
        val rawConsensus = ringsPart + minutesPart
        consensus = min(CONSENSUS_MAX, rawConsensus.coerceIn(CONSENSUS_MIN, CONSENSUS_MAX))
    }

    private fun onReset(): CapitulumState {
        rings = RINGS_MIN
        minutes = MINUTES_MIN
        ringsKnown = false
        minutesKnown = false
        deadlock = false
        consensus = 0f
        rawRings = null
        rawMinutes = null
        degraded = false
        stage = ReadingcapitulumStage.Empty
        reason = null
        lastMark = ReadingcapitulumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingcapitulumStage.Failed) {
            return
        }
        stage = when {
            !ringsKnown -> ReadingcapitulumStage.Empty
            degraded -> ReadingcapitulumStage.Degraded
            else -> ReadingcapitulumStage.Ready
        }
    }

    private fun reject(): CapitulumState {
        lastMark = ReadingcapitulumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包字段恒为 Int，当前无公共输入可达；激活前须先补有限值校验。
        reason = reasonText
        stage = ReadingcapitulumStage.Failed
        lastMark = ReadingcapitulumMark.INVALID
    }

    private fun publish(): CapitulumState {
        state = CapitulumState(
            spec = CapitulumSpec(seatRings = rings, sessionMinutes = minutes),
            consensus = consensus,
            deadlock = deadlock,
        )
        return state
    }
}
