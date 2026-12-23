package io.legado.app.core.host.readingrefectory

import io.legado.app.core.host.readingrefectory.ReadingrefectoryEvent
import io.legado.app.core.host.readingrefectory.ReadingrefectoryMark
import io.legado.app.core.host.readingrefectory.ReadingrefectoryStage
import io.legado.app.core.host.readingrefectory.ReadingrefectoryStats
import io.legado.app.core.host.readingrefectory.RefectorySpec
import io.legado.app.core.host.readingrefectory.RefectoryState
import kotlin.math.min

/**
 * 阅读膳堂状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座数 / 翻台钳制、
 * 续航折算与翻台紧判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① seatCount 钳到 [4, 60]，越界计 clamped。
 * - ② tableTurnover 钳到 [1, 8]，越界计 clamped。
 * - ③ endurance = min(1, 座数/60 × 0.6 + (8 − 翻台)/7.0 × 0.4)，钳到 [0, 1]。
 * - ④ tableTurnover >= 7 时 pressed=true，计 pressed。
 * - ⑤ 同座同台幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / pressed）/ Empty（未设座数）/ Failed。
 */
class ReadingrefectoryHost {

    private companion object {
        /** 座数下限（判据①）。 */
        const val SEAT_MIN = 4

        /** 座数上限（判据①）。 */
        const val SEAT_MAX = 60

        /** 翻台次数下限（判据②）。 */
        const val TURN_MIN = 1

        /** 翻台次数上限（判据②）。 */
        const val TURN_MAX = 8

        /** 座数满档除数（判据③）。 */
        const val SEAT_BASE = 60

        /** 翻台空档除数：8 − 翻台后除以 7.0（判据③）。 */
        const val TURN_DIV = 7.0f

        /** 座数项权重（判据③）。 */
        const val SEAT_WEIGHT = 0.6f

        /** 翻台项权重（判据③）。 */
        const val TURN_WEIGHT = 0.4f

        /** 续航度下限（判据③）。 */
        const val ENDURANCE_MIN = 0f

        /** 续航度上限（判据③）。 */
        const val ENDURANCE_MAX = 1f

        /** 翻台紧闸门：翻台次数 >= 7 即判紧（判据④，含等号）。 */
        const val PRESS_GATE = 7
    }

    /** 当前膳堂快照（不可变，外部只读）。 */
    var state: RefectoryState = RefectoryState(
        spec = RefectorySpec(seatCount = SEAT_MIN, tableTurnover = TURN_MIN),
        endurance = 0f,
        pressed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingrefectoryStage = ReadingrefectoryStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingrefectoryMark = ReadingrefectoryMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingrefectoryStats = ReadingrefectoryStats.Empty
        private set

    /** 当前座数（已钳制）。 */
    private var seats: Int = SEAT_MIN

    /** 当前翻台次数（已钳制）。 */
    private var turnover: Int = TURN_MIN

    /** 是否已设座数（判据⑥ Empty 口径）。 */
    private var seatsKnown: Boolean = false

    /** 是否已设翻台；未设前不触发翻台紧标记，避免空数据误报。 */
    private var turnoverKnown: Boolean = false

    /** 当前翻台紧标记（快照回读）。 */
    private var pressed: Boolean = false

    /** 当前续航度（快照回读）。 */
    private var endurance: Float = 0f

    /** 上一条原始座数；用于判据⑤幂等比对。 */
    private var rawSeats: Int? = null

    /** 上一条原始翻台次数；用于判据⑤幂等比对。 */
    private var rawTurnover: Int? = null

    /** 降级置位：发生过 clamped / pressed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingrefectoryEvent): RefectoryState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingrefectoryEvent.SetSeats -> onSetSeats(event.n)
            is ReadingrefectoryEvent.SetTurnover -> onSetTurnover(event.t)
            ReadingrefectoryEvent.Reset -> onReset()
        }
    }

    private fun onSetSeats(n: Int): RefectoryState {
        if (stage == ReadingrefectoryStage.Failed) {
            return reject()
        }
        seatsKnown = true

        // 判据⑤：连续同座同台幂等，早退不改状态，避免重复累加翻台紧 / 钳制计数。
        val idempotent = rawSeats != null && rawSeats == n && rawTurnover != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingrefectoryMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SEAT_MIN || n > SEAT_MAX
        seats = n.coerceIn(SEAT_MIN, SEAT_MAX)
        rawSeats = n

        recomputeEndurance()
        // 翻台紧由翻台闸门共同判定：座数事件只回读快照标记，不重复累计翻台紧计数，避免同态双计。
        pressed = turnoverKnown && turnover >= PRESS_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingrefectoryMark.CLAMPED
        } else {
            lastMark = ReadingrefectoryMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTurnover(t: Int): RefectoryState {
        if (stage == ReadingrefectoryStage.Failed) {
            return reject()
        }
        // 判据⑥：未设座数时翻台上报被拒，快照保持 Empty。
        if (!seatsKnown) {
            return reject()
        }

        // 判据⑤：连续同台同座幂等，早退不改状态。
        val idempotent = rawSeats != null && rawTurnover != null && rawTurnover == t
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingrefectoryMark.IDEMPOTENT
            return publish()
        }

        val clamped = t < TURN_MIN || t > TURN_MAX
        turnover = t.coerceIn(TURN_MIN, TURN_MAX)
        rawTurnover = t
        turnoverKnown = true

        recomputeEndurance()
        pressed = turnover >= PRESS_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingrefectoryMark.CLAMPED
            }
            pressed -> {
                degraded = true
                stats = stats.copy(pressedCount = stats.pressedCount + 1)
                lastMark = ReadingrefectoryMark.PRESSED
            }
            else -> lastMark = ReadingrefectoryMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：座数项 ×0.6 + 翻台项 (8−翻台)/7.0×0.4，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeEndurance() {
        val seatPart = seats.toFloat() / SEAT_BASE * SEAT_WEIGHT
        val turnoverPart = (TURN_MAX - turnover).toFloat() / TURN_DIV * TURN_WEIGHT
        val rawEndurance = seatPart + turnoverPart
        endurance = min(ENDURANCE_MAX, rawEndurance.coerceIn(ENDURANCE_MIN, ENDURANCE_MAX))
    }

    private fun onReset(): RefectoryState {
        seats = SEAT_MIN
        turnover = TURN_MIN
        seatsKnown = false
        turnoverKnown = false
        pressed = false
        endurance = 0f
        rawSeats = null
        rawTurnover = null
        degraded = false
        stage = ReadingrefectoryStage.Empty
        reason = null
        lastMark = ReadingrefectoryMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingrefectoryStage.Failed) {
            return
        }
        stage = when {
            !seatsKnown -> ReadingrefectoryStage.Empty
            degraded -> ReadingrefectoryStage.Degraded
            else -> ReadingrefectoryStage.Ready
        }
    }

    private fun reject(): RefectoryState {
        lastMark = ReadingrefectoryMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): RefectoryState {
        state = RefectoryState(
            spec = RefectorySpec(seatCount = seats, tableTurnover = turnover),
            endurance = endurance,
            pressed = pressed,
        )
        return state
    }
}
