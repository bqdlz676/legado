package io.legado.app.core.host.inkfiligree

import io.legado.app.core.host.inkfiligree.FiligreeSpec
import io.legado.app.core.host.inkfiligree.FiligreeState
import io.legado.app.core.host.inkfiligree.InkfiligreeEvent
import io.legado.app.core.host.inkfiligree.InkfiligreeMark
import io.legado.app.core.host.inkfiligree.InkfiligreeStage
import io.legado.app.core.host.inkfiligree.InkfiligreeStats
import kotlin.math.min

/**
 * 墨镂状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，孔数 / 细度钳制、
 * 精微度折算与破碎判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① openworkCount 钳到 [4, 40]，越界计 clamped。
 * - ② inkThreadFineness 钳到 [0, 1]，越界计 clamped。
 * - ③ intricacy = min(1, openworkCount/40 × 0.5 + inkThreadFineness × 0.5)，钳到 [0, 1]。
 * - ④ inkThreadFineness < 0.15 时 fractured=true，计 fractured。
 * - ⑤ 同孔数同细度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / fractured）/ Empty（未设镂空）/ Failed。
 */
class InkfiligreeHost {

    private companion object {
        /** 孔数下限（判据①）。 */
        const val OPEN_MIN = 4

        /** 孔数上限（判据①）。 */
        const val OPEN_MAX = 40

        /** 细度下限（判据②）。 */
        const val FINENESS_MIN = 0f

        /** 细度上限（判据②）。 */
        const val FINENESS_MAX = 1f

        /** 孔数满档基准：40 孔时孔数比为 1（判据③）。 */
        const val OPEN_BASE = 40f

        /** 孔数项权重（判据③）。 */
        const val OPEN_WEIGHT = 0.5f

        /** 细度项权重（判据③）。 */
        const val FINENESS_WEIGHT = 0.5f

        /** 精微度下限（判据③）。 */
        const val INTRICACY_MIN = 0f

        /** 精微度上限（判据③）。 */
        const val INTRICACY_MAX = 1f

        /** 破碎闸门：细度严格小于 0.15 才破碎（判据④）。 */
        const val FRACT_GATE = 0.15f
    }

    /** 当前镂饰快照（不可变，外部只读）。 */
    var state: FiligreeState = FiligreeState(
        spec = FiligreeSpec(openworkCount = 4, inkThreadFineness = 0f),
        intricacy = 0f,
        fractured = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkfiligreeStage = InkfiligreeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkfiligreeMark = InkfiligreeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkfiligreeStats = InkfiligreeStats.Empty
        private set

    /** 当前镂空孔数（已钳制）。 */
    private var openworkCount: Int = 4

    /** 当前墨丝细度（已钳制）。 */
    private var fineness: Float = 0f

    /** 是否已设镂空孔数（判据⑥ Empty 口径）。 */
    private var openworkKnown: Boolean = false

    /** 是否已设细度；未设前默认 0 不触发破碎标记，避免空数据误报。 */
    private var finenessKnown: Boolean = false

    /** 当前破碎标记（快照回读）。 */
    private var fractured: Boolean = false

    /** 当前精微度（快照回读）。 */
    private var intricacy: Float = 0f

    /** 上一条原始孔数；用于判据⑤幂等比对。 */
    private var rawOpenwork: Int? = null

    /** 上一条原始细度；用于判据⑤幂等比对。 */
    private var rawFineness: Float? = null

    /** 降级置位：发生过 clamped / fractured 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkfiligreeEvent): FiligreeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkfiligreeEvent.SetOpenwork -> onSetOpenwork(event.n)
            is InkfiligreeEvent.SetFineness -> onSetFineness(event.f)
            InkfiligreeEvent.Reset -> onReset()
        }
    }

    private fun onSetOpenwork(n: Int): FiligreeState {
        if (stage == InkfiligreeStage.Failed) {
            return reject()
        }
        openworkKnown = true

        // 判据⑤：连续同孔数同细度幂等，早退不改状态，避免重复累加破碎 / 钳制计数。
        val idempotent = rawOpenwork != null && rawOpenwork == n && rawFineness != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkfiligreeMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < OPEN_MIN || n > OPEN_MAX
        openworkCount = n.coerceIn(OPEN_MIN, OPEN_MAX)
        rawOpenwork = n

        recomputeIntricacy()
        // 破碎由细度维度判定：孔数事件只回读快照标记，不重复累计破碎计数，避免同态双计。
        fractured = finenessKnown && fineness < FRACT_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkfiligreeMark.CLAMPED
        } else {
            lastMark = InkfiligreeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetFineness(f: Float): FiligreeState {
        if (stage == InkfiligreeStage.Failed) {
            return reject()
        }
        // 判据⑥：未设镂空时细度上报被拒，快照保持 Empty。
        if (!openworkKnown) {
            return reject()
        }
        if (f.isNaN() || f.isInfinite()) {
            fail("墨丝细度非有限值：$f")
            return state
        }
        finenessKnown = true

        // 判据⑤：连续同细度同孔数幂等，早退不改状态。
        val idempotent = rawOpenwork != null && rawFineness != null && rawFineness == f
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkfiligreeMark.IDEMPOTENT
            return publish()
        }

        val clamped = f < FINENESS_MIN || f > FINENESS_MAX
        fineness = f.coerceIn(FINENESS_MIN, FINENESS_MAX)
        rawFineness = f

        recomputeIntricacy()
        fractured = fineness < FRACT_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkfiligreeMark.CLAMPED
            }
            fractured -> {
                degraded = true
                stats = stats.copy(fracturedCount = stats.fracturedCount + 1)
                lastMark = InkfiligreeMark.FRACTURED
            }
            else -> lastMark = InkfiligreeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：精微度 = min(1, 孔数/40×0.5 + 细度×0.5)，再钳到 [0, 1]。 */
    private fun recomputeIntricacy() {
        val openPart = openworkCount.toFloat() / OPEN_BASE * OPEN_WEIGHT
        val finenessPart = fineness * FINENESS_WEIGHT
        val rawIntricacy = openPart + finenessPart
        intricacy = min(INTRICACY_MAX, rawIntricacy.coerceIn(INTRICACY_MIN, INTRICACY_MAX))
    }

    private fun onReset(): FiligreeState {
        openworkCount = 4
        fineness = 0f
        openworkKnown = false
        finenessKnown = false
        fractured = false
        intricacy = 0f
        rawOpenwork = null
        rawFineness = null
        degraded = false
        stage = InkfiligreeStage.Empty
        reason = null
        lastMark = InkfiligreeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkfiligreeStage.Failed) {
            return
        }
        stage = when {
            !openworkKnown -> InkfiligreeStage.Empty
            degraded -> InkfiligreeStage.Degraded
            else -> InkfiligreeStage.Ready
        }
    }

    private fun reject(): FiligreeState {
        lastMark = InkfiligreeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkfiligreeStage.Failed
        lastMark = InkfiligreeMark.INVALID
    }

    private fun publish(): FiligreeState {
        state = FiligreeState(
            spec = FiligreeSpec(openworkCount = openworkCount, inkThreadFineness = fineness),
            intricacy = intricacy,
            fractured = fractured,
        )
        return state
    }
}
