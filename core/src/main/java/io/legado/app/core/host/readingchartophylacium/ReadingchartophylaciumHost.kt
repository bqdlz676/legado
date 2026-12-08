package io.legado.app.core.host.readingchartophylacium

import kotlin.math.min

/**
 * 文书库状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，卷盒钳制、
 * 查检效率折算与遗漏判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖
 * 系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① capsae 钳到 [1, 240]，越界计 clamped。
 * - ② catalogDepth 钳到 [1, 6]，越界计 clamped。
 * - ③ retrieval = min(1, 卷盒/240×0.4 + 深度/6×0.6)，钳到 [0, 1]。
 * - ④ catalogDepth < 2 时 missing=true，计 missing。
 * - ⑤ 同盒同深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / missing）/ Empty（未设卷盒）/ Failed。
 *
 * 边界说明：本包两个输入均为 Int，不存在非有限通道；Failed 终态与 INVALID 标记按兄弟包
 * 对称保留，供后续接入异常输入时收口，当前事件集不会主动进入 Failed。
 */
class ReadingchartophylaciumHost {

    private companion object {
        /** 卷盒数下限（判据①）。 */
        const val CAPSA_MIN = 1

        /** 卷盒数上限（判据①）。 */
        const val CAPSA_MAX = 240

        /** 卷盒折算基准：满效率对应卷盒 240（判据③）。 */
        const val CAPSA_BASE = 240f

        /** 编目深度下限（判据②）。 */
        const val DEPTH_MIN = 1

        /** 编目深度上限（判据②）。 */
        const val DEPTH_MAX = 6

        /** 深度折算基准：满效率对应深度 6（判据③）。 */
        const val DEPTH_BASE = 6f

        /** 卷盒项权重（判据③）。 */
        const val CAPSA_WEIGHT = 0.4f

        /** 深度项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.6f

        /** 效率归一上限（判据③）。 */
        const val RETRIEVAL_MAX = 1f

        /** 遗漏深度闸门：编目深度严格小于 2 判遗漏（判据④）。 */
        const val MISSING_DEPTH_MAX = 1
    }

    /** 当前文书库快照（不可变，外部只读）。 */
    var state: ChartophylaciumState = ChartophylaciumState(
        spec = ChartophylaciumSpec(capsae = 0, catalogDepth = 0),
        retrieval = 0f,
        missing = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingchartophylaciumStage = ReadingchartophylaciumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingchartophylaciumMark = ReadingchartophylaciumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingchartophylaciumStats = ReadingchartophylaciumStats.Empty
        private set

    /** 当前卷盒数（已钳制）。 */
    private var capsae: Int = 0

    /** 当前编目深度（已钳制）。 */
    private var depth: Int = 0

    /** 是否已设卷盒数（判据⑥ Empty 口径）。 */
    private var capsaKnown: Boolean = false

    /** 是否已设深度；未设前不触发遗漏标记，避免空数据误报。 */
    private var depthKnown: Boolean = false

    /** 当前遗漏标记（快照回读）。 */
    private var missing: Boolean = false

    /** 当前查检效率（快照回读）。 */
    private var retrieval: Float = 0f

    /** 上一条原始卷盒数；用于判据⑤幂等比对。 */
    private var rawCapsa: Int? = null

    /** 上一条原始深度；用于判据⑤幂等比对。 */
    private var rawDepth: Int? = null

    /** 降级置位：发生过 clamped / missing 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingchartophylaciumEvent): ChartophylaciumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingchartophylaciumEvent.SetCapsae -> onSetCapsae(event.n)
            is ReadingchartophylaciumEvent.SetDepth -> onSetDepth(event.d)
            ReadingchartophylaciumEvent.Reset -> onReset()
        }
    }

    private fun onSetCapsae(n: Int): ChartophylaciumState {
        if (stage == ReadingchartophylaciumStage.Failed) {
            return reject()
        }
        capsaKnown = true

        // 判据⑤：连续同盒同深幂等，早退不改状态，避免重复累加遗漏 / 钳制计数。
        val idempotent = rawCapsa != null && rawCapsa == n && rawDepth != null && rawDepth == depth
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingchartophylaciumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < CAPSA_MIN || n > CAPSA_MAX
        capsae = n.coerceIn(CAPSA_MIN, CAPSA_MAX)
        rawCapsa = n
        // 深度尚未上报时不得用占位 0 充当原始深度，否则首条深度被误判幂等而漏计钳制。

        recomputeRetrieval()
        // 遗漏由深度与卷盒双闸门判定：卷盒事件只回读快照标记，不重复累计遗漏计数，避免同态双计。
        missing = depthKnown && depth <= MISSING_DEPTH_MAX
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingchartophylaciumMark.CLAMPED
        } else {
            lastMark = ReadingchartophylaciumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(d: Int): ChartophylaciumState {
        if (stage == ReadingchartophylaciumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设卷盒时深度上报被拒，快照保持 Empty。
        if (!capsaKnown) {
            return reject()
        }
        depthKnown = true

        // 判据⑤：连续同深同盒幂等，早退不改状态。
        val idempotent = rawCapsa != null && rawDepth != null && rawDepth == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingchartophylaciumMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        depth = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = d

        recomputeRetrieval()
        missing = depth <= MISSING_DEPTH_MAX
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingchartophylaciumMark.CLAMPED
            }
            missing -> {
                degraded = true
                stats = stats.copy(missingCount = stats.missingCount + 1)
                lastMark = ReadingchartophylaciumMark.MISSING
            }
            else -> lastMark = ReadingchartophylaciumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：效率 = min(1, 卷盒/240×0.4 + 深度/6×0.6)，再钳到 [0, 1]。 */
    private fun recomputeRetrieval() {
        val capsaPart = capsae.toFloat() / CAPSA_BASE * CAPSA_WEIGHT
        val depthPart = depth.toFloat() / DEPTH_BASE * DEPTH_WEIGHT
        val rawRetrieval = capsaPart + depthPart
        retrieval = min(RETRIEVAL_MAX, rawRetrieval.coerceIn(0f, RETRIEVAL_MAX))
    }

    private fun onReset(): ChartophylaciumState {
        capsae = 0
        depth = 0
        capsaKnown = false
        depthKnown = false
        missing = false
        retrieval = 0f
        rawCapsa = null
        rawDepth = null
        degraded = false
        stage = ReadingchartophylaciumStage.Empty
        reason = null
        lastMark = ReadingchartophylaciumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingchartophylaciumStage.Failed) {
            return
        }
        stage = when {
            !capsaKnown -> ReadingchartophylaciumStage.Empty
            degraded -> ReadingchartophylaciumStage.Degraded
            else -> ReadingchartophylaciumStage.Ready
        }
    }

    private fun reject(): ChartophylaciumState {
        lastMark = ReadingchartophylaciumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 终态保留收口：当前 Int 事件集不触发，留待后续接入异常输入时置 Failed 并给原因。
        reason = reasonText
        stage = ReadingchartophylaciumStage.Failed
        lastMark = ReadingchartophylaciumMark.INVALID
    }

    private fun publish(): ChartophylaciumState {
        state = ChartophylaciumState(
            spec = ChartophylaciumSpec(capsae = capsae, catalogDepth = depth),
            retrieval = retrieval,
            missing = missing,
        )
        return state
    }
}
