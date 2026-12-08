package io.legado.app.core.host.readingdiarium

import kotlin.math.min

/**
 * 日志房状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，册数钳制、
 * 检索脉络折算与断档判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① journalCount 钳到 [1, 200]，越界计 clamped。
 * - ② yearSpan 钳到 [1, 100]，越界计 clamped。
 * - ③ continuity = min(1, 册数/200×0.6 + (100−跨度)/100×0.4)，钳到 [0, 1]。
 * - ④ journalCount < yearSpan×2 时 gapped=true，计 gapped。
 * - ⑤ 同册同跨幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / gapped）/ Empty（未设册数）/ Failed。
 */
class ReadingdiariumHost {

    private companion object {
        /** 册数下限（判据①）。 */
        const val JOURNAL_MIN = 1

        /** 册数上限（判据①）。 */
        const val JOURNAL_MAX = 200

        /** 册数折算基准：满脉络对应 200 册（判据③）。 */
        const val JOURNAL_BASE = 200f

        /** 跨度下限（判据②）。 */
        const val SPAN_MIN = 1

        /** 跨度上限（判据②）。 */
        const val SPAN_MAX = 100

        /** 跨度折算基准：满脉络对应跨度 100 年（判据③）。 */
        const val SPAN_BASE = 100f

        /** 册数项权重（判据③）。 */
        const val JOURNAL_WEIGHT = 0.6f

        /** 跨度项权重（判据③）。 */
        const val SPAN_WEIGHT = 0.4f

        /** 检索脉络归一上限（判据③）。 */
        const val CONTINUITY_MAX = 1f
    }

    /** 当前日志房快照（不可变，外部只读）。 */
    var state: DiariumState = DiariumState(
        spec = DiariumSpec(journalCount = 0, yearSpan = 0),
        continuity = 0f,
        gapped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingdiariumStage = ReadingdiariumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingdiariumMark = ReadingdiariumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingdiariumStats = ReadingdiariumStats.Empty
        private set

    /** 当前册数（已钳制）。 */
    private var journals: Int = 0

    /** 当前跨度（已钳制）。 */
    private var span: Int = 0

    /** 是否已设册数（判据⑥ Empty 口径）。 */
    private var journalsKnown: Boolean = false

    /** 是否已设跨度；未设前不触发断档回读，避免空数据误报。 */
    private var spanKnown: Boolean = false

    /** 当前断档标记（快照回读）。 */
    private var gapped: Boolean = false

    /** 当前检索脉络（快照回读）。 */
    private var continuity: Float = 0f

    /** 上一条原始册数；用于判据⑤幂等比对。 */
    private var rawJournals: Int? = null

    /** 上一条原始跨度；用于判据⑤幂等比对。 */
    private var rawSpan: Int? = null

    /** 降级置位：发生过 clamped / gapped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingdiariumEvent): DiariumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingdiariumEvent.SetJournals -> onSetJournals(event.n)
            is ReadingdiariumEvent.SetSpan -> onSetSpan(event.y)
            ReadingdiariumEvent.Reset -> onReset()
        }
    }

    private fun onSetJournals(n: Int): DiariumState {
        if (stage == ReadingdiariumStage.Failed) {
            return reject()
        }
        journalsKnown = true

        // 判据⑤：连续同册同跨幂等，早退不改状态，避免重复累加断档 / 钳制计数。
        val idempotent = rawJournals != null && rawJournals == n && rawSpan != null && rawSpan == span
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingdiariumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < JOURNAL_MIN || n > JOURNAL_MAX
        journals = n.coerceIn(JOURNAL_MIN, JOURNAL_MAX)
        rawJournals = n
        // 跨度尚未上报时不得用占位 0 充当原始跨度，否则首条跨度被误判幂等而漏计钳制。

        recomputeContinuity()
        // 断档由册数与跨度关系判定：跨度事件只回读快照标记，不重复累计断档计数，避免同态双计。
        gapped = journals < span * 2
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingdiariumMark.CLAMPED
        } else {
            lastMark = ReadingdiariumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpan(y: Int): DiariumState {
        if (stage == ReadingdiariumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设册数时跨度上报被拒，快照保持 Empty。
        if (!journalsKnown) {
            return reject()
        }
        spanKnown = true

        // 判据⑤：连续同跨同册幂等，早退不改状态。
        val idempotent = rawSpan != null && rawSpan == y && rawJournals != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingdiariumMark.IDEMPOTENT
            return publish()
        }

        val clamped = y < SPAN_MIN || y > SPAN_MAX
        span = y.coerceIn(SPAN_MIN, SPAN_MAX)
        rawSpan = y

        recomputeContinuity()
        gapped = journals < span * 2
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingdiariumMark.CLAMPED
            }
            gapped -> {
                degraded = true
                stats = stats.copy(gappedCount = stats.gappedCount + 1)
                lastMark = ReadingdiariumMark.GAPPED
            }
            else -> lastMark = ReadingdiariumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：脉络 = min(1, 册数/200×0.6 + (100−跨度)/100×0.4)，再钳到 [0, 1]。 */
    private fun recomputeContinuity() {
        val journalPart = journals.toFloat() / JOURNAL_BASE * JOURNAL_WEIGHT
        val spanPart = (SPAN_BASE - span.toFloat()) / SPAN_BASE * SPAN_WEIGHT
        val rawContinuity = journalPart + spanPart
        continuity = min(CONTINUITY_MAX, rawContinuity.coerceIn(0f, CONTINUITY_MAX))
    }

    private fun onReset(): DiariumState {
        journals = 0
        span = 0
        journalsKnown = false
        spanKnown = false
        gapped = false
        continuity = 0f
        rawJournals = null
        rawSpan = null
        degraded = false
        stage = ReadingdiariumStage.Empty
        reason = null
        lastMark = ReadingdiariumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingdiariumStage.Failed) {
            return
        }
        stage = when {
            !journalsKnown -> ReadingdiariumStage.Empty
            degraded -> ReadingdiariumStage.Degraded
            else -> ReadingdiariumStage.Ready
        }
    }

    private fun reject(): DiariumState {
        lastMark = ReadingdiariumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；本包入参均为 Int，该分支公开事件不可达，保留以对齐四态契约。
        reason = reasonText
        stage = ReadingdiariumStage.Failed
        lastMark = ReadingdiariumMark.INVALID
    }

    private fun publish(): DiariumState {
        state = DiariumState(
            spec = DiariumSpec(journalCount = journals, yearSpan = span),
            continuity = continuity,
            gapped = gapped,
        )
        return state
    }
}
