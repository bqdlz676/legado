package io.legado.app.core.host.readingcoenatio2

import io.legado.app.core.host.readingcoenatio2.Coenatio2Spec
import io.legado.app.core.host.readingcoenatio2.Coenatio2State
import io.legado.app.core.host.readingcoenatio2.Readingcoenatio2Event
import io.legado.app.core.host.readingcoenatio2.Readingcoenatio2Mark
import io.legado.app.core.host.readingcoenatio2.Readingcoenatio2Stage
import io.legado.app.core.host.readingcoenatio2.ReadingCoenatio2Stats

/**
 * 餐厅状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，桌数 / 庭院宽钳制与
 * 穿风判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① tables 钳到 [2, 14]，越界计 clamped。
 * - ② courtMm 钳到 [1200, 5200]，越界计 clamped；未设桌数时 SetCourt 拒入。
 * - ③ convivial = 桌数/14×0.5 + 庭院宽/5200×0.5，取 min(1) 后钳到 [0,1]。
 * - ④ courtMm < 1800 时 drafty=true，计 drafty（1800 不判）。
 * - ⑤ 同桌数 / 同庭院宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / drafty）/ Empty（未设桌数）/ Failed。
 */
class ReadingCoenatio2Host {

    private companion object {
        /** 桌数下限（判据①）。 */
        const val TABLE_MIN = 2

        /** 桌数上限（判据①）。 */
        const val TABLE_MAX = 14

        /** 庭院宽下限毫米（判据②）。 */
        const val COURT_MIN = 1200

        /** 庭院宽上限毫米（判据②）。 */
        const val COURT_MAX = 5200

        /** 穿风阈值：庭院宽严格小于此值判 drafty（判据④）。 */
        const val DRAFTY_BELOW = 1800

        /** 桌数折合宴饮感权重（判据③）。 */
        const val WEIGHT_TABLE = 0.5f

        /** 庭院宽折合宴饮感权重（判据③）。 */
        const val WEIGHT_COURT = 0.5f
    }

    /** 当前餐厅快照（不可变，外部只读）；未设桌数时规格为零值。 */
    var state: Coenatio2State = Coenatio2State(
        spec = Coenatio2Spec(tables = 0, courtMm = 0),
        convivial = 0f,
        drafty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingcoenatio2Stage = Readingcoenatio2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingcoenatio2Mark = Readingcoenatio2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingCoenatio2Stats = ReadingCoenatio2Stats.Empty
        private set

    /** 当前桌数；null 表示未设桌数（Empty）。 */
    private var tables: Int? = null

    /** 当前庭院宽毫米（判据②）。 */
    private var courtMm: Int = 0

    /** 是否已设过桌数；未设落 Empty（判据⑥）。 */
    private var tablesSet: Boolean = false

    /** 庭院宽是否已设过；穿风守卫，避免首字段刚设、次字段仍默认时误判（二阶教训 W586）。 */
    private var courtSet: Boolean = false

    /** 降级置位：发生过 clamped / drafty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingcoenatio2Event): Coenatio2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingcoenatio2Event.SetTables -> onSetTables(event.n)
            is Readingcoenatio2Event.SetCourt -> onSetCourt(event.mm)
            is Readingcoenatio2Event.Reset -> onReset()
        }
    }

    private fun onSetTables(raw: Int): Coenatio2State {
        if (stage == Readingcoenatio2Stage.Failed) {
            return reject()
        }
        val stored = tables
        if (tablesSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingcoenatio2Mark.IDEMPOTENT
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
        lastMark = if (clamped) Readingcoenatio2Mark.CLAMPED else Readingcoenatio2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCourt(raw: Int): Coenatio2State {
        if (stage == Readingcoenatio2Stage.Failed) {
            return reject()
        }
        // 判据②：庭院宽须后于桌数设置；未设桌数先下发庭院宽，拒入不改状态。
        if (!tablesSet) {
            return reject()
        }
        if (courtSet && raw == courtMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingcoenatio2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < COURT_MIN || raw > COURT_MAX
        courtMm = raw.coerceIn(COURT_MIN, COURT_MAX)
        courtSet = true
        val drafty = courtMm < DRAFTY_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (drafty) {
            degraded = true
            stats = stats.copy(draftyCount = stats.draftyCount + 1)
        }
        lastMark = when {
            drafty -> Readingcoenatio2Mark.DRAFTY
            clamped -> Readingcoenatio2Mark.CLAMPED
            else -> Readingcoenatio2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Coenatio2State {
        tables = null
        courtMm = 0
        tablesSet = false
        courtSet = false
        degraded = false
        reason = null
        stage = Readingcoenatio2Stage.Empty
        lastMark = Readingcoenatio2Mark.PLAIN
        return publish()
    }

    /** 宴饮感：桌数/14×0.5 + 庭院宽/5200×0.5，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun convivialOf(): Float {
        val tablePart = (tables ?: 0).toFloat() / 14f * WEIGHT_TABLE
        val courtPart = courtMm.toFloat() / 5200f * WEIGHT_COURT
        val raw = minOf(1f, tablePart + courtPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 穿风：庭院宽严格小于 1800，且庭院宽确已设置（判据④）。 */
    private fun draftyOf(): Boolean = courtSet && courtMm < DRAFTY_BELOW

    private fun refreshStage() {
        if (stage == Readingcoenatio2Stage.Failed) {
            return
        }
        stage = when {
            !tablesSet -> Readingcoenatio2Stage.Empty
            degraded -> Readingcoenatio2Stage.Degraded
            else -> Readingcoenatio2Stage.Ready
        }
    }

    private fun reject(): Coenatio2State {
        lastMark = Readingcoenatio2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Readingcoenatio2Stage.Failed
        lastMark = Readingcoenatio2Mark.INVALID
    }

    private fun publish(): Coenatio2State {
        val spec = Coenatio2Spec(tables = tables ?: 0, courtMm = courtMm)
        state = Coenatio2State(spec = spec, convivial = convivialOf(), drafty = draftyOf())
        return state
    }
}
