package io.legado.app.core.host.shelfepistyle3

import io.legado.app.core.host.shelfepistyle3.Epistyle3Spec
import io.legado.app.core.host.shelfepistyle3.Epistyle3State
import io.legado.app.core.host.shelfepistyle3.Shelfepistyle3Event
import io.legado.app.core.host.shelfepistyle3.Shelfepistyle3Mark
import io.legado.app.core.host.shelfepistyle3.Shelfepistyle3Stage
import io.legado.app.core.host.shelfepistyle3.ShelfEpistyle3Stats

/**
 * 额枋状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，梁数 / 跨度钳制、
 * 横担感折算与下挠判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① beams 钳到 [1, 7]，越界计 clamped。
 * - ② spanMm 钳到 [1200, 4800]，越界计 clamped。
 * - ③ lintel = min(1, 梁数/7×0.4 + 跨度/4800×0.6)，再钳到 [0,1]。
 * - ④ spanMm > 4000 时 sagging=true，计 sagging（4000 不判）。
 * - ⑤ 同梁数 / 跨度重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / sagging）/ Empty（未设梁数）/ Failed。
 *
 * 备注：本包两个字段恒为 Int，不存在 NaN / 无穷大入口；`fail()` / `INVALID` / `Failed`
 * 为对齐三包四态契约的预留收口，当前公共事件不可达，后续若接入浮点事件须先补有限值校验。
 */
class ShelfEpistyle3Host {

    private companion object {
        /** 梁数下限（判据①）。 */
        const val BEAM_MIN = 1

        /** 梁数上限（判据①）。 */
        const val BEAM_MAX = 7

        /** 跨度下限（毫米，判据②）。 */
        const val SPAN_MIN = 1200

        /** 跨度上限（毫米，判据②）。 */
        const val SPAN_MAX = 4800

        /** 梁数归一基准：7 梁时梁数项为 1（判据③）。 */
        const val BEAM_BASE = 7f

        /** 跨度归一基准：4800 毫米时跨度项为 1（判据③）。 */
        const val SPAN_BASE = 4800f

        /** 梁数项权重（判据③）。 */
        const val BEAM_WEIGHT = 0.4f

        /** 跨度项权重（判据③）。 */
        const val SPAN_WEIGHT = 0.6f

        /** 下挠闸门：跨度严格大于此值判 sagging（判据④）。 */
        const val SAGGING_ABOVE = 4000

        /** 横担感下限（判据③）。 */
        const val LINTEL_MIN = 0f

        /** 横担感上限（判据③）。 */
        const val LINTEL_MAX = 1f
    }

