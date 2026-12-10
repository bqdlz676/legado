package io.legado.app.core.host.shelfarmilla

import io.legado.app.core.host.shelfarmilla.ArmillaSpec
import io.legado.app.core.host.shelfarmilla.ArmillaState
import io.legado.app.core.host.shelfarmilla.ShelfarmillaEvent
import io.legado.app.core.host.shelfarmilla.ShelfarmillaMark
import io.legado.app.core.host.shelfarmilla.ShelfarmillaStage
import io.legado.app.core.host.shelfarmilla.ShelfarmillaStats
import kotlin.math.min

/**
 * 环饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，环径 / 箍数钳制、
 * 张力折算与松脱判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ringDiameterMm 钳到 [10, 240]，越界计 clamped。
 * - ② bandCount 钳到 [1, 12]，越界计 clamped。
 * - ③ tension = min(1, 环径/240×0.45 + 箍数/12×0.55)，钳到 [0, 1]。
 * - ④ bandCount < 2 时 loose=true，计 loose。
 * - ⑤ 同环径同箍数幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / loose）/ Empty（未设环径）/ Failed。
 */
class ShelfarmillaHost {

    private companion object {
        /** 环径下限（判据①）。 */
        const val RING_MIN = 10f

        /** 环径上限（判据①）。 */
        const val RING_MAX = 240f

        /** 箍数下限（判据②）。 */
        const val BAND_MIN = 1

        /** 箍数上限（判据②）。 */
        const val BAND_MAX = 12

        /** 环径折算基准：240mm 时环径比为 1（判据③）。 */
        const val RING_DIV = 240f

        /** 箍数折算基准：12 箍时箍数比为 1（判据③）。 */
        const val BAND_DIV = 12f

        /** 环径折算权重（判据③）。 */
        const val RING_WEIGHT = 0.45f

        /** 箍数折算权重（判据③）。 */
        const val BAND_WEIGHT = 0.55f

        /** 张力下限（判据③）。 */
        const val TENSION_MIN = 0f

        /** 张力上限（判据③）。 */
        const val TENSION_MAX = 1f

        /** 松脱阈值：箍数严格小于该值判松脱（判据④）。 */
        const val LOOSE_BAND_GATE = 2
    }

    /** 当前环饰快照（不可变，外部只读）。 */
    var state: ArmillaState = ArmillaState(
        spec = ArmillaSpec(ringDiameterMm = 0f, bandCount = 0),
        tension = 0f,
        loose = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfarmillaStage = ShelfarmillaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfarmillaMark = ShelfarmillaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfarmillaStats = ShelfarmillaStats.Empty
        private set

    /** 当前环径（已钳制）。 */
    private var ringDiameterMm: Float = 0f

    /** 当前箍数（已钳制）。 */
    private var bandCount: Int = 0

    /** 是否已设环径（判据⑥ Empty 口径）。 */
    private var ringKnown: Boolean = false

    /** 当前松脱标记（快照回读）。 */
    private var loose: Boolean = false

    /** 当前张力（快照回读）。 */
    private var tension: Float = 0f

    /** 上一条原始环径；用于判据⑤幂等比对。 */
    private var rawRing: Float? = null

    /** 上一条原始箍数；用于判据⑤幂等比对。 */
    private var rawBand: Int? = null

    /** 降级置位：发生过 clamped / loose 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfarmillaEvent): ArmillaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfarmillaEvent.SetRing -> onSetRing(event.v)
            is ShelfarmillaEvent.SetBands -> onSetBands(event.n)
            ShelfarmillaEvent.Reset -> onReset()
        }
    }

    private fun onSetRing(v: Float): ArmillaState {
        if (stage == ShelfarmillaStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("环径非有限值：$v")
            return state
        }
        ringKnown = true

        // 判据⑤：两维齐套且连续同环径同箍数才幂等；单边事件或越界钳制重复不命中幂等。
        val idempotent = rawRing != null && rawBand != null && rawRing == v && rawBand == bandCount
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfarmillaMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < RING_MIN || v > RING_MAX
        ringDiameterMm = v.coerceIn(RING_MIN, RING_MAX)
        rawRing = v

        recomputeTension()
        // 箍数未设时不判松脱：松脱只在箍数已知语境下成立（判据④）。
        val wasLoose = loose
        val looseNow = rawBand != null && bandCount < LOOSE_BAND_GATE
        loose = looseNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfarmillaMark.CLAMPED
            }
            looseNow -> {
                degraded = true
                if (!wasLoose) {
                    stats = stats.copy(looseCount = stats.looseCount + 1)
                }
                lastMark = ShelfarmillaMark.LOOSE
            }
            else -> lastMark = ShelfarmillaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBands(n: Int): ArmillaState {
        if (stage == ShelfarmillaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设环径时箍数上报被拒，快照保持 Empty。
        if (!ringKnown) {
            return reject()
        }

        // 判据⑤：两维齐套且连续同箍数同环径才幂等，早退不改状态。
        val idempotent = rawBand != null && rawRing != null && rawBand == n && rawRing == ringDiameterMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfarmillaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BAND_MIN || n > BAND_MAX
        bandCount = n.coerceIn(BAND_MIN, BAND_MAX)
        rawBand = n

        recomputeTension()
        val wasLoose = loose
        val looseNow = bandCount < LOOSE_BAND_GATE
        loose = looseNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfarmillaMark.CLAMPED
            }
            looseNow -> {
                degraded = true
                if (!wasLoose) {
                    stats = stats.copy(looseCount = stats.looseCount + 1)
                }
                lastMark = ShelfarmillaMark.LOOSE
            }
            else -> lastMark = ShelfarmillaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ArmillaState {
        ringDiameterMm = 0f
        bandCount = 0
        ringKnown = false
        loose = false
        tension = 0f
        rawRing = null
        rawBand = null
        degraded = false
        stage = ShelfarmillaStage.Empty
        reason = null
        lastMark = ShelfarmillaMark.PLAIN
        return publish()
    }

    /** 判据③：张力 = min(1, 环径/240×0.45 + 箍数/12×0.55)，再钳到 [0, 1]。 */
    private fun recomputeTension() {
        val ringPart = ringDiameterMm / RING_DIV * RING_WEIGHT
        val bandPart = bandCount.toFloat() / BAND_DIV * BAND_WEIGHT
        val rawValue = ringPart + bandPart
        tension = min(1f, rawValue).coerceIn(TENSION_MIN, TENSION_MAX)
    }

    private fun refreshStage() {
        if (stage == ShelfarmillaStage.Failed) {
            return
        }
        stage = when {
            !ringKnown -> ShelfarmillaStage.Empty
            degraded -> ShelfarmillaStage.Degraded
            else -> ShelfarmillaStage.Ready
        }
    }

    private fun reject(): ArmillaState {
        lastMark = ShelfarmillaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfarmillaStage.Failed
        lastMark = ShelfarmillaMark.INVALID
    }

    private fun publish(): ArmillaState {
        state = ArmillaState(
            spec = ArmillaSpec(ringDiameterMm = ringDiameterMm, bandCount = bandCount),
            tension = tension,
            loose = loose,
        )
        return state
    }
}
