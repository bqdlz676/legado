package io.legado.app.core.host.inklampblack2

import kotlin.math.min

import io.legado.app.core.host.inklampblack2.Inklampblack2Event
import io.legado.app.core.host.inklampblack2.Inklampblack2Mark
import io.legado.app.core.host.inklampblack2.Inklampblack2Stage
import io.legado.app.core.host.inklampblack2.Inklampblack2Stats
import io.legado.app.core.host.inklampblack2.Lampblack2Spec
import io.legado.app.core.host.inklampblack2.Lampblack2State

/**
 * 灯黑状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，烟炱份 / 油比钳制与
 * 偏褐判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① sootParts 钳到 [0, 20]，越界计 clamped。
 * - ② oilRatio 钳到 [0, 1]；NaN / 无穷大落 Failed 计 INVALID。
 * - ③ density = min(1, 烟炱份/20×0.8 + 油比×0.2)，再钳到 [0,1]。
 * - ④ oilRatio > 0.5f 时 brownish=true，计 brownish（0.5 不判）。
 * - ⑤ 同烟炱份 / 油比重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped/brownish）/ Empty（未设烟炱份）/ Failed。
 */
class Inklampblack2Host {

    private companion object {
        /** 烟炱份下限（判据①）。 */
        const val SOOT_MIN = 0

        /** 烟炱份上限（判据①）。 */
        const val SOOT_MAX = 20

        /** 油比下限（判据②）。 */
        const val OIL_MIN = 0f

        /** 油比上限（判据②）。 */
        const val OIL_MAX = 1f

        /** 偏褐阈值：油比严格大于此值判 brownish（判据④）。 */
        const val BROWNISH_ABOVE = 0.5f

        /** 烟炱份折合黑密度权重（判据③）。 */
        const val WEIGHT_SOOT = 0.8f

        /** 油比折合黑密度权重（判据③）。 */
        const val WEIGHT_OIL = 0.2f

        /** 烟炱份折算满额（判据③）。 */
        const val SOOT_DENOM = 20f
    }

    /** 当前灯黑快照（不可变，外部只读）；未设烟炱份时规格为零值。 */
    var state: Lampblack2State = Lampblack2State(
        spec = Lampblack2Spec(sootParts = 0, oilRatio = 0f),
        density = 0f,
        brownish = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inklampblack2Stage = Inklampblack2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inklampblack2Mark = Inklampblack2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inklampblack2Stats = Inklampblack2Stats.Empty
        private set

    /** 当前烟炱份；null 表示未设烟炱份（Empty）。 */
    private var soot: Int? = null

    /** 当前油比（判据②）。 */
    private var oil: Float = 0f

    /** 是否已设过烟炱份；未设落 Empty（判据⑥）。 */
    private var sootSet: Boolean = false

    /** 油比是否已设过；用于区分首次下发与同值幂等。 */
    private var oilSet: Boolean = false

    /** 降级置位：发生过 clamped / brownish 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inklampblack2Event): Lampblack2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inklampblack2Event.SetSoot -> onSetSoot(event.n)
            is Inklampblack2Event.SetOil -> onSetOil(event.v)
            is Inklampblack2Event.Reset -> onReset()
        }
    }

    private fun onSetSoot(raw: Int): Lampblack2State {
        if (stage == Inklampblack2Stage.Failed) {
            return reject()
        }
        val stored = soot
        if (sootSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inklampblack2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < SOOT_MIN || raw > SOOT_MAX
        soot = raw.coerceIn(SOOT_MIN, SOOT_MAX)
        sootSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Inklampblack2Mark.CLAMPED else Inklampblack2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetOil(raw: Float): Lampblack2State {
        if (stage == Inklampblack2Stage.Failed) {
            return reject()
        }
        if (!sootSet) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("油比含非有限浮点值：$raw")
            return state
        }
        if (oilSet && raw == oil) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inklampblack2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < OIL_MIN || raw > OIL_MAX
        oil = raw.coerceIn(OIL_MIN, OIL_MAX)
        oilSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (brownishOf()) {
            degraded = true
            stats = stats.copy(brownishCount = stats.brownishCount + 1)
        }
        lastMark = when {
            brownishOf() -> Inklampblack2Mark.BROWNISH
            clamped -> Inklampblack2Mark.CLAMPED
            else -> Inklampblack2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Lampblack2State {
        soot = null
        oil = 0f
        sootSet = false
        oilSet = false
        degraded = false
        reason = null
        stage = Inklampblack2Stage.Empty
        lastMark = Inklampblack2Mark.PLAIN
        return publish()
    }

    /** 黑密度：烟炱份/20×0.8 + 油比×0.2，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun densityOf(): Float {
        if (!sootSet) {
            return 0f
        }
        val sootPart = (soot ?: 0).toFloat() / SOOT_DENOM * WEIGHT_SOOT
        val oilPart = oil * WEIGHT_OIL
        val raw = min(1f, sootPart + oilPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 偏褐：油比已设且严格大于 0.5（判据④）。 */
    private fun brownishOf(): Boolean = oilSet && oil > BROWNISH_ABOVE

    private fun refreshStage() {
        if (stage == Inklampblack2Stage.Failed) {
            return
        }
        stage = when {
            !sootSet -> Inklampblack2Stage.Empty
            degraded -> Inklampblack2Stage.Degraded
            else -> Inklampblack2Stage.Ready
        }
    }

    private fun reject(): Lampblack2State {
        lastMark = Inklampblack2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inklampblack2Stage.Failed
        lastMark = Inklampblack2Mark.INVALID
    }

    private fun publish(): Lampblack2State {
        val spec = Lampblack2Spec(sootParts = soot ?: 0, oilRatio = oil)
        state = Lampblack2State(spec = spec, density = densityOf(), brownish = brownishOf())
        return state
    }
}
