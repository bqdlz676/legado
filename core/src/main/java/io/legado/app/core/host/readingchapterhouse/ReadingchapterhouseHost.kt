package io.legado.app.core.host.readingchapterhouse

import kotlin.math.min

/**
 * 阅读议事厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座位数与议题时限
 * 钳制、议事效率折算与超时判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① seatCount 钳到 [3, 40]，越界计 clamped。
 * - ② sessionMinutes 钳到 [10, 240]，越界计 clamped。
 * - ③ efficiency = min(1, 座位/40×0.4 + (1 − 时限/240)×0.6)，钳到 [0, 1]。
 * - ④ sessionMinutes > 180 时 overtime=true，计 overtime。
 * - ⑤ 同座位同时限幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / overtime）/ Empty（未设座位）/ Failed。
 */
class ReadingchapterhouseHost {

    private companion object {
        /** 座位数下限（判据①）。 */
        const val SEAT_MIN = 3

        /** 座位数上限（判据①）。 */
        const val SEAT_MAX = 40

        /** 时限下限（判据②）。 */
        const val MIN_MIN = 10

        /** 时限上限（判据②）。 */
        const val MIN_MAX = 240

        /** 座位折算分母：满效率对应座位 40（判据③）。 */
        const val SEAT_BASE = 40f

        /** 时限折算分母：满效率对应时限 10 分钟口径（判据③）。 */
        const val MIN_BASE = 240f

        /** 座位权重（判据③）。 */
        const val SEAT_WEIGHT = 0.4f

        /** 时限权重（判据③）。 */
        const val MIN_WEIGHT = 0.6f

        /** 效率归一上限（判据③）。 */
        const val EFF_MAX = 1f

        /** 超时阈值：时限严格大于该值判超时（判据④）。 */
        const val OVERTIME_GATE = 180
    }

    /** 当前议事厅快照（不可变，外部只读）。 */
    var state: ChapterhouseState = ChapterhouseState(
        spec = ChapterhouseSpec(seatCount = SEAT_MIN, sessionMinutes = MIN_MIN),
        efficiency = 0f,
        overtime = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingchapterhouseStage = ReadingchapterhouseStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingchapterhouseMark = ReadingchapterhouseMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingchapterhouseStats = ReadingchapterhouseStats.Empty
        private set

    /** 当前座位数（已钳制）。 */
    private var seats: Int = SEAT_MIN

    /** 当前议题时限（已钳制）。 */
    private var minutes: Int = MIN_MIN

    /** 是否已设座位数（判据⑥ Empty 口径）。 */
    private var seatsKnown: Boolean = false

    /** 当前超时标记（快照回读）。 */
    private var overtime: Boolean = false

    /** 当前议事效率（快照回读）。 */
    private var efficiency: Float = 0f

    /** 上一条原始座位数；用于判据⑤幂等比对。 */
    private var rawSeats: Int? = null

    /** 上一条原始时限；用于判据⑤幂等比对。 */
    private var rawMinutes: Int? = null

    /** 降级置位：发生过 clamped / overtime 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingchapterhouseEvent): ChapterhouseState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingchapterhouseEvent.SetSeats -> onSetSeats(event.n)
            is ReadingchapterhouseEvent.SetMinutes -> onSetMinutes(event.m)
            ReadingchapterhouseEvent.Reset -> onReset()
        }
    }

    private fun onSetSeats(n: Int): ChapterhouseState {
        if (stage == ReadingchapterhouseStage.Failed) {
            return reject()
        }
        seatsKnown = true

        val clamped = n < SEAT_MIN || n > SEAT_MAX
        seats = n.coerceIn(SEAT_MIN, SEAT_MAX)
        // 判据⑤：另一维度未设时按本维度重复口径计幂等；已设则须两维都与上次原始入参一致。
        val idempotent = rawSeats != null && rawSeats == n && (rawMinutes == null || rawMinutes == minutes)
        rawSeats = n

        recomputeEfficiency()
        overtime = minutes > OVERTIME_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingchapterhouseMark.CLAMPED
            }
            overtime -> {
                // 超时归属时限维度：座位事件只回读标记，不重复累计 overtimeCount。
                degraded = true
                lastMark = ReadingchapterhouseMark.OVERTIME
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingchapterhouseMark.IDEMPOTENT
            }
            else -> lastMark = ReadingchapterhouseMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMinutes(m: Int): ChapterhouseState {
        if (stage == ReadingchapterhouseStage.Failed) {
            return reject()
        }
        // 判据⑥：未设座位时限上报被拒，快照保持 Empty。
        if (!seatsKnown) {
            return reject()
        }

        val clamped = m < MIN_MIN || m > MIN_MAX
        minutes = m.coerceIn(MIN_MIN, MIN_MAX)
        val idempotent = rawMinutes != null && rawMinutes == m && (rawSeats == null || rawSeats == seats)
        rawMinutes = m

        recomputeEfficiency()
        overtime = minutes > OVERTIME_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingchapterhouseMark.CLAMPED
            }
            overtime -> {
                degraded = true
                stats = stats.copy(overtimeCount = stats.overtimeCount + 1)
                lastMark = ReadingchapterhouseMark.OVERTIME
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingchapterhouseMark.IDEMPOTENT
            }
            else -> lastMark = ReadingchapterhouseMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ChapterhouseState {
        seats = SEAT_MIN
        minutes = MIN_MIN
        seatsKnown = false
        overtime = false
        efficiency = 0f
        rawSeats = null
        rawMinutes = null
        degraded = false
        stage = ReadingchapterhouseStage.Empty
        reason = null
        lastMark = ReadingchapterhouseMark.PLAIN
        return publish()
    }

    /** 判据③：效率 = min(1, 座位/40×0.4 + (1 − 时限/240)×0.6)，再钳到 [0, 1]。 */
    private fun recomputeEfficiency() {
        val seatRatio = seats.toFloat() / SEAT_BASE
        val minuteRatio = minutes.toFloat() / MIN_BASE
        val raw = seatRatio * SEAT_WEIGHT + (1f - minuteRatio) * MIN_WEIGHT
        efficiency = min(EFF_MAX, raw.coerceIn(0f, EFF_MAX))
    }

    private fun refreshStage() {
        if (stage == ReadingchapterhouseStage.Failed) {
            return
        }
        stage = when {
            !seatsKnown -> ReadingchapterhouseStage.Empty
            degraded -> ReadingchapterhouseStage.Degraded
            else -> ReadingchapterhouseStage.Ready
        }
    }

    private fun reject(): ChapterhouseState {
        lastMark = ReadingchapterhouseMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingchapterhouseStage.Failed
        lastMark = ReadingchapterhouseMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): ChapterhouseState {
        state = ChapterhouseState(
            spec = ChapterhouseSpec(seatCount = seats, sessionMinutes = minutes),
            efficiency = efficiency,
            overtime = overtime,
        )
        return state
    }
}
