package io.legado.app.core.host.shelfarchitrave

import io.legado.app.core.host.shelfarchitrave.ShelfarchitraveEvent
import io.legado.app.core.host.shelfarchitrave.ShelfarchitraveMark
import io.legado.app.core.host.shelfarchitrave.ShelfarchitraveStage
import io.legado.app.core.host.shelfarchitrave.ShelfarchitraveStats
import io.legado.app.core.host.shelfarchitrave.ArchitraveSpec
import io.legado.app.core.host.shelfarchitrave.ArchitraveState
import kotlin.math.min

/**
 * 檐枋状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，梁高 / 跨度钳制、
 * 刚度折算与下垂判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① beamHeightMm 钳到 [80, 600]，越界计 clamped。
 * - ② spanMm 钳到 [600, 6000]，越界计 clamped。
 * - ③ stiffness = min(1, 梁高/600×0.6 + (6000-跨度)/5400×0.4)，钳到 [0, 1]。
 * - ④ spanMm > 4500 时 sagging=true，计 sagging。
 * - ⑤ 同梁高同跨度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / sagging）/ Empty（未设梁高）/ Failed。
 */
class ShelfarchitraveHost {

    private companion object {
        /** 梁高下限（判据①）。 */
        const val BEAM_MIN = 80f

        /** 梁高上限（判据①）。 */
        const val BEAM_MAX = 600f

        /** 跨度下限（判据②）。 */
        const val SPAN_MIN = 600

        /** 跨度上限（判据②）。 */
        const val SPAN_MAX = 6000

        /** 梁高折算分母：满刚度对应梁高 600mm（判据③）。 */
        const val BEAM_DIV = 600f

        /** 跨度折算分母：6000-600=5400mm（判据③）。 */
        const val SPAN_DIV = 5400f

        /** 刚度归一上限（判据③）。 */
        const val STIFF_MAX = 1f

        /** 下垂阈值：跨度严格大于该值判下垂（判据④）。 */
        const val SAG_GATE = 4500
    }

    /** 当前檐枋快照（不可变，外部只读）。 */
    var state: ArchitraveState = ArchitraveState(
        spec = ArchitraveSpec(beamHeightMm = 0f, spanMm = 0),
        stiffness = 0f,
        sagging = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfarchitraveStage = ShelfarchitraveStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfarchitraveMark = ShelfarchitraveMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfarchitraveStats = ShelfarchitraveStats.Empty
        private set

    /** 当前梁高（已钳制）。 */
    private var beamHeightMm: Float = 0f

    /** 当前跨度（已钳制）。 */
    private var spanMm: Int = 0

    /** 是否已设梁高（判据⑥ Empty 口径）。 */
    private var beamKnown: Boolean = false

    /** 当前下垂标记（快照回读）。 */
    private var sagging: Boolean = false

    /** 当前刚度（快照回读）。 */
    private var stiffness: Float = 0f

    /** 上一条原始梁高；用于判据⑤幂等比对。 */
    private var rawBeam: Float? = null

    /** 上一条原始跨度；用于判据⑤幂等比对。 */
    private var rawSpan: Int? = null

    /** 降级置位：发生过 clamped / sagging 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfarchitraveEvent): ArchitraveState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfarchitraveEvent.SetBeam -> onSetBeam(event.mm)
            is ShelfarchitraveEvent.SetSpan -> onSetSpan(event.mm)
            ShelfarchitraveEvent.Reset -> onReset()
        }
    }

    private fun onSetBeam(mm: Float): ArchitraveState {
        if (stage == ShelfarchitraveStage.Failed) {
            return reject()
        }
        if (mm.isNaN() || mm.isInfinite()) {
            fail("梁高非有限值：$mm")
            return state
        }
        beamKnown = true

        // 判据⑤：连续同梁高同跨度幂等，早退不改状态，避免重复累加下垂 / 钳制计数。
        val idempotent = rawBeam != null && rawBeam == mm && rawSpan != null && rawSpan == spanMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfarchitraveMark.IDEMPOTENT
            return publish()
        }

        val clamped = mm < BEAM_MIN || mm > BEAM_MAX
        beamHeightMm = mm.coerceIn(BEAM_MIN, BEAM_MAX)
        rawBeam = mm
        rawSpan = spanMm

        recomputeStiffness()
        sagging = spanMm > SAG_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfarchitraveMark.CLAMPED
            }
            sagging -> {
                degraded = true
                stats = stats.copy(saggingCount = stats.saggingCount + 1)
                lastMark = ShelfarchitraveMark.SAGGING
            }
            else -> lastMark = ShelfarchitraveMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpan(n: Int): ArchitraveState {
        if (stage == ShelfarchitraveStage.Failed) {
            return reject()
        }
        // 判据⑥：未设梁高时跨度上报被拒，快照保持 Empty。
        if (!beamKnown) {
            return reject()
        }

        // 判据⑤：连续同跨度同梁高幂等，早退不改状态。
        val idempotent = rawBeam != null && rawSpan != null && rawSpan == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfarchitraveMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SPAN_MIN || n > SPAN_MAX
        spanMm = n.coerceIn(SPAN_MIN, SPAN_MAX)
        rawSpan = n

        recomputeStiffness()
        sagging = spanMm > SAG_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfarchitraveMark.CLAMPED
            }
            sagging -> {
                degraded = true
                stats = stats.copy(saggingCount = stats.saggingCount + 1)
                lastMark = ShelfarchitraveMark.SAGGING
            }
            else -> lastMark = ShelfarchitraveMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ArchitraveState {
        beamHeightMm = 0f
        spanMm = 0
        beamKnown = false
        sagging = false
        stiffness = 0f
        rawBeam = null
        rawSpan = null
        degraded = false
        stage = ShelfarchitraveStage.Empty
        reason = null
        lastMark = ShelfarchitraveMark.PLAIN
        return publish()
    }

    /** 判据③：刚度 = min(1, 梁高/600×0.6 + (6000-跨度)/5400×0.4)，再钳到 [0, 1]。 */
    private fun recomputeStiffness() {
        val beamRatio = beamHeightMm / BEAM_DIV
        val spanRatio = (SPAN_MAX.toFloat() - spanMm.toFloat()) / SPAN_DIV
        val rawStiffness = beamRatio * 0.6f + spanRatio * 0.4f
        stiffness = min(STIFF_MAX, rawStiffness.coerceIn(0f, STIFF_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelfarchitraveStage.Failed) {
            return
        }
        stage = when {
            !beamKnown -> ShelfarchitraveStage.Empty
            degraded -> ShelfarchitraveStage.Degraded
            else -> ShelfarchitraveStage.Ready
        }
    }

    private fun reject(): ArchitraveState {
        lastMark = ShelfarchitraveMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfarchitraveStage.Failed
        lastMark = ShelfarchitraveMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): ArchitraveState {
        state = ArchitraveState(
            spec = ArchitraveSpec(beamHeightMm = beamHeightMm, spanMm = spanMm),
            stiffness = stiffness,
            sagging = sagging,
        )
        return state
    }
}
