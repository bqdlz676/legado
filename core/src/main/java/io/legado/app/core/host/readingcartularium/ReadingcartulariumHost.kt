package io.legado.app.core.host.readingcartularium

import io.legado.app.core.host.readingcartularium.CartulariumSpec
import io.legado.app.core.host.readingcartularium.CartulariumState
import io.legado.app.core.host.readingcartularium.ReadingcartulariumEvent
import io.legado.app.core.host.readingcartularium.ReadingcartulariumMark
import io.legado.app.core.host.readingcartularium.ReadingcartulariumStage
import io.legado.app.core.host.readingcartularium.ReadingcartulariumStats

/**
 * 档案房状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柜数 / 区间钳制与
 * 缺卷判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cabinets 钳到 [1, 140]，越界计 clamped。
 * - ② yearRange 钳到 [1, 200]，越界计 clamped。
 * - ③ hitRate = 柜数/140×0.6 + (200 − 区间)/200×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ cabinets×5 < yearRange 时 missingFile=true，计 missingFile。
 * - ⑤ 同 cabinets / range 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / missingFile）/ Empty（未设柜数）/ Failed。
 */
class ReadingcartulariumHost {

    private companion object {
        /** 柜数下限（判据①）。 */
        const val CABINETS_MIN = 1

        /** 柜数上限（判据①）。 */
        const val CABINETS_MAX = 140

        /** 区间下限（判据②）。 */
        const val RANGE_MIN = 1

        /** 区间上限（判据②）。 */
        const val RANGE_MAX = 200

        /** 柜数折合命中率权重（判据③）。 */
        const val WEIGHT_CABINETS = 0.6f

        /** 区间折合命中率权重（判据③）。 */
        const val WEIGHT_RANGE = 0.4f

        /** 每柜可覆盖的编年卷数；柜数×5 仍小于区间即缺卷（判据④）。 */
        const val VOLUMES_PER_CABINET = 5
    }

    /** 当前档案房快照（不可变，外部只读）；未设柜数时规格为零值。 */
    var state: CartulariumState = CartulariumState(
        spec = CartulariumSpec(cabinets = 0, yearRange = 0),
        hitRate = 0f,
        missingFile = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcartulariumStage = ReadingcartulariumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcartulariumMark = ReadingcartulariumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcartulariumStats = ReadingcartulariumStats.Empty
        private set

    /** 当前案卷柜数；null 表示未设柜数（Empty）。 */
    private var cabinets: Int? = null

    /** 当前编年区间跨度（判据②）。 */
    private var yearRange: Int = 0

    /** 是否已设过柜数；未设落 Empty（判据⑥）。 */
    private var cabinetsSet: Boolean = false

    /** 区间是否已设过；用于区分首次下发与同值幂等。 */
    private var rangeSet: Boolean = false

    /** 降级置位：发生过 clamped / missingFile 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcartulariumEvent): CartulariumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcartulariumEvent.SetCabinets -> onSetCabinets(event.n)
            is ReadingcartulariumEvent.SetRange -> onSetRange(event.y)
            is ReadingcartulariumEvent.Reset -> onReset()
        }
    }

    private fun onSetCabinets(raw: Int): CartulariumState {
        if (stage == ReadingcartulariumStage.Failed) {
            return reject()
        }
        val stored = cabinets
        if (cabinetsSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcartulariumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < CABINETS_MIN || raw > CABINETS_MAX
        cabinets = raw.coerceIn(CABINETS_MIN, CABINETS_MAX)
        cabinetsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) ReadingcartulariumMark.CLAMPED else ReadingcartulariumMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRange(raw: Int): CartulariumState {
        if (stage == ReadingcartulariumStage.Failed) {
            return reject()
        }
        if (rangeSet && raw == yearRange) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcartulariumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < RANGE_MIN || raw > RANGE_MAX
        yearRange = raw.coerceIn(RANGE_MIN, RANGE_MAX)
        rangeSet = true
        val missing = missingOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (missing) {
            degraded = true
            stats = stats.copy(missingCount = stats.missingCount + 1)
        }
        lastMark = when {
            missing -> ReadingcartulariumMark.MISSING
            clamped -> ReadingcartulariumMark.CLAMPED
            else -> ReadingcartulariumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CartulariumState {
        cabinets = null
        yearRange = 0
        cabinetsSet = false
        rangeSet = false
        degraded = false
        reason = null
        stage = ReadingcartulariumStage.Empty
        lastMark = ReadingcartulariumMark.PLAIN
        return publish()
    }

    /** 命中率：柜数/140×0.6 + (200 − 区间)/200×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun hitRateOf(): Float {
        val cabinetPart = (cabinets ?: 0).toFloat() / CABINETS_MAX.toFloat() * WEIGHT_CABINETS
        val rangePart = (RANGE_MAX - yearRange).toFloat() / RANGE_MAX.toFloat() * WEIGHT_RANGE
        val raw = minOf(1f, cabinetPart + rangePart)
        return raw.coerceIn(0f, 1f)
    }

    /** 缺卷：柜数×5 严格小于区间（判据④）。 */
    private fun missingOf(): Boolean {
        val stored = cabinets ?: return false
        return stored * VOLUMES_PER_CABINET < yearRange
    }

    private fun refreshStage() {
        if (stage == ReadingcartulariumStage.Failed) {
            return
        }
        stage = when {
            !cabinetsSet -> ReadingcartulariumStage.Empty
            degraded -> ReadingcartulariumStage.Degraded
            else -> ReadingcartulariumStage.Ready
        }
    }

    private fun reject(): CartulariumState {
        lastMark = ReadingcartulariumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingcartulariumStage.Failed
        lastMark = ReadingcartulariumMark.INVALID
    }

    private fun publish(): CartulariumState {
        val spec = CartulariumSpec(cabinets = cabinets ?: 0, yearRange = yearRange)
        state = CartulariumState(spec = spec, hitRate = hitRateOf(), missingFile = missingOf())
        return state
    }
}
