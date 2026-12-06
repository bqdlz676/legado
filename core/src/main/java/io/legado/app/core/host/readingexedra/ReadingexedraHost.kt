package io.legado.app.core.host.readingexedra

import io.legado.app.core.host.readingexedra.ExedraSpec
import io.legado.app.core.host.readingexedra.ExedraState
import io.legado.app.core.host.readingexedra.ReadingexedraEvent
import io.legado.app.core.host.readingexedra.ReadingexedraMark
import io.legado.app.core.host.readingexedra.ReadingexedraStage
import io.legado.app.core.host.readingexedra.ReadingexedraStats
import kotlin.math.min

/**
 * 阅读半圆座谈室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座位数 / 进深钳制、
 * 私密度折算与串音判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① seatCount 钳到 [2, 24]，越界计 clamped。
 * - ② alcoveDepthMm 钳到 [300, 3000]，越界计 clamped。
 * - ③ privacy = min(1, 座位/24×0.4 + 进深/3000×0.6)，钳到 [0, 1]。
 * - ④ alcoveDepthMm < 500 时 crosstalk=true，计 crosstalk。
 * - ⑤ 同座位同进深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / crosstalk）/ Empty（未设座位）/ Failed。
 */
class ReadingexedraHost {

    private companion object {
        /** 座位数下限（判据①）。 */
        const val SEAT_MIN = 2

        /** 座位数上限（判据①）。 */
        const val SEAT_MAX = 24

        /** 座位数折算基准：24 座时座位项为 1（判据③）。 */
        const val SEAT_BASE = 24f

        /** 座位项权重（判据③）。 */
        const val SEAT_WEIGHT = 0.4f

        /** 进深下限（毫米，判据②）。 */
        const val DEPTH_MIN = 300

        /** 进深上限（毫米，判据②）。 */
        const val DEPTH_MAX = 3000

        /** 进深折算基准：3000mm 时进深项为 1（判据③）。 */
        const val DEPTH_BASE = 3000f

        /** 进深项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.6f

        /** 私密度下限（判据③）。 */
        const val PRIV_MIN = 0f

        /** 私密度上限（判据③）。 */
        const val PRIV_MAX = 1f

        /** 串音闸门：进深严格小于 500mm 才串音（判据④）。 */
        const val CROSSTALK_GATE = 500
    }

    /** 当前座谈室快照（不可变，外部只读）。 */
    var state: ExedraState = ExedraState(
        spec = ExedraSpec(seatCount = SEAT_MIN, alcoveDepthMm = DEPTH_MIN),
        privacy = 0f,
        crosstalk = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingexedraStage = ReadingexedraStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingexedraMark = ReadingexedraMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingexedraStats = ReadingexedraStats.Empty
        private set

    /** 当前座位数（已钳制）。 */
    private var seats: Int = SEAT_MIN

    /** 当前壁龛进深（已钳制，毫米）。 */
    private var depth: Int = DEPTH_MIN

    /** 是否已设座位数（判据⑥ Empty 口径）。 */
    private var seatsKnown: Boolean = false

    /** 是否已设进深；未设前默认下限不触发串音标记，避免空数据误报。 */
    private var depthKnown: Boolean = false

    /** 当前串音标记（快照回读）。 */
    private var crosstalk: Boolean = false

    /** 当前私密度（快照回读）。 */
    private var privacy: Float = 0f

    /** 上一条原始座位数；用于判据⑤幂等比对。 */
    private var rawSeats: Int? = null

    /** 上一条原始进深；用于判据⑤幂等比对。 */
    private var rawDepth: Int? = null

    /** 降级置位：发生过 clamped / crosstalk 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingexedraEvent): ExedraState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingexedraEvent.SetSeats -> onSetSeats(event.n)
            is ReadingexedraEvent.SetDepth -> onSetDepth(event.v)
            ReadingexedraEvent.Reset -> onReset()
        }
    }

    private fun onSetSeats(n: Int): ExedraState {
        if (stage == ReadingexedraStage.Failed) {
            return reject()
        }
        seatsKnown = true

        // 判据⑤：连续同座同进深幂等，早退不改状态，避免重复累加串音 / 钳制计数。
        val idempotent = rawSeats != null && rawSeats == n && rawDepth != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingexedraMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SEAT_MIN || n > SEAT_MAX
        seats = n.coerceIn(SEAT_MIN, SEAT_MAX)
        rawSeats = n

        recomputePrivacy()
        // 串音由进深闸门判定：座位事件只回读快照标记，不重复累计串音计数，避免同态双计。
        crosstalk = depth < CROSSTALK_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingexedraMark.CLAMPED
        } else {
            lastMark = ReadingexedraMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(v: Int): ExedraState {
        if (stage == ReadingexedraStage.Failed) {
            return reject()
        }
        // 判据⑥：未设座位数时进深上报被拒，快照保持 Empty。
        if (!seatsKnown) {
            return reject()
        }

        // 判据⑤：连续同进深同座位幂等，早退不改状态。
        val idempotent = rawSeats != null && rawDepth != null && rawDepth == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingexedraMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < DEPTH_MIN || v > DEPTH_MAX
        depth = v.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = v

        recomputePrivacy()
        crosstalk = depth < CROSSTALK_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingexedraMark.CLAMPED
            }
            crosstalk -> {
                degraded = true
                stats = stats.copy(crosstalkCount = stats.crosstalkCount + 1)
                lastMark = ReadingexedraMark.CROSSTALK
            }
            else -> lastMark = ReadingexedraMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：私密度 = min(1, 座位/24×0.4 + 进深/3000×0.6)，再钳到 [0, 1]。 */
    private fun recomputePrivacy() {
        val seatPart = seats.toFloat() / SEAT_BASE * SEAT_WEIGHT
        val depthPart = depth.toFloat() / DEPTH_BASE * DEPTH_WEIGHT
        val rawPrivacy = seatPart + depthPart
        privacy = min(PRIV_MAX, rawPrivacy.coerceIn(PRIV_MIN, PRIV_MAX))
    }

    private fun onReset(): ExedraState {
        seats = SEAT_MIN
        depth = DEPTH_MIN
        seatsKnown = false
        depthKnown = false
        crosstalk = false
        privacy = 0f
        rawSeats = null
        rawDepth = null
        degraded = false
        stage = ReadingexedraStage.Empty
        reason = null
        lastMark = ReadingexedraMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingexedraStage.Failed) {
            return
        }
        stage = when {
            !seatsKnown -> ReadingexedraStage.Empty
            degraded -> ReadingexedraStage.Degraded
            else -> ReadingexedraStage.Ready
        }
    }

    private fun reject(): ExedraState {
        lastMark = ReadingexedraMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ReadingexedraStage.Failed
        lastMark = ReadingexedraMark.INVALID
    }

    private fun publish(): ExedraState {
        state = ExedraState(
            spec = ExedraSpec(seatCount = seats, alcoveDepthMm = depth),
            privacy = privacy,
            crosstalk = crosstalk,
        )
        return state
    }
}
