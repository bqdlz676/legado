package io.legado.app.core.host.readingcubicularium

import io.legado.app.core.host.readingcubicularium.ReadingcubiculariumEvent
import io.legado.app.core.host.readingcubicularium.ReadingcubiculariumMark
import io.legado.app.core.host.readingcubicularium.ReadingcubiculariumStage
import io.legado.app.core.host.readingcubicularium.ReadingcubiculariumStats
import io.legado.app.core.host.readingcubicularium.CubiculariumSpec
import io.legado.app.core.host.readingcubicularium.CubiculariumState

/**
 * 居室读格状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，格数 / 案宽钳制与
 * 闷塞判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cells 钳到 [1, 12]，越界计 clamped。
 * - ② deskMm 钳到 [500, 1800]，越界计 clamped。
 * - ③ seclusion = (12−格数)/11×0.55 + 案宽/1800×0.45，取 min(1) 后钳到 [0,1]。
 * - ④ deskMm > 1500 时 stifling=true，计 stifling（1500 不判）；闷塞判定需案宽齐套，
 *   且只在 false→true 跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同格数 / 案宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / stifling）/ Empty（未设格数）/ Failed；案宽先于格数被挡回。
 */
class ReadingcubiculariumHost {

    private companion object {
        /** 格数下限（判据①）。 */
        const val CELL_MIN = 1

        /** 格数上限（判据①）。 */
        const val CELL_MAX = 12

        /** 案宽下限毫米（判据②）。 */
        const val DESK_MIN = 500

        /** 案宽上限毫米（判据②）。 */
        const val DESK_MAX = 1800

        /** 闷塞阈值：案宽严格大于此值判 stifling（判据④）。 */
        const val STIFLING_ABOVE = 1500

        /** 格数折合幽静度权重（判据③）。 */
        const val WEIGHT_CELLS = 0.55f

        /** 案宽折合幽静度权重（判据③）。 */
        const val WEIGHT_DESK = 0.45f

        /** 幽静度满分（判据③）。 */
        const val SCORE_MAX = 1f
    }

    /** 当前读格快照（不可变，外部只读）；未设格数时规格为零值。 */
    var state: CubiculariumState = CubiculariumState(
        spec = CubiculariumSpec(cells = 0, deskMm = 0),
        seclusion = 0f,
        stifling = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcubiculariumStage = ReadingcubiculariumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcubiculariumMark = ReadingcubiculariumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcubiculariumStats = ReadingcubiculariumStats.Empty
        private set

    /** 当前格数；null 表示未设格数（Empty）。 */
    private var cells: Int? = null

    /** 当前案宽毫米（判据②）。 */
    private var desk: Int = 0

    /** 是否已设过格数；未设落 Empty（判据⑥）。 */
    private var cellsSet: Boolean = false

    /** 案宽是否已设过；用于区分首次下发与同值幂等。 */
    private var deskSet: Boolean = false

    /** 当前闷塞标记（快照回读）。 */
    private var stifling: Boolean = false

    /** 降级置位：发生过 clamped / stifling 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcubiculariumEvent): CubiculariumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcubiculariumEvent.SetCells -> onSetCells(event.n)
            is ReadingcubiculariumEvent.SetDesk -> onSetDesk(event.mm)
            is ReadingcubiculariumEvent.Reset -> onReset()
        }
    }

    private fun onSetCells(raw: Int): CubiculariumState {
        if (stage == ReadingcubiculariumStage.Failed) {
            return reject()
        }
        val stored = cells
        if (cellsSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcubiculariumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < CELL_MIN || raw > CELL_MAX
        cells = raw.coerceIn(CELL_MIN, CELL_MAX)
        cellsSet = true
        // 判据④：闷塞归属案宽维度；案宽未上报时不据默认零值误置闷塞标记 / 降级锁存。
        stifling = deskSet && desk > STIFLING_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) ReadingcubiculariumMark.CLAMPED else ReadingcubiculariumMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDesk(raw: Int): CubiculariumState {
        if (stage == ReadingcubiculariumStage.Failed) {
            return reject()
        }
        // 判据⑥：案宽先于格数被挡回——未设格数态下的案宽动作落 rejected。
        if (!cellsSet) {
            return reject()
        }
        if (deskSet && raw == desk) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcubiculariumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < DESK_MIN || raw > DESK_MAX
        desk = raw.coerceIn(DESK_MIN, DESK_MAX)
        deskSet = true
        val wasStifling = stifling
        stifling = desk > STIFLING_ABOVE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (stifling) {
            degraded = true
            if (!wasStifling) {
                stats = stats.copy(stiflingCount = stats.stiflingCount + 1)
            }
        }
        lastMark = when {
            stifling -> ReadingcubiculariumMark.STIFLING
            clamped -> ReadingcubiculariumMark.CLAMPED
            else -> ReadingcubiculariumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CubiculariumState {
        cells = null
        desk = 0
        cellsSet = false
        deskSet = false
        stifling = false
        degraded = false
        reason = null
        stage = ReadingcubiculariumStage.Empty
        lastMark = ReadingcubiculariumMark.PLAIN
        return publish()
    }

    /** 幽静度：(12−格数)/11×0.55 + 案宽/1800×0.45，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun seclusionOf(): Float {
        val storedCells = cells ?: 0
        val cellsPart = (CELL_MAX - storedCells).toFloat() / 11f * WEIGHT_CELLS
        val deskPart = desk.toFloat() / DESK_MAX.toFloat() * WEIGHT_DESK
        val raw = minOf(SCORE_MAX, cellsPart + deskPart)
        return raw.coerceIn(0f, 1f)
    }

    private fun refreshStage() {
        if (stage == ReadingcubiculariumStage.Failed) {
            return
        }
        stage = when {
            !cellsSet -> ReadingcubiculariumStage.Empty
            degraded -> ReadingcubiculariumStage.Degraded
            else -> ReadingcubiculariumStage.Ready
        }
    }

    private fun reject(): CubiculariumState {
        lastMark = ReadingcubiculariumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingcubiculariumStage.Failed
        lastMark = ReadingcubiculariumMark.INVALID
    }

    private fun publish(): CubiculariumState {
        val spec = CubiculariumSpec(cells = cells ?: 0, deskMm = desk)
        state = CubiculariumState(
            spec = spec,
            seclusion = seclusionOf(),
            stifling = cellsSet && stifling,
        )
        return state
    }
}
