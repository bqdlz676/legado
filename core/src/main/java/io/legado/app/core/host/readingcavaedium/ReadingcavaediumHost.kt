package io.legado.app.core.host.readingcavaedium

import io.legado.app.core.host.readingcavaedium.ReadingcavaediumEvent
import io.legado.app.core.host.readingcavaedium.ReadingcavaediumMark
import io.legado.app.core.host.readingcavaedium.ReadingcavaediumStage
import io.legado.app.core.host.readingcavaedium.ReadingcavaediumStats
import io.legado.app.core.host.readingcavaedium.CavaediumSpec
import io.legado.app.core.host.readingcavaedium.CavaediumState

/**
 * 中庭式厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，院宽 / 顶棚率钳制与
 * 返潮判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① courtMm 钳到 [1000, 7000]，越界计 clamped。
 * - ② roofPct 钳到 [0, 100]，越界计 clamped。
 * - ③ brightness = min(1, 院宽/7000×0.5 + (100−顶棚率)/100×0.5)，再钳到 [0,1]。
 * - ④ roofPct > 70 时 damp=true，计 damp。
 * - ⑤ 同院宽 / 顶棚率重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped/damp）/ Empty（未设院宽）/ Failed。
 */
class ReadingcavaediumHost {

    private companion object {
        /** 院宽下限（判据①）。 */
        const val COURT_MIN = 1000

        /** 院宽上限（判据①）。 */
        const val COURT_MAX = 7000

        /** 顶棚率下限（判据②）。 */
        const val ROOF_MIN = 0

        /** 顶棚率上限（判据②）。 */
        const val ROOF_MAX = 100

        /** 返潮阈值：顶棚率严格大于此值判 damp（判据④）。 */
        const val DAMP_ABOVE = 70

        /** 院宽折合明亮度权重（判据③）。 */
        const val WEIGHT_COURT = 0.5f

        /** 顶棚率折合明亮度权重（判据③）。 */
        const val WEIGHT_ROOF = 0.5f
    }

    /** 当前中庭厅快照（不可变，外部只读）；未设院宽时规格为零值。 */
    var state: CavaediumState = CavaediumState(
        spec = CavaediumSpec(courtMm = 0, roofPct = 0),
        brightness = 0f,
        damp = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcavaediumStage = ReadingcavaediumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcavaediumMark = ReadingcavaediumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcavaediumStats = ReadingcavaediumStats.Empty
        private set

    /** 当前院宽；null 表示未设院宽（Empty）。 */
    private var court: Int? = null

    /** 当前顶棚率（判据②）。 */
    private var roof: Int = 0

    /** 是否已设过院宽；未设落 Empty（判据⑥）。 */
    private var courtSet: Boolean = false

    /** 顶棚率是否已设过；用于区分首次下发与同值幂等。 */
    private var roofSet: Boolean = false

    /** 降级置位：发生过 clamped / damp 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcavaediumEvent): CavaediumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcavaediumEvent.SetCourt -> onSetCourt(event.mm)
            is ReadingcavaediumEvent.SetRoof -> onSetRoof(event.pct)
            is ReadingcavaediumEvent.Reset -> onReset()
        }
    }

    private fun onSetCourt(raw: Int): CavaediumState {
        if (stage == ReadingcavaediumStage.Failed) {
            return reject()
        }
        val stored = court
        if (courtSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcavaediumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < COURT_MIN || raw > COURT_MAX
        court = raw.coerceIn(COURT_MIN, COURT_MAX)
        courtSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) ReadingcavaediumMark.CLAMPED else ReadingcavaediumMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRoof(raw: Int): CavaediumState {
        if (stage == ReadingcavaediumStage.Failed) {
            return reject()
        }
        if (!courtSet) {
            return reject()
        }
        if (roofSet && raw == roof) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcavaediumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < ROOF_MIN || raw > ROOF_MAX
        roof = raw.coerceIn(ROOF_MIN, ROOF_MAX)
        roofSet = true
        val damp = roof > DAMP_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (damp) {
            degraded = true
            stats = stats.copy(dampCount = stats.dampCount + 1)
        }
        lastMark = when {
            damp -> ReadingcavaediumMark.DAMP
            clamped -> ReadingcavaediumMark.CLAMPED
            else -> ReadingcavaediumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CavaediumState {
        court = null
        roof = 0
        courtSet = false
        roofSet = false
        degraded = false
        reason = null
        stage = ReadingcavaediumStage.Empty
        lastMark = ReadingcavaediumMark.PLAIN
        return publish()
    }

    /** 明亮度：院宽/7000×0.5 + (100−顶棚率)/100×0.5，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun brightnessOf(): Float {
        val courtPart = (court ?: 0).toFloat() / 7000f * WEIGHT_COURT
        val roofPart = (ROOF_MAX - roof).toFloat() / 100f * WEIGHT_ROOF
        val raw = minOf(1f, courtPart + roofPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 返潮：顶棚率严格大于 70（判据④）。 */
    private fun dampOf(): Boolean = roof > DAMP_ABOVE

    private fun refreshStage() {
        if (stage == ReadingcavaediumStage.Failed) {
            return
        }
        stage = when {
            !courtSet -> ReadingcavaediumStage.Empty
            degraded -> ReadingcavaediumStage.Degraded
            else -> ReadingcavaediumStage.Ready
        }
    }

    private fun reject(): CavaediumState {
        lastMark = ReadingcavaediumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingcavaediumStage.Failed
        lastMark = ReadingcavaediumMark.INVALID
    }

    private fun publish(): CavaediumState {
        val spec = CavaediumSpec(courtMm = court ?: 0, roofPct = roof)
        state = CavaediumState(spec = spec, brightness = brightnessOf(), damp = dampOf())
        return state
    }
}
