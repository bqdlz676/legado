package io.legado.app.core.host.readinglibrarium3

import io.legado.app.core.host.readinglibrarium3.Readinglibrarium3Event
import io.legado.app.core.host.readinglibrarium3.Readinglibrarium3Mark
import io.legado.app.core.host.readinglibrarium3.Readinglibrarium3Stage
import io.legado.app.core.host.readinglibrarium3.ReadingLibrarium3Stats
import io.legado.app.core.host.readinglibrarium3.Librarium3Spec
import io.legado.app.core.host.readinglibrarium3.Librarium3State

/**
 * 书斋状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，书柜 / 案面宽钳制与
 * 拥挤判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cases 钳到 [2, 12]，越界计 clamped。
 * - ② tableMm 钳到 [700, 2600]，越界计 clamped。
 * - ③ study = 书柜/12×0.4 + 案面宽/2600×0.6，取 min(1) 后钳到 [0,1]。
 * - ④ tableMm < 1000 毫米时 crammed=true，计 crammed；1000 毫米不判。
 * - ⑤ 同书柜 / 案面宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 案面宽在书柜未设时被拒，计 rejected；四态 Ready / Degraded / Empty / Failed。
 */
class ReadingLibrarium3Host {

    private companion object {
        /** 书柜数下限（判据①）。 */
        const val CASES_MIN = 2

        /** 书柜数上限（判据①）。 */
        const val CASES_MAX = 12

        /** 案面宽下限（判据②）。 */
        const val TABLE_MIN = 700

        /** 案面宽上限（判据②）。 */
        const val TABLE_MAX = 2600

        /** 拥挤阈值：案面宽严格小于此值判 crammed（判据④）。 */
        const val CRAMMED_BELOW = 1000

        /** 书柜折合研读感权重（判据③）。 */
        const val WEIGHT_CASES = 0.4f

        /** 案面宽折合研读感权重（判据③）。 */
        const val WEIGHT_TABLE = 0.6f
    }

    /** 当前书斋快照（不可变，外部只读）；未设书柜时规格为零值。 */
    var state: Librarium3State = Librarium3State(
        spec = Librarium3Spec(cases = 0, tableMm = 0),
        study = 0f,
        crammed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readinglibrarium3Stage = Readinglibrarium3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readinglibrarium3Mark = Readinglibrarium3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingLibrarium3Stats = ReadingLibrarium3Stats.Empty
        private set

    /** 当前书柜数；null 表示未设书柜（Empty）。 */
    private var cases: Int? = null

    /** 当前案面宽（毫米，判据②）。 */
    private var table: Int = 0

    /** 是否已设过书柜；未设落 Empty（判据⑥）。 */
    private var casesSet: Boolean = false

    /** 案面宽是否已设过；用于区分首次下发、同值幂等与默认误判。 */
    private var tableSet: Boolean = false

    /** 降级置位：发生过 clamped / crammed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readinglibrarium3Event): Librarium3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readinglibrarium3Event.SetCases -> onSetCases(event.n)
            is Readinglibrarium3Event.SetTable -> onSetTable(event.mm)
            is Readinglibrarium3Event.Reset -> onReset()
        }
    }

    private fun onSetCases(raw: Int): Librarium3State {
        if (stage == Readinglibrarium3Stage.Failed) {
            return reject()
        }
        val stored = cases
        if (casesSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readinglibrarium3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < CASES_MIN || raw > CASES_MAX
        cases = raw.coerceIn(CASES_MIN, CASES_MAX)
        casesSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Readinglibrarium3Mark.CLAMPED else Readinglibrarium3Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTable(raw: Int): Librarium3State {
        if (stage == Readinglibrarium3Stage.Failed) {
            return reject()
        }
        if (!casesSet) {
            return reject()
        }
        if (tableSet && raw == table) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readinglibrarium3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < TABLE_MIN || raw > TABLE_MAX
        table = raw.coerceIn(TABLE_MIN, TABLE_MAX)
        tableSet = true
        val crammed = table < CRAMMED_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (crammed) {
            degraded = true
            stats = stats.copy(crammedCount = stats.crammedCount + 1)
        }
        lastMark = when {
            crammed -> Readinglibrarium3Mark.CRAMMED
            clamped -> Readinglibrarium3Mark.CLAMPED
            else -> Readinglibrarium3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Librarium3State {
        cases = null
        table = 0
        casesSet = false
        tableSet = false
        degraded = false
        reason = null
        stage = Readinglibrarium3Stage.Empty
        lastMark = Readinglibrarium3Mark.PLAIN
        return publish()
    }

    /** 研读感：书柜/12×0.4 + 案面宽/2600×0.6，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun studyOf(): Float {
        val casesPart = (cases ?: 0) / CASES_MAX.toFloat() * WEIGHT_CASES
        val tablePart = table / TABLE_MAX.toFloat() * WEIGHT_TABLE
        val raw = minOf(1f, casesPart + tablePart)
        return raw.coerceIn(0f, 1f)
    }

    /** 拥挤：案面宽严格小于 1000，且案面宽已成功设过（判据④；未设不按默认值误判）。 */
    private fun crammedOf(): Boolean = tableSet && table < CRAMMED_BELOW

    private fun refreshStage() {
        if (stage == Readinglibrarium3Stage.Failed) {
            return
        }
        stage = when {
            !casesSet -> Readinglibrarium3Stage.Empty
            degraded -> Readinglibrarium3Stage.Degraded
            else -> Readinglibrarium3Stage.Ready
        }
    }

    private fun reject(): Librarium3State {
        lastMark = Readinglibrarium3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /** 落 Failed（本包入参为 Int，无有限性校验入口，方法为三包契约对称保留）。 */
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Readinglibrarium3Stage.Failed
        lastMark = Readinglibrarium3Mark.INVALID
    }

    private fun publish(): Librarium3State {
        val spec = Librarium3Spec(cases = cases ?: 0, tableMm = table)
        state = Librarium3State(spec = spec, study = studyOf(), crammed = crammedOf())
        return state
    }
}
