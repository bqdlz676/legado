package io.legado.app.core.host.readingglebe

import io.legado.app.core.host.readingglebe.GlebeMark
import io.legado.app.core.host.readingglebe.GlebeSpec
import io.legado.app.core.host.readingglebe.GlebeStage
import io.legado.app.core.host.readingglebe.GlebeState
import io.legado.app.core.host.readingglebe.ReadingglebeEvent
import io.legado.app.core.host.readingglebe.ReadingglebeStats
import kotlin.math.min

/**
 * 阅读园地状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，地块数 / 日照时数钳制、
 * 氛围折算与贫瘠判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① plotCount 钳到 [1, 16]，越界计 clamped。
 * - ② sunHours 钳到 [0, 12]，越界计 clamped。
 * - ③ ambience = min(1, 地块数/16×0.4 + 日照/12×0.6)，钳到 [0, 1]。
 * - ④ ambience < 0.25 时 barren=true，计 barren。
 * - ⑤ 同 plots+sun 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / barren）/ Empty（未设地块数）/ Failed。
 */
class ReadingglebeHost {

    private companion object {
        /** 地块数下限（判据①）。 */
        const val PLOT_MIN = 1

        /** 地块数上限（判据①）。 */
        const val PLOT_MAX = 16

        /** 日照时数下限（判据②）。 */
        const val SUN_MIN = 0f

        /** 日照时数上限（判据②）。 */
        const val SUN_MAX = 12f

        /** 氛围下限（判据③）。 */
        const val AMB_MIN = 0f

        /** 氛围上限（判据③）。 */
        const val AMB_MAX = 1f

        /** 贫瘠闸门：氛围严格小于 0.25 才判贫瘠（判据④）。 */
        const val BARREN_GATE = 0.25f
    }

    /** 当前园地快照（不可变，外部只读）。 */
    var state: GlebeState = GlebeState(
        spec = GlebeSpec(plotCount = PLOT_MIN, sunHours = SUN_MIN),
        ambience = 0f,
        barren = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: GlebeStage = GlebeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GlebeMark = GlebeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingglebeStats = ReadingglebeStats.Empty
        private set

    /** 当前地块数（已钳制）。 */
    private var plots: Int = PLOT_MIN

    /** 当前日照时数（已钳制）。 */
    private var sun: Float = SUN_MIN

    /** 是否已设地块数（判据⑥ Empty 口径）。 */
    private var plotsKnown: Boolean = false

    /** 是否已设日照时数；未设前不触发贫瘠标记，避免空数据误报。 */
    private var sunKnown: Boolean = false

    /** 当前贫瘠标记（快照回读）。 */
    private var barren: Boolean = false

    /** 当前氛围（快照回读）。 */
    private var ambience: Float = 0f

    /** 上一条原始地块数；用于判据⑤幂等比对。 */
    private var rawPlots: Int? = null

    /** 上一条原始日照时数；用于判据⑤幂等比对。 */
    private var rawSun: Float? = null

    /** 降级置位：发生过 clamped / barren 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingglebeEvent): GlebeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingglebeEvent.SetPlots -> onSetPlots(event.n)
            is ReadingglebeEvent.SetSun -> onSetSun(event.h)
            ReadingglebeEvent.Reset -> onReset()
        }
    }

    private fun onSetPlots(n: Int): GlebeState {
        if (stage == GlebeStage.Failed) {
            return reject()
        }
        plotsKnown = true

        // 判据⑤：连续同块同日照幂等，早退不改状态，避免重复累加贫瘠 / 钳制计数。
        val idempotent = rawPlots != null && rawPlots == n && rawSun != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = GlebeMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PLOT_MIN || n > PLOT_MAX
        plots = n.coerceIn(PLOT_MIN, PLOT_MAX)
        rawPlots = n

        recomputeAmbience()
        // 贫瘠由日照共同判定：地块事件只回读快照标记，不重复累计贫瘠计数，避免同态双计。
        barren = sunKnown && ambience < BARREN_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = GlebeMark.CLAMPED
        } else {
            lastMark = GlebeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSun(h: Float): GlebeState {
        if (stage == GlebeStage.Failed) {
            return reject()
        }
        // 判据⑥：未设地块数时日照上报被拒，快照保持 Empty。
        if (!plotsKnown) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("日照时数非有限值：$h")
            return state
        }
        sunKnown = true

        // 判据⑤：连续同日照同块幂等，早退不改状态。
        val idempotent = rawPlots != null && rawSun != null && rawSun == h
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = GlebeMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < SUN_MIN || h > SUN_MAX
        sun = h.coerceIn(SUN_MIN, SUN_MAX)
        rawSun = h

        recomputeAmbience()
        barren = ambience < BARREN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = GlebeMark.CLAMPED
            }
            barren -> {
                degraded = true
                stats = stats.copy(barrenCount = stats.barrenCount + 1)
                lastMark = GlebeMark.BARREN
            }
            else -> lastMark = GlebeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：氛围 = min(1, 地块数/16×0.4 + 日照/12×0.6)，再钳到 [0, 1]。 */
    private fun recomputeAmbience() {
        val plotPart = plots.toFloat() / PLOT_MAX * 0.4f
        val sunPart = sun / SUN_MAX * 0.6f
        val rawAmbience = plotPart + sunPart
        ambience = min(AMB_MAX, rawAmbience.coerceIn(AMB_MIN, AMB_MAX))
    }

    private fun onReset(): GlebeState {
        plots = PLOT_MIN
        sun = SUN_MIN
        plotsKnown = false
        sunKnown = false
        barren = false
        ambience = 0f
        rawPlots = null
        rawSun = null
        degraded = false
        stage = GlebeStage.Empty
        reason = null
        lastMark = GlebeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == GlebeStage.Failed) {
            return
        }
        stage = when {
            !plotsKnown -> GlebeStage.Empty
            degraded -> GlebeStage.Degraded
            else -> GlebeStage.Ready
        }
    }

    private fun reject(): GlebeState {
        lastMark = GlebeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = GlebeStage.Failed
        lastMark = GlebeMark.INVALID
    }

    private fun publish(): GlebeState {
        state = GlebeState(
            spec = GlebeSpec(plotCount = plots, sunHours = sun),
            ambience = ambience,
            barren = barren,
        )
        return state
    }
}
