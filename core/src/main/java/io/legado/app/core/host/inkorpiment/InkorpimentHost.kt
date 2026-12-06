package io.legado.app.core.host.inkorpiment

import kotlin.math.min

/**
 * 雌黄墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，雌黄钳制、
 * 藤黄调折算与絮凝判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① orpimentG 钳到 [0, 60]，越界计 clamped。
 * - ② glueDensity 钳到 [0, 1]，越界计 clamped。
 * - ③ yellowTone = min(1, 雌黄/60×0.7 + (1 − 胶比重)×0.3)，钳到 [0, 1]。
 * - ④ glueDensity > 0.85 时 flocculent=true，计 flocculent。
 * - ⑤ 同雌黄同胶比重幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / flocculent）/ Empty（未设雌黄）/ Failed。
 */
class InkorpimentHost {

    private companion object {
        /** 雌黄量下限（判据①）。 */
        const val ORP_MIN = 0f

        /** 雌黄量上限（判据①）。 */
        const val ORP_MAX = 60f

        /** 胶比重下限（判据②）。 */
        const val GLUE_MIN = 0f

        /** 胶比重上限（判据②）。 */
        const val GLUE_MAX = 1f

        /** 雌黄折算分母：满藤黄调对应雌黄 60g（判据③）。 */
        const val ORP_BASE = 60f

        /** 雌黄权重（判据③）。 */
        const val ORP_WEIGHT = 0.7f

        /** 胶比重权重（判据③）。 */
        const val GLUE_WEIGHT = 0.3f

        /** 藤黄调归一上限（判据③）。 */
        const val TONE_MAX = 1f

        /** 絮凝阈值：胶比重严格大于该值判絮凝（判据④）。 */
        const val FLOCC_GATE = 0.85f
    }

    /** 当前雌黄墨快照（不可变，外部只读）。 */
    var state: OrpimentState = OrpimentState(
        spec = OrpimentSpec(orpimentG = 0f, glueDensity = 0f),
        yellowTone = 0f,
        flocculent = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkorpimentStage = InkorpimentStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkorpimentMark = InkorpimentMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkorpimentStats = InkorpimentStats.Empty
        private set

    /** 当前雌黄量（已钳制）。 */
    private var orpimentG: Float = 0f

    /** 当前胶比重（已钳制）。 */
    private var glueDensity: Float = 0f

    /** 是否已设雌黄量（判据⑥ Empty 口径）。 */
    private var orpKnown: Boolean = false

    /** 当前絮凝标记（快照回读）。 */
    private var flocculent: Boolean = false

    /** 当前藤黄调（快照回读）。 */
    private var yellowTone: Float = 0f

    /** 上一条原始雌黄量；用于判据⑤幂等比对。 */
    private var rawOrp: Float? = null

    /** 上一条原始胶比重；用于判据⑤幂等比对。 */
    private var rawGlue: Float? = null

    /** 降级置位：发生过 clamped / flocculent 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkorpimentEvent): OrpimentState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkorpimentEvent.SetOrpiment -> onSetOrpiment(event.g)
            is InkorpimentEvent.SetGlue -> onSetGlue(event.d)
            InkorpimentEvent.Reset -> onReset()
        }
    }

    private fun onSetOrpiment(g: Float): OrpimentState {
        if (stage == InkorpimentStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("雌黄量非有限值：$g")
            return state
        }
        orpKnown = true

        // 判据⑤：连续同雌黄同胶比重幂等，早退不改状态，避免重复累加絮凝 / 钳制计数。
        val idempotent = rawOrp != null && rawOrp == g && rawGlue != null && rawGlue == glueDensity
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkorpimentMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < ORP_MIN || g > ORP_MAX
        orpimentG = g.coerceIn(ORP_MIN, ORP_MAX)
        rawOrp = g
        rawGlue = glueDensity

        recomputeTone()
        flocculent = glueDensity > FLOCC_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkorpimentMark.CLAMPED
            }
            flocculent -> {
                degraded = true
                stats = stats.copy(flocculentCount = stats.flocculentCount + 1)
                lastMark = InkorpimentMark.FLOCCULENT
            }
            else -> lastMark = InkorpimentMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGlue(d: Float): OrpimentState {
        if (stage == InkorpimentStage.Failed) {
            return reject()
        }
        // 判据⑥：未设雌黄时胶比重上报被拒，快照保持 Empty。
        if (!orpKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("胶比重非有限值：$d")
            return state
        }

        // 判据⑤：连续同胶比重同雌黄幂等，早退不改状态。
        val idempotent = rawOrp != null && rawGlue != null && rawGlue == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkorpimentMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < GLUE_MIN || d > GLUE_MAX
        glueDensity = d.coerceIn(GLUE_MIN, GLUE_MAX)
        rawGlue = d

        recomputeTone()
        flocculent = glueDensity > FLOCC_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkorpimentMark.CLAMPED
            }
            flocculent -> {
                degraded = true
                stats = stats.copy(flocculentCount = stats.flocculentCount + 1)
                lastMark = InkorpimentMark.FLOCCULENT
            }
            else -> lastMark = InkorpimentMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): OrpimentState {
        orpimentG = 0f
        glueDensity = 0f
        orpKnown = false
        flocculent = false
        yellowTone = 0f
        rawOrp = null
        rawGlue = null
        degraded = false
        stage = InkorpimentStage.Empty
        reason = null
        lastMark = InkorpimentMark.PLAIN
        return publish()
    }

    /** 判据③：藤黄调 = min(1, 雌黄/60×0.7 + (1 − 胶比重)×0.3)，再钳到 [0, 1]。 */
    private fun recomputeTone() {
        val orpRatio = orpimentG / ORP_BASE
        val raw = orpRatio * ORP_WEIGHT + (1f - glueDensity) * GLUE_WEIGHT
        yellowTone = min(TONE_MAX, raw.coerceIn(0f, TONE_MAX))
    }

    private fun refreshStage() {
        if (stage == InkorpimentStage.Failed) {
            return
        }
        stage = when {
            !orpKnown -> InkorpimentStage.Empty
            degraded -> InkorpimentStage.Degraded
            else -> InkorpimentStage.Ready
        }
    }

    private fun reject(): OrpimentState {
        lastMark = InkorpimentMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkorpimentStage.Failed
        lastMark = InkorpimentMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): OrpimentState {
        state = OrpimentState(
            spec = OrpimentSpec(orpimentG = orpimentG, glueDensity = glueDensity),
            yellowTone = yellowTone,
            flocculent = flocculent,
        )
        return state
    }
}
