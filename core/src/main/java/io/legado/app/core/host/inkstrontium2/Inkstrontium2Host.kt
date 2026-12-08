package io.legado.app.core.host.inkstrontium2

import kotlin.math.min

import io.legado.app.core.host.inkstrontium2.Inkstrontium2Event
import io.legado.app.core.host.inkstrontium2.Inkstrontium2Mark
import io.legado.app.core.host.inkstrontium2.Inkstrontium2Stage
import io.legado.app.core.host.inkstrontium2.Inkstrontium2Stats
import io.legado.app.core.host.inkstrontium2.Inkstrontium2Spec
import io.legado.app.core.host.inkstrontium2.Inkstrontium2State

/**
 * 锶黄配色状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，锶黄份 / 清漆比钳制与
 * 粉化判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① yellowParts 钳到 [0, 12]，越界计 clamped。
 * - ② varnishRatio 钳到 [0, 1]，非有限浮点（NaN / Inf）落 Failed 计 invalid。
 * - ③ brightness = 锶黄份/12×0.7 + 清漆比×0.3，取 min(1) 后钳到 [0,1]。
 * - ④ varnishRatio < 0.12f 时 chalking=true，计 chalking（0.12 不判）。
 * - ⑤ 同份数同清漆比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped/chalking）/ Empty（未设锶黄份）/ Failed。
 */
class Inkstrontium2Host {

    private companion object {
        /** 锶黄份下限（判据①）。 */
        const val YELLOW_MIN = 0

        /** 锶黄份上限（判据①）。 */
        const val YELLOW_MAX = 12

        /** 清漆比下限（判据②）。 */
        const val VARNISH_MIN = 0f

        /** 清漆比上限（判据②）。 */
        const val VARNISH_MAX = 1f

        /** 粉化阈值：清漆比严格小于此值判 chalking（判据④）。 */
        const val CHALKING_BELOW = 0.12f

        /** 锶黄份折合明度权重（判据③）。 */
        const val WEIGHT_YELLOW = 0.7f

        /** 清漆折合明度权重（判据③）。 */
        const val WEIGHT_VARNISH = 0.3f

        /** 锶黄份折算满额（判据③）。 */
        const val YELLOW_DENOM = 12f
    }

    /** 当前锶黄快照（不可变，外部只读）；未设锶黄份时规格为零值。 */
    var state: Inkstrontium2State = Inkstrontium2State(
        spec = Inkstrontium2Spec(yellowParts = 0, varnishRatio = 0f),
        brightness = 0f,
        chalking = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkstrontium2Stage = Inkstrontium2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkstrontium2Mark = Inkstrontium2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkstrontium2Stats = Inkstrontium2Stats.Empty
        private set

    /** 当前锶黄份；null 表示未设锶黄份（Empty）。 */
    private var yellow: Int? = null

    /** 当前清漆比（判据②）。 */
    private var varnish: Float = 0f

    /** 是否已设过锶黄份；未设落 Empty（判据⑥）。 */
    private var yellowSet: Boolean = false

    /** 清漆比是否已设过；用于区分首次下发与同值幂等。 */
    private var varnishSet: Boolean = false

    /** 降级置位：发生过 clamped / chalking 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkstrontium2Event): Inkstrontium2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkstrontium2Event.SetYellow -> onSetYellow(event.n)
            is Inkstrontium2Event.SetVarnish -> onSetVarnish(event.v)
            is Inkstrontium2Event.Reset -> onReset()
        }
    }

    private fun onSetYellow(raw: Int): Inkstrontium2State {
        if (stage == Inkstrontium2Stage.Failed) {
            return reject()
        }
        val stored = yellow
        if (yellowSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkstrontium2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < YELLOW_MIN || raw > YELLOW_MAX
        yellow = raw.coerceIn(YELLOW_MIN, YELLOW_MAX)
        yellowSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Inkstrontium2Mark.CLAMPED else Inkstrontium2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetVarnish(raw: Float): Inkstrontium2State {
        if (stage == Inkstrontium2Stage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("清漆比含非有限浮点值：$raw")
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return state
        }
        if (!yellowSet) {
            return reject()
        }
        if (varnishSet && raw == varnish) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkstrontium2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < VARNISH_MIN || raw > VARNISH_MAX
        varnish = raw.coerceIn(VARNISH_MIN, VARNISH_MAX)
        varnishSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (chalkingOf()) {
            degraded = true
            stats = stats.copy(chalkingCount = stats.chalkingCount + 1)
        }
        lastMark = when {
            chalkingOf() -> Inkstrontium2Mark.CHALKING
            clamped -> Inkstrontium2Mark.CLAMPED
            else -> Inkstrontium2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Inkstrontium2State {
        yellow = null
        varnish = 0f
        yellowSet = false
        varnishSet = false
        degraded = false
        reason = null
        stage = Inkstrontium2Stage.Empty
        lastMark = Inkstrontium2Mark.PLAIN
        return publish()
    }

    /** 亮黄明度：锶黄份/12×0.7 + 清漆比×0.3，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun brightnessOf(): Float {
        if (!yellowSet) {
            return 0f
        }
        val yellowPart = (yellow ?: 0).toFloat() / YELLOW_DENOM * WEIGHT_YELLOW
        val varnishPart = varnish * WEIGHT_VARNISH
        val raw = min(1f, yellowPart + varnishPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 粉化：清漆比已设且严格小于 0.12（判据④）。 */
    private fun chalkingOf(): Boolean = varnishSet && varnish < CHALKING_BELOW

    private fun refreshStage() {
        if (stage == Inkstrontium2Stage.Failed) {
            return
        }
        stage = when {
            !yellowSet -> Inkstrontium2Stage.Empty
            degraded -> Inkstrontium2Stage.Degraded
            else -> Inkstrontium2Stage.Ready
        }
    }

    private fun reject(): Inkstrontium2State {
        lastMark = Inkstrontium2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkstrontium2Stage.Failed
        lastMark = Inkstrontium2Mark.INVALID
    }

    private fun publish(): Inkstrontium2State {
        val spec = Inkstrontium2Spec(yellowParts = yellow ?: 0, varnishRatio = varnish)
        state = Inkstrontium2State(spec = spec, brightness = brightnessOf(), chalking = chalkingOf())
        return state
    }
}
