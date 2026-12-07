package io.legado.app.core.host.inkvermilion

import io.legado.app.core.host.inkvermilion.InkvermilionEvent
import io.legado.app.core.host.inkvermilion.InkvermilionMark
import io.legado.app.core.host.inkvermilion.InkvermilionStage
import io.legado.app.core.host.inkvermilion.InkvermilionStats
import io.legado.app.core.host.inkvermilion.VermilionSpec
import io.legado.app.core.host.inkvermilion.VermilionState
import kotlin.math.abs
import kotlin.math.min

/**
 * 朱砂墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，粒径 / 胶矾钳制、
 * 正色饱和折算与滞笔判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① grainMicron 钳到 [5, 60]，越界计 clamped。
 * - ② alumRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ saturation = min(1, (1 − |粒径−20|/60)×0.6 + 胶矾比×0.4)，钳到 [0, 1]。
 * - ④ 胶矾比 > 0.75 时 clogging=true，计 clogging。
 * - ⑤ 同粒同矾幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / clogging）/ Empty（未设粒径）/ Failed。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，不产生 NaN 状态。
 */
class InkvermilionHost {

    private companion object {
        /** 粒径下限（微米，判据①）。 */
        const val GRAIN_MIN = 5f

        /** 粒径上限（微米，判据①）。 */
        const val GRAIN_MAX = 60f

        /** 粒径理想值：越近粒径项越高（判据③）。 */
        const val GRAIN_IDEAL = 20f

        /** 粒径离差折算跨度：|粒径−20| 除以 60（判据③）。 */
        const val GRAIN_SPAN = 60f

        /** 胶矾比下限（判据②）。 */
        const val ALUM_MIN = 0f

        /** 胶矾比上限（判据②）。 */
        const val ALUM_MAX = 1f

        /** 粒径项权重（判据③）。 */
        const val GRAIN_WEIGHT = 0.6f

        /** 胶矾项权重（判据③）。 */
        const val ALUM_WEIGHT = 0.4f

        /** 饱和度下限（判据③）。 */
        const val SAT_MIN = 0f

        /** 饱和度上限（判据③）。 */
        const val SAT_MAX = 1f

        /** 滞笔闸门：胶矾比严格大于 0.75 才计入（判据④）。 */
        const val CLOG_GATE = 0.75f
    }

    /** 当前墨快照（不可变，外部只读）。 */
    var state: VermilionState = VermilionState(
        spec = VermilionSpec(grainMicron = GRAIN_MIN, alumRatio = ALUM_MIN),
        saturation = 0f,
        clogging = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkvermilionStage = InkvermilionStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkvermilionMark = InkvermilionMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkvermilionStats = InkvermilionStats.Empty
        private set

    /** 当前粒径（已钳制）。 */
    private var grain: Float = GRAIN_MIN

    /** 当前胶矾比（已钳制）。 */
    private var alum: Float = ALUM_MIN

    /** 是否已设粒径（判据⑥ Empty 口径）。 */
    private var grainKnown: Boolean = false

    /** 是否已设胶矾；未设前不触发滞笔标记，避免空数据误报。 */
    private var alumKnown: Boolean = false

    /** 当前滞笔标记（快照回读）。 */
    private var clogging: Boolean = false

    /** 当前正色饱和度（快照回读）。 */
    private var saturation: Float = 0f

    /** 上一条原始粒径；用于判据⑤幂等比对。 */
    private var rawGrain: Float? = null

    /** 上一条原始胶矾比；用于判据⑤幂等比对。 */
    private var rawAlum: Float? = null

    /** 降级置位：发生过 clamped / clogging 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkvermilionEvent): VermilionState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkvermilionEvent.SetGrain -> onSetGrain(event.g)
            is InkvermilionEvent.SetAlum -> onSetAlum(event.a)
            InkvermilionEvent.Reset -> onReset()
        }
    }

    private fun onSetGrain(g: Float): VermilionState {
        if (stage == InkvermilionStage.Failed) {
            return reject()
        }
        if (!g.isFinite()) {
            fail("粒径含非有限浮点值：$g")
            return publish()
        }
        grainKnown = true

        // 判据⑤：连续同粒同矾幂等，早退不改状态，避免重复累加滞笔 / 钳制计数。
        val idempotent = rawGrain != null && rawGrain == g && rawAlum != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkvermilionMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < GRAIN_MIN || g > GRAIN_MAX
        grain = g.coerceIn(GRAIN_MIN, GRAIN_MAX)
        rawGrain = g

        recomputeSaturation()
        // 滞笔由胶矾闸门共同判定：粒径事件只回读快照标记，不重复累计滞笔计数，避免同态双计。
        clogging = alumKnown && alum > CLOG_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkvermilionMark.CLAMPED
        } else {
            lastMark = InkvermilionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAlum(a: Float): VermilionState {
        if (stage == InkvermilionStage.Failed) {
            return reject()
        }
        // 判据⑥：未设粒径时胶矾上报被拒，快照保持 Empty。
        if (!grainKnown) {
            return reject()
        }
        if (!a.isFinite()) {
            fail("胶矾比含非有限浮点值：$a")
            return publish()
        }
        alumKnown = true

        // 判据⑤：连续同矾同粒幂等，早退不改状态。
        val idempotent = rawGrain != null && rawAlum != null && rawAlum == a
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkvermilionMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < ALUM_MIN || a > ALUM_MAX
        alum = a.coerceIn(ALUM_MIN, ALUM_MAX)
        rawAlum = a

        recomputeSaturation()
        clogging = alum > CLOG_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkvermilionMark.CLAMPED
            }
            clogging -> {
                degraded = true
                stats = stats.copy(cloggingCount = stats.cloggingCount + 1)
                lastMark = InkvermilionMark.CLOGGING
            }
            else -> lastMark = InkvermilionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：饱和度 = min(1, (1 − |粒径−20|/60)×0.6 + 胶矾比×0.4)，再钳到 [0, 1]。 */
    private fun recomputeSaturation() {
        val grainPart = (1 - abs(grain - GRAIN_IDEAL) / GRAIN_SPAN) * GRAIN_WEIGHT
        val alumPart = alum * ALUM_WEIGHT
        val rawSaturation = grainPart + alumPart
        saturation = min(SAT_MAX, rawSaturation.coerceIn(SAT_MIN, SAT_MAX))
    }

    private fun onReset(): VermilionState {
        grain = GRAIN_MIN
        alum = ALUM_MIN
        grainKnown = false
        alumKnown = false
        clogging = false
        saturation = 0f
        rawGrain = null
        rawAlum = null
        degraded = false
        stage = InkvermilionStage.Empty
        reason = null
        lastMark = InkvermilionMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkvermilionStage.Failed) {
            return
        }
        stage = when {
            !grainKnown -> InkvermilionStage.Empty
            degraded -> InkvermilionStage.Degraded
            else -> InkvermilionStage.Ready
        }
    }

    private fun reject(): VermilionState {
        lastMark = InkvermilionMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkvermilionStage.Failed
        lastMark = InkvermilionMark.INVALID
    }

    private fun publish(): VermilionState {
        state = VermilionState(
            spec = VermilionSpec(grainMicron = grain, alumRatio = alum),
            saturation = saturation,
            clogging = clogging,
        )
        return state
    }
}
