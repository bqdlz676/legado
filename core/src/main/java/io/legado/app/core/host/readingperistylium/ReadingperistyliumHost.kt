package io.legado.app.core.host.readingperistylium

import kotlin.math.min

/**
 * 环柱廊院状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱列 / 院宽钳制、
 * 通畅度折算与遮光判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① columns 钳到 [4, 96]，越界计 clamped。
 * - ② courtWidthM 钳到 [2, 30]，越界计 clamped。
 * - ③ circulation = min(1, 柱列/96×0.4 + 院宽/30×0.6)，钳到 [0, 1]。
 * - ④ courtWidthM < 4 米时 shaded=true，计 shaded。
 * - ⑤ 同柱列同院宽幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / shaded）/ Empty（未设柱列）/ Failed。
 */
class ReadingperistyliumHost {

    private companion object {
        /** 柱列数下限（判据①）。 */
        const val COL_MIN = 4

        /** 柱列数上限（判据①）。 */
        const val COL_MAX = 96

        /** 柱列折算基准：96 柱时柱列项为 1（判据③）。 */
        const val COL_BASE = 96f

        /** 院心宽下限（判据②）。 */
        const val COURT_MIN = 2f

        /** 院心宽上限（判据②）。 */
        const val COURT_MAX = 30f

        /** 柱列项通畅度权重（判据③）。 */
        const val COL_WEIGHT = 0.4f

        /** 院宽项通畅度权重（判据③）。 */
        const val COURT_WEIGHT = 0.6f

        /** 通畅度下限（判据③）。 */
        const val CIRC_MIN = 0f

        /** 通畅度上限（判据③）。 */
        const val CIRC_MAX = 1f

        /** 遮光闸门：院心宽严格小于 4 米才计入（判据④）。 */
        const val SHADE_GATE = 4f
    }

    /** 当前环柱廊院快照（不可变，外部只读）。 */
    var state: PeristyliumState = PeristyliumState(
        spec = PeristyliumSpec(columns = COL_MIN, courtWidthM = COURT_MIN),
        circulation = 0f,
        shaded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingperistyliumStage = ReadingperistyliumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingperistyliumMark = ReadingperistyliumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingperistyliumStats = ReadingperistyliumStats.Empty
        private set

    /** 当前柱列数（已钳制）。 */
    private var columns: Int = COL_MIN

    /** 当前院心宽（已钳制）。 */
    private var court: Float = COURT_MIN

    /** 是否已设柱列数（判据⑥ Empty 口径）。 */
    private var columnsKnown: Boolean = false

    /** 是否已设院宽；未设前不触发遮光标记，避免空数据误报。 */
    private var courtKnown: Boolean = false

    /** 当前遮光标记（快照回读）。 */
    private var shaded: Boolean = false

    /** 当前通畅度（快照回读）。 */
    private var circulation: Float = 0f

    /** 上一条原始柱列；用于判据⑤幂等比对。 */
    private var rawColumns: Int? = null

    /** 上一条原始院宽；用于判据⑤幂等比对。 */
    private var rawCourt: Float? = null

    /** 降级置位：发生过 clamped / shaded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingperistyliumEvent): PeristyliumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingperistyliumEvent.SetColumns -> onSetColumns(event.n)
            is ReadingperistyliumEvent.SetCourt -> onSetCourt(event.v)
            ReadingperistyliumEvent.Reset -> onReset()
        }
    }

    private fun onSetColumns(n: Int): PeristyliumState {
        if (stage == ReadingperistyliumStage.Failed) {
            return reject()
        }
        columnsKnown = true

        // 判据⑤：连续同柱列同院宽幂等；守卫按本维 raw 入参 + 另一维已设判定，
        // 幂等不抢先于钳制判定，IDEMPOTENT 不顶掉 CLAMPED。
        val idempotent = rawColumns != null && rawColumns == n && rawCourt != null

        val clamped = n < COL_MIN || n > COL_MAX
        columns = n.coerceIn(COL_MIN, COL_MAX)
        rawColumns = n

        recomputeCirculation()
        // 遮光由院宽闸门判定：柱列事件只回读快照标记，不重复累计遮光计数，避免同态双计。
        shaded = courtKnown && court < SHADE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingperistyliumMark.CLAMPED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingperistyliumMark.IDEMPOTENT
            }
            else -> lastMark = ReadingperistyliumMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetCourt(v: Float): PeristyliumState {
        if (stage == ReadingperistyliumStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("院心宽非有限值：$v")
            return state
        }
        // 判据⑥：未设柱列时院宽上报被拒，快照保持 Empty。
        if (!columnsKnown) {
            return reject()
        }
        courtKnown = true

        // 判据⑤：连续同院宽同柱列幂等；守卫按本维 raw 入参 + 另一维已设判定。
        val idempotent = rawColumns != null && rawCourt != null && rawCourt == v

        val clamped = v < COURT_MIN || v > COURT_MAX
        court = v.coerceIn(COURT_MIN, COURT_MAX)
        rawCourt = v

        recomputeCirculation()
        val wasShaded = shaded
        val shadedNow = court < SHADE_GATE
        shaded = shadedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingperistyliumMark.CLAMPED
            }
            shadedNow -> {
                degraded = true
                if (!wasShaded) {
                    stats = stats.copy(shadedCount = stats.shadedCount + 1)
                }
                lastMark = ReadingperistyliumMark.SHADED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingperistyliumMark.IDEMPOTENT
            }
            else -> lastMark = ReadingperistyliumMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    /** 判据③：通畅度 = min(1, 柱列/96×0.4 + 院宽/30×0.6)，再钳到 [0, 1]。 */
    private fun recomputeCirculation() {
        val columnsPart = columns.toFloat() / COL_BASE * COL_WEIGHT
        val courtPart = court / COURT_MAX * COURT_WEIGHT
        val rawCirc = columnsPart + courtPart
        circulation = min(CIRC_MAX, rawCirc.coerceIn(CIRC_MIN, CIRC_MAX))
    }

    private fun onReset(): PeristyliumState {
        columns = COL_MIN
        court = COURT_MIN
        columnsKnown = false
        courtKnown = false
        shaded = false
        circulation = 0f
        rawColumns = null
        rawCourt = null
        degraded = false
        stage = ReadingperistyliumStage.Empty
        reason = null
        lastMark = ReadingperistyliumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingperistyliumStage.Failed) {
            return
        }
        stage = when {
            !columnsKnown -> ReadingperistyliumStage.Empty
            degraded -> ReadingperistyliumStage.Degraded
            else -> ReadingperistyliumStage.Ready
        }
    }

    private fun reject(): PeristyliumState {
        lastMark = ReadingperistyliumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingperistyliumStage.Failed
        lastMark = ReadingperistyliumMark.INVALID
    }

    private fun publish(): PeristyliumState {
        state = PeristyliumState(
            spec = PeristyliumSpec(columns = columns, courtWidthM = court),
            circulation = circulation,
            shaded = shaded,
        )
        return state
    }
}
