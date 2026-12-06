package io.legado.app.core.host.readingphrontisterion

import io.legado.app.core.host.readingphrontisterion.PhrontisterionSpec
import io.legado.app.core.host.readingphrontisterion.PhrontisterionState
import io.legado.app.core.host.readingphrontisterion.ReadingphrontisterionEvent
import io.legado.app.core.host.readingphrontisterion.ReadingphrontisterionMark
import io.legado.app.core.host.readingphrontisterion.ReadingphrontisterionStage
import io.legado.app.core.host.readingphrontisterion.ReadingphrontisterionStats
import kotlin.math.min

/**
 * 思辨室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，坐席 / 时段钳制、
 * 专注深度折算与昏沉判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① seats 钳到 [1, 40]，越界计 clamped。
 * - ② quietHours 钳到 [0, 10]，越界计 clamped。
 * - ③ focus = min(1, (40-席)/39×0.4 + 时/10×0.6)，钳到 [0, 1]。
 * - ④ quietHours > 8 时 drowsy=true，计 drowsy。
 * - ⑤ 同席同时段幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / drowsy）/ Empty（未设坐席）/ Failed。
 */
class ReadingphrontisterionHost {

    private companion object {
        /** 坐席数下限（判据①）。 */
        const val SEAT_MIN = 1

        /** 坐席数上限（判据①）。 */
        const val SEAT_MAX = 40

        /** 坐席折算跨度：40 席时坐席项分子为 0，1 席时分子为 39（判据③）。 */
        const val SEAT_SPAN = 39f

        /** 坐席项权重（判据③）。 */
        const val SEAT_WEIGHT = 0.4f

        /** 沉思时段下限（判据②）。 */
        const val HOUR_MIN = 0

        /** 沉思时段上限（判据②）。 */
        const val HOUR_MAX = 10

        /** 时段折算基准：10 小时时时段项为 1（判据③）。 */
        const val HOUR_BASE = 10f

        /** 时段项权重（判据③）。 */
        const val HOUR_WEIGHT = 0.6f

        /** 专注归一下限（判据③）。 */
        const val FOCUS_MIN = 0f

        /** 专注归一上限（判据③）。 */
        const val FOCUS_MAX = 1f

        /** 昏沉闸门：沉思时段严格大于 8 小时才计入（判据④）。 */
        const val DROWSY_GATE = 8
    }

    /** 当前思辨室快照（不可变，外部只读）。 */
    var state: PhrontisterionState = PhrontisterionState(
        spec = PhrontisterionSpec(seats = SEAT_MIN, quietHours = HOUR_MIN),
        focus = 0f,
        drowsy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingphrontisterionStage = ReadingphrontisterionStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingphrontisterionMark = ReadingphrontisterionMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingphrontisterionStats = ReadingphrontisterionStats.Empty
        private set

    /** 当前坐席数（已钳制）。 */
    private var seats: Int = SEAT_MIN

    /** 当前沉思时段（已钳制）。 */
    private var hours: Int = HOUR_MIN

    /** 是否已设坐席（判据⑥ Empty 口径）。 */
    private var seatsKnown: Boolean = false

    /** 是否已设时段；未设前不触发昏沉标记，避免空数据误报。 */
    private var hoursKnown: Boolean = false

    /** 当前昏沉标记（快照回读）。 */
    private var drowsy: Boolean = false

    /** 当前专注深度（快照回读）。 */
    private var focus: Float = 0f

    /** 上一条原始坐席数；用于判据⑤幂等比对。 */
    private var rawSeats: Int? = null

    /** 上一条原始时段；用于判据⑤幂等比对。 */
    private var rawHours: Int? = null

    /** 降级置位：发生过 clamped / drowsy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingphrontisterionEvent): PhrontisterionState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingphrontisterionEvent.SetSeats -> onSetSeats(event.n)
            is ReadingphrontisterionEvent.SetQuiet -> onSetQuiet(event.h)
            ReadingphrontisterionEvent.Reset -> onReset()
        }
    }

    private fun onSetSeats(n: Int): PhrontisterionState {
        if (stage == ReadingphrontisterionStage.Failed) {
            return reject()
        }
        seatsKnown = true

        // 判据⑤：连续同席同时段幂等，早退不改状态，避免重复累加昏沉 / 钳制计数。
        val idempotent = rawSeats != null && rawSeats == n && rawHours != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingphrontisterionMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SEAT_MIN || n > SEAT_MAX
        seats = n.coerceIn(SEAT_MIN, SEAT_MAX)
        rawSeats = n
        rawHours = hours

        recomputeFocus()
        // 昏沉由时段闸门判定；坐席事件只回读快照标记，不重复累计昏沉计数，避免同态双计。
        drowsy = hours > DROWSY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingphrontisterionMark.CLAMPED
            }
            drowsy -> {
                degraded = true
                stats = stats.copy(drowsyCount = stats.drowsyCount + 1)
                lastMark = ReadingphrontisterionMark.DROWSY
            }
            else -> lastMark = ReadingphrontisterionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetQuiet(h: Int): PhrontisterionState {
        if (stage == ReadingphrontisterionStage.Failed) {
            return reject()
        }
        // 判据⑥：未设坐席时时段上报被拒，快照保持 Empty。
        if (!seatsKnown) {
            return reject()
        }
        hoursKnown = true

        // 判据⑤：连续同时段同席幂等，早退不改状态。
        val idempotent = rawSeats != null && rawHours != null && rawHours == h
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingphrontisterionMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < HOUR_MIN || h > HOUR_MAX
        hours = h.coerceIn(HOUR_MIN, HOUR_MAX)
        rawHours = h

        recomputeFocus()
        drowsy = hours > DROWSY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingphrontisterionMark.CLAMPED
            }
            drowsy -> {
                degraded = true
                stats = stats.copy(drowsyCount = stats.drowsyCount + 1)
                lastMark = ReadingphrontisterionMark.DROWSY
            }
            else -> lastMark = ReadingphrontisterionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：专注 = min(1, (40-席)/39×0.4 + 时/10×0.6)，再钳到 [0, 1]。 */
    private fun recomputeFocus() {
        val seatPart = (SEAT_MAX.toFloat() - seats.toFloat()) / SEAT_SPAN * SEAT_WEIGHT
        val hourPart = hours.toFloat() / HOUR_BASE * HOUR_WEIGHT
        val rawFocus = seatPart + hourPart
        focus = min(FOCUS_MAX, rawFocus.coerceIn(FOCUS_MIN, FOCUS_MAX))
    }

    private fun onReset(): PhrontisterionState {
        seats = SEAT_MIN
        hours = HOUR_MIN
        seatsKnown = false
        hoursKnown = false
        drowsy = false
        focus = 0f
        rawSeats = null
        rawHours = null
        degraded = false
        stage = ReadingphrontisterionStage.Empty
        reason = null
        lastMark = ReadingphrontisterionMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingphrontisterionStage.Failed) {
            return
        }
        stage = when {
            !seatsKnown -> ReadingphrontisterionStage.Empty
            degraded -> ReadingphrontisterionStage.Degraded
            else -> ReadingphrontisterionStage.Ready
        }
    }

    private fun reject(): PhrontisterionState {
        lastMark = ReadingphrontisterionMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ReadingphrontisterionStage.Failed
        lastMark = ReadingphrontisterionMark.INVALID
    }

    private fun publish(): PhrontisterionState {
        state = PhrontisterionState(
            spec = PhrontisterionSpec(seats = seats, quietHours = hours),
            focus = focus,
            drowsy = drowsy,
        )
        return state
    }
}
