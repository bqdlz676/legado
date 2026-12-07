package io.legado.app.core.host.shelfspira2

import io.legado.app.core.host.shelfspira2.Shelfspira2Event
import io.legado.app.core.host.shelfspira2.Shelfspira2Mark
import io.legado.app.core.host.shelfspira2.Shelfspira2Stage
import io.legado.app.core.host.shelfspira2.ShelfSpira2Stats
import io.legado.app.core.host.shelfspira2.Spira2Spec
import io.legado.app.core.host.shelfspira2.Spira2State

/**
 * 绳纹圈状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，圈数 / 束带宽钳制与
 * 松脱判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① coils 钳到 [2, 10]，越界计 clamped。
 * - ② bandMm 钳到 [8, 60]，越界计 clamped。
 * - ③ twist = 圈数/10×0.55 + 束带宽/60×0.45，取 min(1) 后钳到 [0,1]。
 * - ④ bandMm < 16 毫米时 slack=true，计 slack；16 毫米不判。
 * - ⑤ 同圈数 / 束带宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 束带宽在圈数未设时被拒，计 rejected；四态 Ready / Degraded / Empty / Failed。
 */
class ShelfSpira2Host {

    private companion object {
        /** 圈数下限（判据①）。 */
        const val COILS_MIN = 2

        /** 圈数上限（判据①）。 */
        const val COILS_MAX = 10

        /** 束带宽下限（判据②）。 */
        const val BAND_MIN = 8

        /** 束带宽上限（判据②）。 */
        const val BAND_MAX = 60

        /** 松脱阈值：束带宽严格小于此值判 slack（判据④）。 */
        const val SLACK_BELOW = 16

        /** 圈数折合拧转感权重（判据③）。 */
        const val WEIGHT_COILS = 0.55f

        /** 束带宽折合拧转感权重（判据③）。 */
        const val WEIGHT_BAND = 0.45f
    }

    /** 当前绳纹圈快照（不可变，外部只读）；未设圈数时规格为零值。 */
    var state: Spira2State = Spira2State(
        spec = Spira2Spec(coils = 0, bandMm = 0),
        twist = 0f,
        slack = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfspira2Stage = Shelfspira2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfspira2Mark = Shelfspira2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfSpira2Stats = ShelfSpira2Stats.Empty
        private set

    /** 当前圈数；null 表示未设圈数（Empty）。 */
    private var coils: Int? = null

    /** 当前束带宽（毫米，判据②）。 */
    private var band: Int = 0

    /** 是否已设过圈数；未设落 Empty（判据⑥）。 */
    private var coilsSet: Boolean = false

    /** 束带宽是否已设过；用于区分首次下发、同值幂等与默认误判。 */
    private var bandSet: Boolean = false

    /** 降级置位：发生过 clamped / slack 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfspira2Event): Spira2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfspira2Event.SetCoils -> onSetCoils(event.n)
            is Shelfspira2Event.SetBand -> onSetBand(event.mm)
            is Shelfspira2Event.Reset -> onReset()
        }
    }

    private fun onSetCoils(raw: Int): Spira2State {
        if (stage == Shelfspira2Stage.Failed) {
            return reject()
        }
        val stored = coils
        if (coilsSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfspira2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < COILS_MIN || raw > COILS_MAX
        coils = raw.coerceIn(COILS_MIN, COILS_MAX)
        coilsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Shelfspira2Mark.CLAMPED else Shelfspira2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBand(raw: Int): Spira2State {
        if (stage == Shelfspira2Stage.Failed) {
            return reject()
        }
        if (!coilsSet) {
            return reject()
        }
        if (bandSet && raw == band) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfspira2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < BAND_MIN || raw > BAND_MAX
        band = raw.coerceIn(BAND_MIN, BAND_MAX)
        bandSet = true
        val slack = band < SLACK_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (slack) {
            degraded = true
            stats = stats.copy(slackCount = stats.slackCount + 1)
        }
        lastMark = when {
            slack -> Shelfspira2Mark.SLACK
            clamped -> Shelfspira2Mark.CLAMPED
            else -> Shelfspira2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Spira2State {
        coils = null
        band = 0
        coilsSet = false
        bandSet = false
        degraded = false
        reason = null
        stage = Shelfspira2Stage.Empty
        lastMark = Shelfspira2Mark.PLAIN
        return publish()
    }

    /** 拧转感：圈数/10×0.55 + 束带宽/60×0.45，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun twistOf(): Float {
        val coilsPart = (coils ?: 0) / COILS_MAX.toFloat() * WEIGHT_COILS
        val bandPart = band / BAND_MAX.toFloat() * WEIGHT_BAND
        val raw = minOf(1f, coilsPart + bandPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 松脱：束带宽严格小于 16，且束带宽已成功设过（判据④；未设不按默认值误判）。 */
    private fun slackOf(): Boolean = bandSet && band < SLACK_BELOW

    private fun refreshStage() {
        if (stage == Shelfspira2Stage.Failed) {
            return
        }
        stage = when {
            !coilsSet -> Shelfspira2Stage.Empty
            degraded -> Shelfspira2Stage.Degraded
            else -> Shelfspira2Stage.Ready
        }
    }

    private fun reject(): Spira2State {
        lastMark = Shelfspira2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /** 落 Failed（本包入参为 Int，无有限性校验入口，方法为三包契约对称保留）。 */
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Shelfspira2Stage.Failed
        lastMark = Shelfspira2Mark.INVALID
    }

    private fun publish(): Spira2State {
        val spec = Spira2Spec(coils = coils ?: 0, bandMm = band)
        state = Spira2State(spec = spec, twist = twistOf(), slack = slackOf())
        return state
    }
}
