package io.legado.app.core.host.inkceladon

import kotlin.math.abs
import kotlin.math.min

/**
 * 青瓷墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，釉量与窑温
 * 钳制、青釉温润折算与开片过密判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① glazeG 钳到 [0, 120]，越界计 clamped。
 * - ② kilnTempC 钳到 [1000, 1400]，越界计 clamped。
 * - ③ jadeGlow = min(1, 釉量/120×0.5 + (1-|窑温-1250|/400)×0.5)，钳到 [0, 1]。
 * - ④ kilnTempC > 1330 时 crazed = true，计 crazed。
 * - ⑤ 同釉量同窑温重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / crazed）/ Empty（未设釉量）/ Failed。
 */
class InkceladonHost {

    private companion object {
        /** 釉料量下限（判据①）。 */
        const val GLAZE_MIN = 0f

        /** 釉料量上限（判据①）。 */
        const val GLAZE_MAX = 120f

        /** 窑温下限（判据②）。 */
        const val TEMP_MIN = 1000f

        /** 窑温上限（判据②）。 */
        const val TEMP_MAX = 1400f

        /** 釉量折算分母：满温润对应釉量 120g（判据③）。 */
        const val GLAZE_BASE = 120f

        /** 釉量权重（判据③）。 */
        const val GLAZE_WEIGHT = 0.5f

        /** 窑温理想点：距此越近温润越高（判据③）。 */
        const val TEMP_IDEAL = 1250f

        /** 窑温折算跨度：距理想点 400℃ 折半（判据③）。 */
        const val TEMP_SPAN = 400f

        /** 窑温权重（判据③）。 */
        const val TEMP_WEIGHT = 0.5f

        /** 温润归一上限（判据③）。 */
        const val GLOW_MAX = 1f

        /** 开片阈值：钳制后窑温严格大于该值判开片过密（判据④）。 */
        const val CRAZE_GATE = 1330f
    }

    /** 当前青瓷快照（不可变，外部只读）。 */
    var state: CeladonState = CeladonState(
        spec = CeladonSpec(glazeG = GLAZE_MIN, kilnTempC = TEMP_MIN),
        jadeGlow = 0f,
        crazed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkceladonStage = InkceladonStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkceladonMark = InkceladonMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkceladonStats = InkceladonStats.Empty
        private set

    /** 当前釉料量（已钳制）。 */
    private var glaze: Float = GLAZE_MIN

    /** 当前窑温（已钳制）。 */
    private var temp: Float = TEMP_MIN

    /** 是否已设釉料量（判据⑥ Empty 口径）。 */
    private var glazeKnown: Boolean = false

    /** 当前开片过密标记（快照回读）。 */
    private var crazed: Boolean = false

    /** 当前青釉温润（快照回读）。 */
    private var jadeGlow: Float = 0f

    /** 降级置位：发生过 clamped / crazed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkceladonEvent): CeladonState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkceladonEvent.SetGlaze -> onSetGlaze(event.g)
            is InkceladonEvent.SetTemp -> onSetTemp(event.t)
            InkceladonEvent.Reset -> onReset()
        }
    }

    private fun onSetGlaze(g: Float): CeladonState {
        if (stage == InkceladonStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("釉料量非有限值：$g")
            return state
        }

        val oldGlaze = glaze
        val oldTemp = temp
        val clamped = g < GLAZE_MIN || g > GLAZE_MAX
        glaze = g.coerceIn(GLAZE_MIN, GLAZE_MAX)
        val idempotent = glazeKnown && glaze == oldGlaze && temp == oldTemp
        glazeKnown = true

        recomputeGlow()
        crazed = isCrazed()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkceladonMark.CLAMPED
            }
            crazed -> {
                // 开片归属窑温维度：釉量事件只回读标记，不重复累计 crazedCount。
                degraded = true
                lastMark = InkceladonMark.CRAZED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkceladonMark.IDEMPOTENT
            }
            else -> lastMark = InkceladonMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetTemp(t: Float): CeladonState {
        if (stage == InkceladonStage.Failed) {
            return reject()
        }
        // 判据⑥：未设釉料量时窑温上报被拒，快照保持 Empty。
        if (!glazeKnown) {
            return reject()
        }
        if (t.isNaN() || t.isInfinite()) {
            fail("窑温非有限值：$t")
            return state
        }

        val oldGlaze = glaze
        val oldTemp = temp
        val clamped = t < TEMP_MIN || t > TEMP_MAX
        temp = t.coerceIn(TEMP_MIN, TEMP_MAX)
        val idempotent = glazeKnown && glaze == oldGlaze && temp == oldTemp

        recomputeGlow()
        crazed = isCrazed()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkceladonMark.CLAMPED
            }
            crazed -> {
                degraded = true
                stats = stats.copy(crazedCount = stats.crazedCount + 1)
                lastMark = InkceladonMark.CRAZED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkceladonMark.IDEMPOTENT
            }
            else -> lastMark = InkceladonMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    /** 判据③：温润 = min(1, 釉量/120×0.5 + (1-|窑温-1250|/400)×0.5)，再钳到 [0, 1]。 */
    private fun recomputeGlow() {
        val glazeTerm = glaze / GLAZE_BASE * GLAZE_WEIGHT
        val tempDist = abs(temp - TEMP_IDEAL) / TEMP_SPAN
        val tempTerm = (1f - tempDist) * TEMP_WEIGHT
        jadeGlow = min(GLOW_MAX, (glazeTerm + tempTerm).coerceIn(0f, GLOW_MAX))
    }

    /** 判据④：钳制后窑温严格大于 1330℃ 判开片过密。 */
    private fun isCrazed(): Boolean {
        return temp > CRAZE_GATE
    }

    private fun onReset(): CeladonState {
        glaze = GLAZE_MIN
        temp = TEMP_MIN
        glazeKnown = false
        crazed = false
        jadeGlow = 0f
        degraded = false
        stage = InkceladonStage.Empty
        reason = null
        lastMark = InkceladonMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkceladonStage.Failed) {
            return
        }
        stage = when {
            !glazeKnown -> InkceladonStage.Empty
            degraded -> InkceladonStage.Degraded
            else -> InkceladonStage.Ready
        }
    }

    private fun reject(): CeladonState {
        lastMark = InkceladonMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkceladonStage.Failed
        lastMark = InkceladonMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): CeladonState {
        state = CeladonState(
            spec = CeladonSpec(glazeG = glaze, kilnTempC = temp),
            jadeGlow = jadeGlow,
            crazed = crazed,
        )
        return state
    }
}