    /** 当前额枋快照（不可变，外部只读）；未设梁数时规格为区间下限值。 */
    var state: Epistyle3State = Epistyle3State(
        spec = Epistyle3Spec(beams = BEAM_MIN, spanMm = SPAN_MIN),
        lintel = 0f,
        sagging = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfepistyle3Stage = Shelfepistyle3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfepistyle3Mark = Shelfepistyle3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfEpistyle3Stats = ShelfEpistyle3Stats.Empty
        private set

    /** 当前梁数（已钳制）。 */
    private var beams: Int = BEAM_MIN

    /** 当前跨度（已钳制，毫米）。 */
    private var span: Int = SPAN_MIN

    /** 是否已设梁数（判据⑥ Empty 口径）。 */
    private var beamsKnown: Boolean = false

    /** 是否已设跨度；未设前不触发下挠回读，避免空数据误报。 */
    private var spanKnown: Boolean = false

    /** 当前下挠标记（快照回读）。 */
    private var sagging: Boolean = false

    /** 当前横担感（快照回读）。 */
    private var lintel: Float = 0f

    /** 上一条原始梁数；用于判据⑤幂等比对。 */
    private var rawBeams: Int? = null

    /** 上一条原始跨度；用于判据⑤幂等比对。 */
    private var rawSpan: Int? = null

    /** 降级置位：发生过 clamped / sagging 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfepistyle3Event): Epistyle3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfepistyle3Event.SetBeams -> onSetBeams(event.n)
            is Shelfepistyle3Event.SetSpan -> onSetSpan(event.mm)
            Shelfepistyle3Event.Reset -> onReset()
        }
    }

    private fun onSetBeams(n: Int): Epistyle3State {
        if (stage == Shelfepistyle3Stage.Failed) {
            return reject()
        }

        // 判据⑤：两值均已设且梁数未变才幂等，早退不改状态，避免重复累加钳制 / 下挠计数。
        val idempotent = rawBeams != null && rawBeams == n && spanKnown
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfepistyle3Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BEAM_MIN || n > BEAM_MAX
        beams = n.coerceIn(BEAM_MIN, BEAM_MAX)
        rawBeams = n
        beamsKnown = true

        recomputeLintel()
        // 判据④：次维跨度未上报时不据默认零值判下挠；齐套后按 false→true 跃迁落账一次。
        val wasSagging = sagging
        val saggingNow = spanKnown && span > SAGGING_ABOVE
        sagging = saggingNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Shelfepistyle3Mark.CLAMPED
            }
            saggingNow -> {
                degraded = true
                if (!wasSagging) {
                    stats = stats.copy(saggingCount = stats.saggingCount + 1)
                }
                lastMark = Shelfepistyle3Mark.SAGGING
            }
            else -> lastMark = Shelfepistyle3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpan(mm: Int): Epistyle3State {
        if (stage == Shelfepistyle3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设梁数时跨度上报被拒，快照保持 Empty（跨度先于梁数判 rejected）。
        if (!beamsKnown) {
            return reject()
        }

        val idempotent = rawBeams != null && rawSpan != null && rawSpan == mm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfepistyle3Mark.IDEMPOTENT
            return publish()
        }

        val clamped = mm < SPAN_MIN || mm > SPAN_MAX
        span = mm.coerceIn(SPAN_MIN, SPAN_MAX)
        rawSpan = mm
        spanKnown = true

        recomputeLintel()
        val wasSagging = sagging
        val saggingNow = span > SAGGING_ABOVE
        sagging = saggingNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Shelfepistyle3Mark.CLAMPED
            }
            saggingNow -> {
                degraded = true
                if (!wasSagging) {
                    stats = stats.copy(saggingCount = stats.saggingCount + 1)
                }
                lastMark = Shelfepistyle3Mark.SAGGING
            }
            else -> lastMark = Shelfepistyle3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：横担感 = min(1, 梁数/7×0.4 + 跨度/4800×0.6)，再钳到 [0, 1]。 */
    private fun recomputeLintel() {
        val beamPart = beams.toFloat() / BEAM_BASE * BEAM_WEIGHT
        val spanPart = span.toFloat() / SPAN_BASE * SPAN_WEIGHT
        val rawLintel = beamPart + spanPart
        lintel = minOf(LINTEL_MAX, rawLintel.coerceIn(LINTEL_MIN, LINTEL_MAX))
    }

    private fun onReset(): Epistyle3State {
        beams = BEAM_MIN
        span = SPAN_MIN
        beamsKnown = false
        spanKnown = false
        sagging = false
        lintel = 0f
        rawBeams = null
        rawSpan = null
        degraded = false
        stage = Shelfepistyle3Stage.Empty
        reason = null
        lastMark = Shelfepistyle3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Shelfepistyle3Stage.Failed) {
            return
        }
        stage = when {
            !beamsKnown -> Shelfepistyle3Stage.Empty
            degraded -> Shelfepistyle3Stage.Degraded
            else -> Shelfepistyle3Stage.Ready
        }
    }

    private fun reject(): Epistyle3State {
        lastMark = Shelfepistyle3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：Int 字段恒有限，当前无公共路径触发；激活前须先补有限值校验。
        reason = reasonText
        stage = Shelfepistyle3Stage.Failed
        lastMark = Shelfepistyle3Mark.INVALID
    }

    private fun publish(): Epistyle3State {
        state = Epistyle3State(
            spec = Epistyle3Spec(beams = beams, spanMm = span),
            lintel = lintel,
            sagging = sagging,
        )
        return state
    }
}
