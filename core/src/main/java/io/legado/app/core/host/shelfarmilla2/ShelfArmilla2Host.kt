package io.legado.app.core.host.shelfarmilla2

import io.legado.app.core.host.shelfarmilla2.ShelfArmilla2Stats
import io.legado.app.core.host.shelfarmilla2.Shelfarmilla2Event
import io.legado.app.core.host.shelfarmilla2.Shelfarmilla2Mark
import io.legado.app.core.host.shelfarmilla2.Shelfarmilla2Stage
import io.legado.app.core.host.shelfarmilla2.Armilla2Spec
import io.legado.app.core.host.shelfarmilla2.Armilla2State

/**
 * 环饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，环数 / 带宽钳制与
 * 松脱判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① rings 钳到 [1, 6]，越界计 clamped。
 * - ② bandMm 钳到 [12, 72]，越界计 clamped。
 * - ③ bangle = 环数/6×0.45 + 带宽/72×0.55，取 min(1) 后钳到 [0,1]。
 * - ④ bandMm < 24 毫米时 loose=true，计 loose；24 毫米不判。
 * - ⑤ 同环数 / 带宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 带宽在环数未设时被拒，计 rejected；四态 Ready / Degraded / Empty / Failed。
 */
class ShelfArmilla2Host {

    private companion object {
        /** 环数下限（判据①）。 */
        const val RINGS_MIN = 1

        /** 环数上限（判据①）。 */
        const val RINGS_MAX = 6

        /** 带宽下限（判据②）。 */
        const val BAND_MIN = 12

        /** 带宽上限（判据②）。 */
        const val BAND_MAX = 72

        /** 松脱阈值：带宽严格小于此值判 loose（判据④）。 */
        const val LOOSE_BELOW = 24

        /** 环数折合环感权重（判据③）。 */
        const val WEIGHT_RINGS = 0.45f

        /** 带宽折合环感权重（判据③）。 */
        const val WEIGHT_BAND = 0.55f
    }

    /** 当前环饰快照（不可变，外部只读）；未设环数时规格为零值。 */
    var state: Armilla2State = Armilla2State(
        spec = Armilla2Spec(rings = 0, bandMm = 0),
        bangle = 0f,
        loose = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfarmilla2Stage = Shelfarmilla2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfarmilla2Mark = Shelfarmilla2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfArmilla2Stats = ShelfArmilla2Stats.Empty
        private set

    /** 当前环数；null 表示未设环数（Empty）。 */
    private var rings: Int? = null

    /** 当前带宽（毫米，判据②）。 */
    private var band: Int = 0

    /** 是否已设过环数；未设落 Empty（判据⑥）。 */
    private var ringsSet: Boolean = false

    /** 带宽是否已设过；用于区分首次下发、同值幂等与默认误判。 */
    private var bandSet: Boolean = false

    /** 降级置位：发生过 clamped / loose 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfarmilla2Event): Armilla2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfarmilla2Event.SetRings -> onSetRings(event.n)
            is Shelfarmilla2Event.SetBand -> onSetBand(event.mm)
            is Shelfarmilla2Event.Reset -> onReset()
        }
    }

    private fun onSetRings(raw: Int): Armilla2State {
        if (stage == Shelfarmilla2Stage.Failed) {
            return reject()
        }
        val stored = rings
        if (ringsSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfarmilla2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < RINGS_MIN || raw > RINGS_MAX
        rings = raw.coerceIn(RINGS_MIN, RINGS_MAX)
        ringsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Shelfarmilla2Mark.CLAMPED else Shelfarmilla2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBand(raw: Int): Armilla2State {
        if (stage == Shelfarmilla2Stage.Failed) {
            return reject()
        }
        if (!ringsSet) {
            return reject()
        }
        if (bandSet && raw == band) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfarmilla2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < BAND_MIN || raw > BAND_MAX
        band = raw.coerceIn(BAND_MIN, BAND_MAX)
        bandSet = true
        val loose = band < LOOSE_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (loose) {
            degraded = true
            stats = stats.copy(looseCount = stats.looseCount + 1)
        }
        lastMark = when {
            loose -> Shelfarmilla2Mark.LOOSE
            clamped -> Shelfarmilla2Mark.CLAMPED
            else -> Shelfarmilla2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Armilla2State {
        rings = null
        band = 0
        ringsSet = false
        bandSet = false
        degraded = false
        reason = null
        stage = Shelfarmilla2Stage.Empty
        lastMark = Shelfarmilla2Mark.PLAIN
        return publish()
    }

    /** 环感：环数/6×0.45 + 带宽/72×0.55，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun bangleOf(): Float {
        val ringsPart = (rings ?: 0) / RINGS_MAX.toFloat() * WEIGHT_RINGS
        val bandPart = band / BAND_MAX.toFloat() * WEIGHT_BAND
        val raw = minOf(1f, ringsPart + bandPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 松脱：带宽严格小于 24，且带宽已成功设过（判据④；未设不按默认值误判）。 */
    private fun looseOf(): Boolean = bandSet && band < LOOSE_BELOW

    private fun refreshStage() {
        if (stage == Shelfarmilla2Stage.Failed) {
            return
        }
        stage = when {
            !ringsSet -> Shelfarmilla2Stage.Empty
            degraded -> Shelfarmilla2Stage.Degraded
            else -> Shelfarmilla2Stage.Ready
        }
    }

    private fun reject(): Armilla2State {
        lastMark = Shelfarmilla2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /** 落 Failed（本包入参为 Int，无有限性校验入口，方法为三包契约对称保留）。 */
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Shelfarmilla2Stage.Failed
        lastMark = Shelfarmilla2Mark.INVALID
    }

    private fun publish(): Armilla2State {
        val spec = Armilla2Spec(rings = rings ?: 0, bandMm = band)
        state = Armilla2State(spec = spec, bangle = bangleOf(), loose = looseOf())
        return state
    }
}
