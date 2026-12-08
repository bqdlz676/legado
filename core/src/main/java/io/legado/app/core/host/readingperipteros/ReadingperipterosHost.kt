package io.legado.app.core.host.readingperipteros

import io.legado.app.core.host.readingperipteros.PeripterosSpec
import io.legado.app.core.host.readingperipteros.PeripterosState
import io.legado.app.core.host.readingperipteros.ReadingperipterosEvent
import io.legado.app.core.host.readingperipteros.ReadingperipterosMark
import io.legado.app.core.host.readingperipteros.ReadingperipterosStage
import io.legado.app.core.host.readingperipteros.ReadingperipterosStats

/**
 * 周柱廊（peripteros）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，柱数 / 廊宽钳制与穿风判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① columns 钳到 [4, 24]，越界计 clamped。
 * - ② walkwayMm 钳到 [800, 3000]，越界计 clamped。
 * - ③ airy = min(1, 柱数/24×0.5 + 廊宽/3000×0.5)，钳到 [0,1]。
 * - ④ walkwayMm > 2400mm 时 draughty=true，计 draughty（2400 不判）。
 * - ⑤ 同一 (columns, walkwayMm) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / draughty）/ Empty（未设柱数）/ Failed。
 * - ⑦ 未设柱数时廊宽动作被拒，计 rejected。
 */
class ReadingperipterosHost {

    private companion object {
        /** 柱数下限（判据①）。 */
        const val COL_MIN = 4

        /** 柱数上限（判据①）。 */
        const val COL_MAX = 24

        /** 廊宽下限 mm（判据②）。 */
        const val WALK_MIN = 800

        /** 廊宽上限 mm（判据②）。 */
        const val WALK_MAX = 3000

        /** 穿风阈值：廊宽严格大于此值判 draughty（判据④）。 */
        const val DRAUGHTY_ABOVE = 2400

        /** 柱数折合通透度权重（判据③）。 */
        const val WEIGHT_COL = 0.5f

        /** 廊宽折合通透度权重（判据③）。 */
        const val WEIGHT_WALK = 0.5f

        /** 柱数归一满量程（判据③）。 */
        const val COL_FULL = 24f

        /** 廊宽归一满量程（判据③）。 */
        const val WALK_FULL = 3000f
    }

    /** 当前周柱廊快照（不可变，外部只读）；未设柱数时规格为零值。 */
    var state: PeripterosState = PeripterosState(
        spec = PeripterosSpec(columns = COL_MIN, walkwayMm = WALK_MIN),
        airy = 0f,
        draughty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingperipterosStage = ReadingperipterosStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingperipterosMark = ReadingperipterosMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingperipterosStats = ReadingperipterosStats.Empty
        private set

    /** 柱数是否已设置；未设置落 Empty（判据⑥）。 */
    private var columnsSet: Boolean = false

    /** 廊宽是否已设置；未设置前首条廊宽事件不算幂等（判据⑤）。 */
    private var walkwaySet: Boolean = false

    /** 当前归一后的柱数。 */
    private var columns: Int = COL_MIN

    /** 当前归一后的廊宽 mm。 */
    private var walkway: Int = WALK_MIN

    /** 当前通透度。 */
    private var airy: Float = 0f

    /** 当前是否穿风。 */
    private var draughty: Boolean = false

    /** 降级置位：发生过 clamped / draughty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingperipterosEvent): PeripterosState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingperipterosEvent.SetColumns -> onSetColumns(event.n)
            is ReadingperipterosEvent.SetWalkway -> onSetWalkway(event.mm)
            ReadingperipterosEvent.Reset -> onReset()
        }
    }

    private fun onSetColumns(n: Int): PeripterosState {
        if (stage == ReadingperipterosStage.Failed) {
            return reject()
        }
        val clamped = n < COL_MIN || n > COL_MAX
        val colClamped = n.coerceIn(COL_MIN, COL_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (columnsSet && colClamped == columns && walkway == this.walkway) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingperipterosMark.IDEMPOTENT
            return publish()
        }

        columns = colClamped
        columnsSet = true
        recompute()
        // 判据④：次维廊宽未上报时不据默认零值判穿风；齐套后按 false→true 跃迁落账一次。
        val wasDraughty = draughty
        val draughtyNow = walkwaySet && walkway > DRAUGHTY_ABOVE
        draughty = draughtyNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (draughtyNow) {
            degraded = true
            if (!wasDraughty) {
                stats = stats.copy(draughtyCount = stats.draughtyCount + 1)
            }
        }
        lastMark = when {
            draughtyNow -> ReadingperipterosMark.DRAUGHTY
            clamped -> ReadingperipterosMark.CLAMPED
            else -> ReadingperipterosMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWalkway(mm: Int): PeripterosState {
        if (stage == ReadingperipterosStage.Failed) {
            return reject()
        }
        // 判据⑦：未设柱数时廊宽动作被拒，快照保持空态。
        if (!columnsSet) {
            return reject()
        }

        val clamped = mm < WALK_MIN || mm > WALK_MAX
        val walkClamped = mm.coerceIn(WALK_MIN, WALK_MAX)
        // 判据⑤：归一后规格完全相同才幂等；廊宽未设前首条事件不记幂等。
        if (walkwaySet && walkClamped == walkway && columns == this.columns) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingperipterosMark.IDEMPOTENT
            return publish()
        }

        walkway = walkClamped
        walkwaySet = true
        recompute()
        val wasDraughty = draughty
        val draughtyNow = walkway > DRAUGHTY_ABOVE
        draughty = draughtyNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (draughtyNow) {
            degraded = true
            if (!wasDraughty) {
                stats = stats.copy(draughtyCount = stats.draughtyCount + 1)
            }
        }
        lastMark = when {
            draughtyNow -> ReadingperipterosMark.DRAUGHTY
            clamped -> ReadingperipterosMark.CLAMPED
            else -> ReadingperipterosMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 通透度 = 柱数/24×0.5 + 廊宽/3000×0.5，钳到 [0,1]；穿风 = 廊宽 > 2400（判据③④）。 */
    private fun recompute() {
        val colPart = columns.toFloat() / COL_FULL * WEIGHT_COL
        val walkPart = walkway.toFloat() / WALK_FULL * WEIGHT_WALK
        airy = minOf(1f, colPart + walkPart).coerceIn(0f, 1f)
    }

    private fun onReset(): PeripterosState {
        columnsSet = false
        walkwaySet = false
        columns = COL_MIN
        walkway = WALK_MIN
        airy = 0f
        draughty = false
        degraded = false
        stage = ReadingperipterosStage.Empty
        reason = null
        lastMark = ReadingperipterosMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingperipterosStage.Failed) {
            return
        }
        stage = when {
            !columnsSet -> ReadingperipterosStage.Empty
            degraded -> ReadingperipterosStage.Degraded
            else -> ReadingperipterosStage.Ready
        }
    }

    private fun reject(): PeripterosState {
        lastMark = ReadingperipterosMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): PeripterosState {
        state = PeripterosState(
            spec = PeripterosSpec(columns = columns, walkwayMm = walkway),
            airy = airy,
            draughty = draughty,
        )
        return state
    }
}
