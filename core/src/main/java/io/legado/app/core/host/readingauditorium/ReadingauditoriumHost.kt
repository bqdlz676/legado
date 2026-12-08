package io.legado.app.core.host.readingauditorium

import kotlin.math.min

/**
 * 听读堂状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，座序钳制、
 * 听闻清晰度折算与混响判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① seatRows 钳到 [1, 40]，越界计 clamped。
 * - ② sources 钳到 [1, 8]，越界计 clamped。
 * - ③ clarity = min(1, (40-座序)/39×0.5 + 声源/8×0.5)，钳到 [0, 1]。
 * - ④ sources > 5 时 reverberant=true，计 reverberant。
 * - ⑤ 同座序同声源幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / reverberant）/ Empty（未设座序）/ Failed。
 *
 * 边界说明：本契约两个入参均为 Int，不存在非有限浮点输入；Failed 分支保留给
 * 内部不变量破裂（如归一结果出现 NaN），公开事件集当前不会进入 Failed。
 */
class ReadingauditoriumHost {

    private companion object {
        /** 座序排数下限（判据①）。 */
        const val ROWS_MIN = 1

        /** 座序排数上限（判据①）。 */
        const val ROWS_MAX = 40

        /** 座序折算跨度：满清晰对应排数 1 到 40，跨 39（判据③）。 */
        const val ROW_SPAN = 39f

        /** 声源数下限（判据②）。 */
        const val SOURCES_MIN = 1

        /** 声源数上限（判据②）。 */
        const val SOURCES_MAX = 8

        /** 声源折算基准：满清晰对应声源 8（判据③）。 */
        const val SOURCE_BASE = 8f

        /** 座序项权重（判据③）。 */
        const val ROW_WEIGHT = 0.5f

        /** 声源项权重（判据③）。 */
        const val SOURCE_WEIGHT = 0.5f

        /** 清晰归一上限（判据③）。 */
        const val CLARITY_MAX = 1f

        /** 混响闸门：声源严格大于 5 判混响（判据④）。 */
        const val REVERB_GATE = 5
    }

    /** 当前听读堂快照（不可变，外部只读）。 */
    var state: AuditoriumState = AuditoriumState(
        spec = AuditoriumSpec(seatRows = 0, sources = 0),
        clarity = 0f,
        reverberant = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingauditoriumStage = ReadingauditoriumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingauditoriumMark = ReadingauditoriumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingauditoriumStats = ReadingauditoriumStats.Empty
        private set

    /** 当前座序排数（已钳制）。 */
    private var seatRows: Int = 0

    /** 当前声源数（已钳制）。 */
    private var sources: Int = 0

    /** 是否已设座序（判据⑥ Empty 口径）。 */
    private var rowsKnown: Boolean = false

    /** 是否已设声源；未设前不触发混响标记，避免空数据误报。 */
    private var sourcesKnown: Boolean = false

    /** 当前混响标记（快照回读）。 */
    private var reverberant: Boolean = false

    /** 当前听闻清晰度（快照回读）。 */
    private var clarity: Float = 0f

    /** 上一条原始座序；用于判据⑤幂等比对。 */
    private var rawRows: Int? = null

    /** 上一条原始声源；用于判据⑤幂等比对。 */
    private var rawSources: Int? = null

    /** 降级置位：发生过 clamped / reverberant 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingauditoriumEvent): AuditoriumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingauditoriumEvent.SetRows -> onSetRows(event.n)
            is ReadingauditoriumEvent.SetSources -> onSetSources(event.k)
            ReadingauditoriumEvent.Reset -> onReset()
        }
    }

    private fun onSetRows(n: Int): AuditoriumState {
        if (stage == ReadingauditoriumStage.Failed) {
            return reject()
        }
        rowsKnown = true

        // 判据⑤：连续同座序同声源幂等，早退不改状态，避免重复累计混响 / 钳制计数。
        val idempotent = rawRows != null && rawRows == n && rawSources != null && rawSources == sources
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingauditoriumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < ROWS_MIN || n > ROWS_MAX
        seatRows = n.coerceIn(ROWS_MIN, ROWS_MAX)
        rawRows = n
        // 声源尚未上报时不得用占位 0 充当原始声源，否则首条声源被误判幂等而漏计钳制。

        recomputeClarity()
        // 混响由声源闸门判定：座序事件只回读快照标记，不重复累计混响计数，也不发混响标记，避免同态双计；
        // 声源未设前不触发混响，避免空数据误报。
        reverberant = sourcesKnown && sources > REVERB_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingauditoriumMark.CLAMPED
        } else {
            lastMark = ReadingauditoriumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSources(k: Int): AuditoriumState {
        if (stage == ReadingauditoriumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设座序时声源上报被拒，快照保持 Empty。
        if (!rowsKnown) {
            return reject()
        }
        sourcesKnown = true

        // 判据⑤：连续同声源同座序幂等，早退不改状态。
        val idempotent = rawRows != null && rawSources != null && rawSources == k
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingauditoriumMark.IDEMPOTENT
            return publish()
        }

        val clamped = k < SOURCES_MIN || k > SOURCES_MAX
        sources = k.coerceIn(SOURCES_MIN, SOURCES_MAX)
        rawSources = k

        recomputeClarity()
        reverberant = sources > REVERB_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingauditoriumMark.CLAMPED
            }
            reverberant -> {
                degraded = true
                stats = stats.copy(reverberantCount = stats.reverberantCount + 1)
                lastMark = ReadingauditoriumMark.REVERBERANT
            }
            else -> lastMark = ReadingauditoriumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：清晰 = min(1, (40-座序)/39×0.5 + 声源/8×0.5)，再钳到 [0, 1]。 */
    private fun recomputeClarity() {
        val rowPart = (ROWS_MAX - seatRows).toFloat() / ROW_SPAN * ROW_WEIGHT
        val sourcePart = sources.toFloat() / SOURCE_BASE * SOURCE_WEIGHT
        val rawClarity = rowPart + sourcePart
        clarity = min(CLARITY_MAX, rawClarity.coerceIn(0f, CLARITY_MAX))
    }

    private fun onReset(): AuditoriumState {
        seatRows = 0
        sources = 0
        rowsKnown = false
        sourcesKnown = false
        reverberant = false
        clarity = 0f
        rawRows = null
        rawSources = null
        degraded = false
        stage = ReadingauditoriumStage.Empty
        reason = null
        lastMark = ReadingauditoriumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingauditoriumStage.Failed) {
            return
        }
        stage = when {
            !rowsKnown -> ReadingauditoriumStage.Empty
            degraded -> ReadingauditoriumStage.Degraded
            else -> ReadingauditoriumStage.Ready
        }
    }

    private fun reject(): AuditoriumState {
        lastMark = ReadingauditoriumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 内部不变量破裂进 Failed 属 INVALID 收口；公开事件集当前不会触达本路径。
        reason = reasonText
        stage = ReadingauditoriumStage.Failed
        lastMark = ReadingauditoriumMark.INVALID
    }

    private fun publish(): AuditoriumState {
        state = AuditoriumState(
            spec = AuditoriumSpec(seatRows = seatRows, sources = sources),
            clarity = clarity,
            reverberant = reverberant,
        )
        return state
    }
}
