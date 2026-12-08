package io.legado.app.core.host.readingambulatio

import io.legado.app.core.host.readingambulatio.AmbulatioSpec
import io.legado.app.core.host.readingambulatio.AmbulatioState
import io.legado.app.core.host.readingambulatio.ReadingambulatioEvent
import io.legado.app.core.host.readingambulatio.ReadingambulatioMark
import io.legado.app.core.host.readingambulatio.ReadingambulatioStage
import io.legado.app.core.host.readingambulatio.ReadingambulatioStats

/**
 * 园径状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，园径 / 绿篱钳制与
 * 空旷判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① gardenMm 钳到 [1500, 7000]，越界计 clamped。
 * - ② hedges 钳到 [0, 10]，越界计 clamped；未设园径时先到的绿篱动作被拒。
 * - ③ calm = 绿篱/10×0.6 + (7000−园径)/5500×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ gardenMm > 5500 时 open=true，计 open（5500 不判）。
 * - ⑤ 同 garden / hedges 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / open）/ Empty（未设园径）/ Failed。
 */
class ReadingambulatioHost {

    private companion object {
        /** 园径下限（判据①）。 */
        const val GARDEN_MIN = 1500

        /** 园径上限（判据①）。 */
        const val GARDEN_MAX = 7000

        /** 绿篱数下限（判据②）。 */
        const val HEDGES_MIN = 0

        /** 绿篱数上限（判据②）。 */
        const val HEDGES_MAX = 10

        /** 空旷阈值：园径严格大于此值判 open（判据④）。 */
        const val OPEN_ABOVE = 5500

        /** 园径折合静心度跨度（判据③）：7000 − 1500。 */
        const val GARDEN_SPAN = 5500

        /** 绿篱折合静心度权重（判据③）。 */
        const val WEIGHT_HEDGES = 0.6f

        /** 园径折合静心度权重（判据③）。 */
        const val WEIGHT_GARDEN = 0.4f
    }

    /** 当前园径快照（不可变，外部只读）；未设园径时规格为零值。 */
    var state: AmbulatioState = AmbulatioState(
        spec = AmbulatioSpec(gardenMm = 0, hedges = 0),
        calm = 0f,
        open = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingambulatioStage = ReadingambulatioStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingambulatioMark = ReadingambulatioMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingambulatioStats = ReadingambulatioStats.Empty
        private set

    /** 当前园径长度；null 表示未设园径（Empty）。 */
    private var gardenMm: Int? = null

    /** 当前绿篱数（判据②）。 */
    private var hedges: Int = HEDGES_MIN

    /** 是否已设过园径；未设落 Empty（判据⑥）。 */
    private var gardenSet: Boolean = false

    /** 绿篱是否已设过；用于区分首次下发与同值幂等。 */
    private var hedgesSet: Boolean = false

    /** 降级置位：发生过 clamped / open 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingambulatioEvent): AmbulatioState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingambulatioEvent.SetGarden -> onSetGarden(event.mm)
            is ReadingambulatioEvent.SetHedges -> onSetHedges(event.n)
            is ReadingambulatioEvent.Reset -> onReset()
        }
    }

    private fun onSetGarden(raw: Int): AmbulatioState {
        if (stage == ReadingambulatioStage.Failed) {
            return reject()
        }
        val stored = gardenMm
        if (gardenSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingambulatioMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < GARDEN_MIN || raw > GARDEN_MAX
        gardenMm = raw.coerceIn(GARDEN_MIN, GARDEN_MAX)
        gardenSet = true
        val open = (gardenMm ?: GARDEN_MAX) > OPEN_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (open) {
            degraded = true
            stats = stats.copy(openCount = stats.openCount + 1)
        }
        lastMark = when {
            open -> ReadingambulatioMark.OPEN
            clamped -> ReadingambulatioMark.CLAMPED
            else -> ReadingambulatioMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetHedges(raw: Int): AmbulatioState {
        if (stage == ReadingambulatioStage.Failed) {
            return reject()
        }
        if (!gardenSet) {
            return reject()
        }
        if (hedgesSet && raw == hedges) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingambulatioMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < HEDGES_MIN || raw > HEDGES_MAX
        hedges = raw.coerceIn(HEDGES_MIN, HEDGES_MAX)
        hedgesSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            openOf() -> ReadingambulatioMark.OPEN
            clamped -> ReadingambulatioMark.CLAMPED
            else -> ReadingambulatioMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): AmbulatioState {
        gardenMm = null
        hedges = HEDGES_MIN
        gardenSet = false
        hedgesSet = false
        degraded = false
        reason = null
        stage = ReadingambulatioStage.Empty
        lastMark = ReadingambulatioMark.PLAIN
        return publish()
    }

    /** 静心度：绿篱/10×0.6 + (7000−园径)/5500×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun calmOf(): Float {
        val hedgePart = hedges.toFloat() / HEDGES_MAX.toFloat() * WEIGHT_HEDGES
        val gardenPart = (GARDEN_MAX - (gardenMm ?: GARDEN_MAX)).toFloat() / GARDEN_SPAN.toFloat() * WEIGHT_GARDEN
        val raw = minOf(1f, hedgePart + gardenPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 空旷：园径严格大于 5500（判据④）。 */
    private fun openOf(): Boolean = (gardenMm ?: GARDEN_MAX) > OPEN_ABOVE

    private fun refreshStage() {
        if (stage == ReadingambulatioStage.Failed) {
            return
        }
        stage = when {
            !gardenSet -> ReadingambulatioStage.Empty
            degraded -> ReadingambulatioStage.Degraded
            else -> ReadingambulatioStage.Ready
        }
    }

    private fun reject(): AmbulatioState {
        lastMark = ReadingambulatioMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): AmbulatioState {
        val spec = AmbulatioSpec(gardenMm = gardenMm ?: 0, hedges = hedges)
        state = AmbulatioState(spec = spec, calm = calmOf(), open = openOf())
        return state
    }
}
