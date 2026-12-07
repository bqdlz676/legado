package io.legado.app.core.host.shelfmensa3

import io.legado.app.core.host.shelfmensa3.Mensa3Spec
import io.legado.app.core.host.shelfmensa3.Mensa3State
import io.legado.app.core.host.shelfmensa3.Shelfmensa3Event
import io.legado.app.core.host.shelfmensa3.Shelfmensa3Mark
import io.legado.app.core.host.shelfmensa3.Shelfmensa3Stage
import io.legado.app.core.host.shelfmensa3.ShelfMensa3Stats

/**
 * 案桌状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，桌数 / 台面厚钳制与
 * 晃荡判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① tables 钳到 [1, 8]，越界计 clamped。
 * - ② topMm 钳到 [18, 96]，越界计 clamped；未设桌数时 SetTop 拒入。
 * - ③ surface = 桌数/8×0.45 + 台面厚/96×0.55，取 min(1) 后钳到 [0,1]。
 * - ④ topMm < 28 时 rickety=true，计 rickety（28 不判）。
 * - ⑤ 同桌数 / 同台面厚重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / rickety）/ Empty（未设桌数）/ Failed。
 */
class ShelfMensa3Host {

    private companion object {
        /** 桌数下限（判据①）。 */
        const val TABLE_MIN = 1

        /** 桌数上限（判据①）。 */
        const val TABLE_MAX = 8

        /** 台面厚下限毫米（判据②）。 */
        const val TOP_MIN = 18

        /** 台面厚上限毫米（判据②）。 */
        const val TOP_MAX = 96

        /** 晃荡阈值：台面厚严格小于此值判 rickety（判据④）。 */
        const val RICKETY_BELOW = 28

        /** 桌数折合台面感权重（判据③）。 */
        const val WEIGHT_TABLE = 0.45f

        /** 台面厚折合台面感权重（判据③）。 */
        const val WEIGHT_TOP = 0.55f
    }

    /** 当前案桌快照（不可变，外部只读）；未设桌数时规格为零值。 */
    var state: Mensa3State = Mensa3State(
        spec = Mensa3Spec(tables = 0, topMm = 0),
        surface = 0f,
        rickety = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfmensa3Stage = Shelfmensa3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfmensa3Mark = Shelfmensa3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfMensa3Stats = ShelfMensa3Stats.Empty
        private set

    /** 当前桌数；null 表示未设桌数（Empty）。 */
    private var tables: Int? = null

    /** 当前台面厚毫米（判据②）。 */
    private var topMm: Int = 0

    /** 是否已设过桌数；未设落 Empty（判据⑥）。 */
    private var tablesSet: Boolean = false

    /** 台面厚是否已设过；晃荡守卫，避免首字段刚设、次字段仍默认时误判（二阶教训 W586）。 */
    private var topSet: Boolean = false

    /** 降级置位：发生过 clamped / rickety 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfmensa3Event): Mensa3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfmensa3Event.SetTables -> onSetTables(event.n)
            is Shelfmensa3Event.SetTop -> onSetTop(event.mm)
            is Shelfmensa3Event.Reset -> onReset()
        }
    }

    private fun onSetTables(raw: Int): Mensa3State {
        if (stage == Shelfmensa3Stage.Failed) {
            return reject()
        }
        val stored = tables
        if (tablesSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfmensa3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < TABLE_MIN || raw > TABLE_MAX
        tables = raw.coerceIn(TABLE_MIN, TABLE_MAX)
        tablesSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Shelfmensa3Mark.CLAMPED else Shelfmensa3Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTop(raw: Int): Mensa3State {
        if (stage == Shelfmensa3Stage.Failed) {
            return reject()
        }
        // 判据②：台面厚须后于桌数设置；未设桌数先下发台面厚，拒入不改状态。
        if (!tablesSet) {
            return reject()
        }
        if (topSet && raw == topMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfmensa3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < TOP_MIN || raw > TOP_MAX
        topMm = raw.coerceIn(TOP_MIN, TOP_MAX)
        topSet = true
        val rickety = topMm < RICKETY_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (rickety) {
            degraded = true
            stats = stats.copy(ricketyCount = stats.ricketyCount + 1)
        }
        lastMark = when {
            rickety -> Shelfmensa3Mark.RICKETY
            clamped -> Shelfmensa3Mark.CLAMPED
            else -> Shelfmensa3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Mensa3State {
        tables = null
        topMm = 0
        tablesSet = false
        topSet = false
        degraded = false
        reason = null
        stage = Shelfmensa3Stage.Empty
        lastMark = Shelfmensa3Mark.PLAIN
        return publish()
    }

    /** 台面感：桌数/8×0.45 + 台面厚/96×0.55，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun surfaceOf(): Float {
        val tablePart = (tables ?: 0).toFloat() / 8f * WEIGHT_TABLE
        val topPart = topMm.toFloat() / 96f * WEIGHT_TOP
        val raw = minOf(1f, tablePart + topPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 晃荡：台面厚严格小于 28，且台面厚确已设置（判据④）。 */
    private fun ricketyOf(): Boolean = topSet && topMm < RICKETY_BELOW

    private fun refreshStage() {
        if (stage == Shelfmensa3Stage.Failed) {
            return
        }
        stage = when {
            !tablesSet -> Shelfmensa3Stage.Empty
            degraded -> Shelfmensa3Stage.Degraded
            else -> Shelfmensa3Stage.Ready
        }
    }

    private fun reject(): Mensa3State {
        lastMark = Shelfmensa3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Shelfmensa3Stage.Failed
        lastMark = Shelfmensa3Mark.INVALID
    }

    private fun publish(): Mensa3State {
        val spec = Mensa3Spec(tables = tables ?: 0, topMm = topMm)
        state = Mensa3State(spec = spec, surface = surfaceOf(), rickety = ricketyOf())
        return state
    }
}
