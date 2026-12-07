package io.legado.app.core.host.readingdiplinthius

import io.legado.app.core.host.readingdiplinthius.ReadingdiplinthiusEvent
import io.legado.app.core.host.readingdiplinthius.ReadingdiplinthiusMark
import io.legado.app.core.host.readingdiplinthius.ReadingdiplinthiusStage
import io.legado.app.core.host.readingdiplinthius.DiplinthiusState
import io.legado.app.core.host.readingdiplinthius.DiplinthiusSpec
import io.legado.app.core.host.readingdiplinthius.ReadingdiplinthiusStats

/**
 * 双砖道状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，排数 / 过道钳制与
 * 拥挤判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① rows 钳到 [1, 10]，越界计 clamped。
 * - ② aisleMm 钳到 [500, 2400]，越界计 clamped。
 * - ③ flow = 过道/2400×0.7 + (10−排数)/9×0.3，取 min(1) 后钳到 [0,1]。
 * - ④ aisleMm < 800 时 jostling=true，计 jostling。
 * - ⑤ 同排数 / 过道宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / jostling）/ Empty（未设排数）/ Failed。
 */
class ReadingdiplinthiusHost {

    private companion object {
        /** 排数下限（判据①）。 */
        const val ROW_MIN = 1

        /** 排数上限（判据①）。 */
        const val ROW_MAX = 10

        /** 过道宽下限（判据②）。 */
        const val AISLE_MIN = 500

        /** 过道宽上限（判据②）。 */
        const val AISLE_MAX = 2400

        /** 拥挤阈值：过道宽严格小于此值判 jostling（判据④）。 */
        const val JOSTLING_BELOW = 800

        /** 过道折算顺畅度权重（判据③）。 */
        const val WEIGHT_AISLE = 0.7f

        /** 排数折算顺畅度权重（判据③）。 */
        const val WEIGHT_ROW = 0.3f

        /** 过道满额宽度（判据③）。 */
        const val AISLE_FULL = 2400

        /** 排数满额数（判据③）。 */
        const val ROW_FULL = 10

        /** 排数折算跨度（判据③）。 */
        const val ROW_SPAN = 9
    }

    /** 当前砖道快照（不可变，外部只读）；未设排数时规格为零值。 */
    var state: DiplinthiusState = DiplinthiusState(
        spec = DiplinthiusSpec(rows = 0, aisleMm = 0),
        flow = 0f,
        jostling = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingdiplinthiusStage = ReadingdiplinthiusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingdiplinthiusMark = ReadingdiplinthiusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingdiplinthiusStats = ReadingdiplinthiusStats.Empty
        private set

    /** 当前排数；null 表示未设排数（Empty）。 */
    private var rows: Int? = null

    /** 当前过道宽（判据②）。 */
    private var aisle: Int = 0

    /** 是否已设过排数；未设落 Empty（判据⑥）。 */
    private var rowsSet: Boolean = false

    /** 过道宽是否已设过；用于区分首次下发与同值幂等。 */
    private var aisleSet: Boolean = false

    /** 降级置位：发生过 clamped / jostling 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingdiplinthiusEvent): DiplinthiusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingdiplinthiusEvent.SetRows -> onSetRows(event.n)
            is ReadingdiplinthiusEvent.SetAisle -> onSetAisle(event.mm)
            is ReadingdiplinthiusEvent.Reset -> onReset()
        }
    }

    private fun onSetRows(raw: Int): DiplinthiusState {
        if (stage == ReadingdiplinthiusStage.Failed) {
            return reject()
        }
        val stored = rows
        if (rowsSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingdiplinthiusMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < ROW_MIN || raw > ROW_MAX
        rows = raw.coerceIn(ROW_MIN, ROW_MAX)
        rowsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) ReadingdiplinthiusMark.CLAMPED else ReadingdiplinthiusMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAisle(raw: Int): DiplinthiusState {
        if (stage == ReadingdiplinthiusStage.Failed) {
            return reject()
        }
        if (!rowsSet) {
            return reject()
        }
        if (aisleSet && raw == aisle) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingdiplinthiusMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < AISLE_MIN || raw > AISLE_MAX
        aisle = raw.coerceIn(AISLE_MIN, AISLE_MAX)
        aisleSet = true
        val jostling = aisle < JOSTLING_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (jostling) {
            degraded = true
            stats = stats.copy(jostlingCount = stats.jostlingCount + 1)
        }
        lastMark = when {
            jostling -> ReadingdiplinthiusMark.JOSTLING
            clamped -> ReadingdiplinthiusMark.CLAMPED
            else -> ReadingdiplinthiusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): DiplinthiusState {
        rows = null
        aisle = 0
        rowsSet = false
        aisleSet = false
        degraded = false
        reason = null
        stage = ReadingdiplinthiusStage.Empty
        lastMark = ReadingdiplinthiusMark.PLAIN
        return publish()
    }

    /** 顺畅度：过道/2400×0.7 + (10−排数)/9×0.3，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun flowOf(): Float {
        val aislePart = aisle.toFloat() / AISLE_FULL * WEIGHT_AISLE
        val rowPart = (ROW_FULL - (rows ?: 0)).toFloat() / ROW_SPAN * WEIGHT_ROW
        val raw = minOf(1f, aislePart + rowPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 拥挤：过道宽严格小于 800（判据④）。 */
    private fun jostlingOf(): Boolean = aisle < JOSTLING_BELOW

    private fun refreshStage() {
        if (stage == ReadingdiplinthiusStage.Failed) {
            return
        }
        stage = when {
            !rowsSet -> ReadingdiplinthiusStage.Empty
            degraded -> ReadingdiplinthiusStage.Degraded
            else -> ReadingdiplinthiusStage.Ready
        }
    }

    private fun reject(): DiplinthiusState {
        lastMark = ReadingdiplinthiusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /** Failed 收口（Int-only 包当前不可达，四态契约预留；后续接浮点事件须先补有限值校验）。 */
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingdiplinthiusStage.Failed
        lastMark = ReadingdiplinthiusMark.INVALID
    }

    private fun publish(): DiplinthiusState {
        val spec = DiplinthiusSpec(rows = rows ?: 0, aisleMm = aisle)
        state = DiplinthiusState(spec = spec, flow = flowOf(), jostling = jostlingOf())
        return state
    }
}
