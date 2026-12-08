package io.legado.app.core.host.inkpyrrole2

import kotlin.math.min

import io.legado.app.core.host.inkpyrrole2.Inkpyrrole2Event
import io.legado.app.core.host.inkpyrrole2.Inkpyrrole2Mark
import io.legado.app.core.host.inkpyrrole2.Inkpyrrole2Stage
import io.legado.app.core.host.inkpyrrole2.Inkpyrrole2Stats
import io.legado.app.core.host.inkpyrrole2.Pyrrole2Spec
import io.legado.app.core.host.inkpyrrole2.Pyrrole2State

/**
 * 吡咯红状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，红份 / 锌比钳制与
 * 偏鲑判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① redParts 钳到 [0, 14]，越界计 clamped。
 * - ② zincRatio 钳到 [0, 1]，越界计 clamped；非有限浮点（NaN / Inf）落 Failed；未设红份时先到的锌比被拒。
 * - ③ density = 红份/14×0.65 + 锌比×0.35，取 min(1) 后钳到 [0,1]。
 * - ④ zincRatio < 0.15f 时 salmon=true，计 salmon（0.15 不判）。
 * - ⑤ 同 red / zinc 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / salmon）/ Empty（未设红份）/ Failed。
 */
class Inkpyrrole2Host {

    private companion object {
        /** 红份下限（判据①）。 */
        const val RED_MIN = 0

        /** 红份上限（判据①）。 */
        const val RED_MAX = 14

        /** 锌比下限（判据②）。 */
        const val ZINC_MIN = 0f

        /** 锌比上限（判据②）。 */
        const val ZINC_MAX = 1f

        /** 偏鲑阈值：锌比严格小于此值判 salmon（判据④）。 */
        const val SALMON_BELOW = 0.15f

        /** 红份折合密度权重（判据③）。 */
        const val WEIGHT_RED = 0.65f

        /** 锌比折合密度权重（判据③）。 */
        const val WEIGHT_ZINC = 0.35f
    }

    /** 当前颜料快照（不可变，外部只读）；未设红份时规格为零值。 */
    var state: Pyrrole2State = Pyrrole2State(
        spec = Pyrrole2Spec(redParts = 0, zincRatio = 0f),
        density = 0f,
        salmon = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inkpyrrole2Stage = Inkpyrrole2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inkpyrrole2Mark = Inkpyrrole2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkpyrrole2Stats = Inkpyrrole2Stats.Empty
        private set

    /** 当前红份份数；null 表示未设红份（Empty）。 */
    private var red: Int? = null

    /** 当前锌比（判据②）。 */
    private var zinc: Float = 0f

    /** 是否已设过红份；未设落 Empty（判据⑥）。 */
    private var redSet: Boolean = false

    /** 锌比是否已设过；用于区分首次下发与同值幂等。 */
    private var zincSet: Boolean = false

    /** 降级置位：发生过 clamped / salmon 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inkpyrrole2Event): Pyrrole2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inkpyrrole2Event.SetRed -> onSetRed(event.n)
            is Inkpyrrole2Event.SetZinc -> onSetZinc(event.v)
            is Inkpyrrole2Event.Reset -> onReset()
        }
    }

    private fun onSetRed(raw: Int): Pyrrole2State {
        if (stage == Inkpyrrole2Stage.Failed) {
            return reject()
        }
        val stored = red
        if (redSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkpyrrole2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < RED_MIN || raw > RED_MAX
        red = raw.coerceIn(RED_MIN, RED_MAX)
        redSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Inkpyrrole2Mark.CLAMPED else Inkpyrrole2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetZinc(raw: Float): Pyrrole2State {
        if (stage == Inkpyrrole2Stage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("锌比含非有限浮点值：$raw")
            return state
        }
        if (!redSet) {
            return reject()
        }
        if (zincSet && raw == zinc) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inkpyrrole2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < ZINC_MIN || raw > ZINC_MAX
        zinc = raw.coerceIn(ZINC_MIN, ZINC_MAX)
        zincSet = true
        val salmon = salmonOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (salmon) {
            degraded = true
            stats = stats.copy(salmonCount = stats.salmonCount + 1)
        }
        lastMark = when {
            salmon -> Inkpyrrole2Mark.SALMON
            clamped -> Inkpyrrole2Mark.CLAMPED
            else -> Inkpyrrole2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Pyrrole2State {
        red = null
        zinc = 0f
        redSet = false
        zincSet = false
        degraded = false
        reason = null
        stage = Inkpyrrole2Stage.Empty
        lastMark = Inkpyrrole2Mark.PLAIN
        return publish()
    }

    /** 密度：红份/14×0.65 + 锌比×0.35，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun densityOf(): Float {
        val redPart = (red ?: 0).toFloat() / RED_MAX.toFloat() * WEIGHT_RED
        val zincPart = zinc * WEIGHT_ZINC
        val raw = min(1f, redPart + zincPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 偏鲑：锌比严格小于 0.15（判据④）。 */
    private fun salmonOf(): Boolean = zinc < SALMON_BELOW

    private fun refreshStage() {
        if (stage == Inkpyrrole2Stage.Failed) {
            return
        }
        stage = when {
            !redSet -> Inkpyrrole2Stage.Empty
            degraded -> Inkpyrrole2Stage.Degraded
            else -> Inkpyrrole2Stage.Ready
        }
    }

    private fun reject(): Pyrrole2State {
        lastMark = Inkpyrrole2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inkpyrrole2Stage.Failed
        lastMark = Inkpyrrole2Mark.INVALID
    }

    private fun publish(): Pyrrole2State {
        val spec = Pyrrole2Spec(redParts = red ?: 0, zincRatio = zinc)
        state = Pyrrole2State(spec = spec, density = densityOf(), salmon = salmonOf())
        return state
    }
}
