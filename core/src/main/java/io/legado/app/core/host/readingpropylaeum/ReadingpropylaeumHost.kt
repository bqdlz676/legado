package io.legado.app.core.host.readingpropylaeum

import kotlin.math.min

/**
 * 阅读门廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱数 / 进深钳制、
 * 仪式感折算与遮光判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① columnCount 钳到 [2, 12]，越界计 clamped。
 * - ② depthMm 钳到 [600, 6000]，越界计 clamped。
 * - ③ ceremony = min(1, 柱数/12×0.5 + 进深/6000×0.5)，钳到 [0, 1]。
 * - ④ depthMm > 4000 时 shadowed=true，计 shadowed。
 * - ⑤ 同柱数同进深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / shadowed）/ Empty（未设柱数）/ Failed。
 */
class ReadingpropylaeumHost {

    private companion object {
        /** 柱数下限（判据①）。 */
        const val COL_MIN = 2

        /** 柱数上限（判据①）。 */
        const val COL_MAX = 12

        /** 柱数折算基准：12 柱时柱数项为 1（判据③）。 */
        const val COL_BASE = 12f

        /** 柱数项权重（判据③）。 */
        const val COL_WEIGHT = 0.5f

        /** 进深下限（判据②）。 */
        const val DEPTH_MIN = 600

        /** 进深上限（判据②）。 */
        const val DEPTH_MAX = 6000

        /** 进深折算基准：6000mm 时进深项为 1（判据③）。 */
        const val DEPTH_BASE = 6000f

        /** 进深项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.5f

        /** 仪式感归一上限（判据③）。 */
        const val CEREMONY_MAX = 1f

        /** 遮光闸门：进深严格大于该值判遮光（判据④）。 */
        const val SHADOW_GATE = 4000
    }

    /** 当前门廊快照（不可变，外部只读）。 */
    var state: PropylaeumState = PropylaeumState(
        spec = PropylaeumSpec(columnCount = 0, depthMm = 0),
        ceremony = 0f,
        shadowed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingpropylaeumStage = ReadingpropylaeumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingpropylaeumMark = ReadingpropylaeumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingpropylaeumStats = ReadingpropylaeumStats.Empty
        private set

    /** 当前柱数（已钳制）。 */
    private var columns: Int = 0

    /** 当前进深（已钳制）。 */
    private var depth: Int = 0

    /** 是否已设柱数（判据⑥ Empty 口径）。 */
    private var colsKnown: Boolean = false

    /** 当前遮光标记（快照回读）。 */
    private var shadowed: Boolean = false

    /** 当前仪式感（快照回读）。 */
    private var ceremony: Float = 0f

    /** 上一条原始柱数；用于判据⑤幂等比对。 */
    private var rawCols: Int? = null

    /** 上一条原始进深；用于判据⑤幂等比对。 */
    private var rawDepth: Int? = null

    /** 降级置位：发生过 clamped / shadowed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingpropylaeumEvent): PropylaeumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingpropylaeumEvent.SetColumns -> onSetColumns(event.n)
            is ReadingpropylaeumEvent.SetDepth -> onSetDepth(event.v)
            ReadingpropylaeumEvent.Reset -> onReset()
        }
    }

    private fun onSetColumns(n: Int): PropylaeumState {
        if (stage == ReadingpropylaeumStage.Failed) {
            return reject()
        }
        colsKnown = true

        // 判据⑤：连续同柱同深幂等，早退不改状态，避免重复累加遮光 / 钳制计数。
        val idempotent = rawCols != null && rawCols == n && rawDepth != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpropylaeumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < COL_MIN || n > COL_MAX
        columns = n.coerceIn(COL_MIN, COL_MAX)
        rawCols = n
        rawDepth = depth

        recomputeCeremony()
        shadowed = depth > SHADOW_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpropylaeumMark.CLAMPED
            }
            shadowed -> {
                degraded = true
                stats = stats.copy(shadowedCount = stats.shadowedCount + 1)
                lastMark = ReadingpropylaeumMark.SHADOWED
            }
            else -> lastMark = ReadingpropylaeumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(v: Int): PropylaeumState {
        if (stage == ReadingpropylaeumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设柱数时进深上报被拒，快照保持 Empty。
        if (!colsKnown) {
            return reject()
        }

        // 判据⑤：连续同深同柱幂等，早退不改状态。
        val idempotent = rawCols != null && rawDepth != null && rawDepth == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpropylaeumMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < DEPTH_MIN || v > DEPTH_MAX
        depth = v.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = v

        recomputeCeremony()
        shadowed = depth > SHADOW_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpropylaeumMark.CLAMPED
            }
            shadowed -> {
                degraded = true
                stats = stats.copy(shadowedCount = stats.shadowedCount + 1)
                lastMark = ReadingpropylaeumMark.SHADOWED
            }
            else -> lastMark = ReadingpropylaeumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：仪式感 = min(1, 柱数/12×0.5 + 进深/6000×0.5)，再钳到 [0, 1]。 */
    private fun recomputeCeremony() {
        val colPart = columns.toFloat() / COL_BASE * COL_WEIGHT
        val depthPart = depth.toFloat() / DEPTH_BASE * DEPTH_WEIGHT
        val rawCeremony = colPart + depthPart
        ceremony = min(CEREMONY_MAX, rawCeremony.coerceIn(0f, CEREMONY_MAX))
    }

    private fun onReset(): PropylaeumState {
        columns = 0
        depth = 0
        colsKnown = false
        shadowed = false
        ceremony = 0f
        rawCols = null
        rawDepth = null
        degraded = false
        stage = ReadingpropylaeumStage.Empty
        reason = null
        lastMark = ReadingpropylaeumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingpropylaeumStage.Failed) {
            return
        }
        stage = when {
            !colsKnown -> ReadingpropylaeumStage.Empty
            degraded -> ReadingpropylaeumStage.Degraded
            else -> ReadingpropylaeumStage.Ready
        }
    }

    private fun reject(): PropylaeumState {
        lastMark = ReadingpropylaeumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ReadingpropylaeumStage.Failed
        lastMark = ReadingpropylaeumMark.INVALID
    }

    private fun publish(): PropylaeumState {
        state = PropylaeumState(
            spec = PropylaeumSpec(columnCount = columns, depthMm = depth),
            ceremony = ceremony,
            shadowed = shadowed,
        )
        return state
    }
}
