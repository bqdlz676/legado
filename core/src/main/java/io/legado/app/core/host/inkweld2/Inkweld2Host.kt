package io.legado.app.core.host.inkweld2

import kotlin.math.min

import io.legado.app.core.host.inkweld2.Inkweld2Event
import io.legado.app.core.host.inkweld2.Inkweld2Mark
import io.legado.app.core.host.inkweld2.Inkweld2Stage
import io.legado.app.core.host.inkweld2.Inkweld2Stats
import io.legado.app.core.host.inkweld2.Inkweld2Spec
import io.legado.app.core.host.inkweld2.Inkweld2State

/**
 * 焊色状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，赭份 / 油比钳制与
 * 发黏判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ochreParts 钳到 [0, 16]，越界计 clamped。
 * - ② oilRatio 钳到 [0, 1]；NaN / 无穷大落 Failed 计 invalid。
 * - ③ body = min(1, 赭份/16×0.6 + 油比×0.4)，再钳到 [0,1]。
 * - ④ oilRatio > 0.85f 时 gummy=true，计 gummy。
 * - ⑤ 同赭份同油比幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped/gummy）/ Empty（未设赭份）/ Failed。
 */
class Inkweld2Host {

    private companion object {
        /** 赭份下限（判据①）。 */
        const val OCHRE_MIN = 0

        /** 赭份上限（判据①）。 */
        const val OCHRE_MAX = 16

        /** 油比下限（判据②）。 */
        const val OIL_MIN = 0f

        /** 油比上限（判据②）。 */
        const val OIL_MAX = 1f

        /** 发黏阈值：油比严格大于此值判 gummy（判据④）。 */
        const val GUMMY_ABOVE = 0.85f

        /** 赭份折合厚实度权重（判据③）。 */
        const val WEIGHT_OCHRE = 0.6f

        /** 油比折合厚实度权重（判据③）。 */
        const val WEIGHT_OIL = 0.4f

        /** 赭份折算满额（判据③）。 */
        const val OCHRE_DENOM = 16f
    }

    /** 当前焊色快照（不可变，外部只读）；未设赭份时规格为零值。 */
    var state: Inkweld2State = Inkweld2State(
        spec = Inkweld2Spec(ochreParts = 0, oilRatio = 0f),
        body = 0f,
        gummy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkweld2Stage = Inkweld2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkweld2Mark = Inkweld2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkweld2Stats = Inkweld2Stats.Empty
        private set

    /** 当前赭份；null 表示未设赭份（Empty）。 */
    private var ochre: Int? = null

    /** 当前油比（判据②）。 */
    private var oil: Float = 0f

    /** 是否已设过赭份；未设落 Empty（判据⑥）。 */
    private var ochreSet: Boolean = false

    /** 油比是否已设过；用于区分首次下发与同值幂等。 */
    private var oilSet: Boolean = false

    /** 降级置位：发生过 clamped / gummy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkweld2Event): Inkweld2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkweld2Event.SetOchre -> onSetOchre(event.n)
            is Inkweld2Event.SetOil -> onSetOil(event.v)
            is Inkweld2Event.Reset -> onReset()
        }
    }

    private fun onSetOchre(raw: Int): Inkweld2State {
        if (stage == Inkweld2Stage.Failed) {
            return reject()
        }
        val stored = ochre
        if (ochreSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkweld2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < OCHRE_MIN || raw > OCHRE_MAX
        ochre = raw.coerceIn(OCHRE_MIN, OCHRE_MAX)
        ochreSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Inkweld2Mark.CLAMPED else Inkweld2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetOil(raw: Float): Inkweld2State {
        if (stage == Inkweld2Stage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("油比含非有限浮点值：$raw")
            return state
        }
        if (!ochreSet) {
            return reject()
        }
        if (oilSet && raw == oil) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkweld2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < OIL_MIN || raw > OIL_MAX
        oil = raw.coerceIn(OIL_MIN, OIL_MAX)
        oilSet = true
        val gummy = gummyOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (gummy) {
            degraded = true
            stats = stats.copy(gummyCount = stats.gummyCount + 1)
        }
        lastMark = when {
            gummy -> Inkweld2Mark.GUMMY
            clamped -> Inkweld2Mark.CLAMPED
            else -> Inkweld2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Inkweld2State {
        ochre = null
        oil = 0f
        ochreSet = false
        oilSet = false
        degraded = false
        reason = null
        stage = Inkweld2Stage.Empty
        lastMark = Inkweld2Mark.PLAIN
        return publish()
    }

    /** 厚实度：赭份/16×0.6 + 油比×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun bodyOf(): Float {
        if (!ochreSet) {
            return 0f
        }
        val ochrePart = (ochre ?: 0).toFloat() / OCHRE_DENOM * WEIGHT_OCHRE
        val oilPart = oil * WEIGHT_OIL
        val raw = min(1f, ochrePart + oilPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 发黏：油比严格大于 0.85（判据④）。 */
    private fun gummyOf(): Boolean = oil > GUMMY_ABOVE

    private fun refreshStage() {
        if (stage == Inkweld2Stage.Failed) {
            return
        }
        stage = when {
            !ochreSet -> Inkweld2Stage.Empty
            degraded -> Inkweld2Stage.Degraded
            else -> Inkweld2Stage.Ready
        }
    }

    private fun reject(): Inkweld2State {
        lastMark = Inkweld2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkweld2Stage.Failed
        lastMark = Inkweld2Mark.INVALID
    }

    private fun publish(): Inkweld2State {
        val spec = Inkweld2Spec(ochreParts = ochre ?: 0, oilRatio = oil)
        state = Inkweld2State(spec = spec, body = bodyOf(), gummy = gummyOf())
        return state
    }
}
