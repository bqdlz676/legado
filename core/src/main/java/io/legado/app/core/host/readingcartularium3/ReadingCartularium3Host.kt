package io.legado.app.core.host.readingcartularium3

import io.legado.app.core.host.readingcartularium3.Readingcartularium3Event
import io.legado.app.core.host.readingcartularium3.Readingcartularium3Mark
import io.legado.app.core.host.readingcartularium3.Readingcartularium3Stage
import io.legado.app.core.host.readingcartularium3.ReadingCartularium3Stats
import io.legado.app.core.host.readingcartularium3.Cartularium3Spec
import io.legado.app.core.host.readingcartularium3.Cartularium3State

/**
 * 文书库状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，抽屉 / 案台宽钳制与
 * 局促判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① drawers 钳到 [4, 30]，越界计 clamped。
 * - ② counterMm 钳到 [1200, 3600]，越界计 clamped。
 * - ③ archive = 抽屉/30×0.5 + 案台宽/3600×0.5，取 min(1) 后钳到 [0,1]。
 * - ④ counterMm < 1600 毫米时 cramped=true，计 cramped；1600 毫米不判。
 * - ⑤ 同抽屉 / 案台宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 案台宽在屉数未设时被拒，计 rejected；四态 Ready / Degraded / Empty / Failed。
 */
class ReadingCartularium3Host {

    private companion object {
        /** 抽屉数下限（判据①）。 */
        const val DRAWERS_MIN = 4

        /** 抽屉数上限（判据①）。 */
        const val DRAWERS_MAX = 30

        /** 案台宽下限（判据②）。 */
        const val COUNTER_MIN = 1200

        /** 案台宽上限（判据②）。 */
        const val COUNTER_MAX = 3600

        /** 局促阈值：案台宽严格小于此值判 cramped（判据④）。 */
        const val CRAMPED_BELOW = 1600

        /** 抽屉折合典藏感权重（判据③）。 */
        const val WEIGHT_DRAWERS = 0.5f

        /** 案台宽折合典藏感权重（判据③）。 */
        const val WEIGHT_COUNTER = 0.5f
    }

    /** 当前库藏快照（不可变，外部只读）；未设屉数时规格为零值。 */
    var state: Cartularium3State = Cartularium3State(
        spec = Cartularium3Spec(drawers = 0, counterMm = 0),
        archive = 0f,
        cramped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingcartularium3Stage = Readingcartularium3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingcartularium3Mark = Readingcartularium3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingCartularium3Stats = ReadingCartularium3Stats.Empty
        private set

    /** 当前抽屉数；null 表示未设屉数（Empty）。 */
    private var drawers: Int? = null

    /** 当前案台宽（毫米，判据②）。 */
    private var counter: Int = 0

    /** 是否已设过抽屉；未设落 Empty（判据⑥）。 */
    private var drawersSet: Boolean = false

    /** 案台宽是否已设过；用于区分首次下发、同值幂等与默认误判。 */
    private var counterSet: Boolean = false

    /** 降级置位：发生过 clamped / cramped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingcartularium3Event): Cartularium3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingcartularium3Event.SetDrawers -> onSetDrawers(event.n)
            is Readingcartularium3Event.SetCounter -> onSetCounter(event.mm)
            is Readingcartularium3Event.Reset -> onReset()
        }
    }

    private fun onSetDrawers(raw: Int): Cartularium3State {
        if (stage == Readingcartularium3Stage.Failed) {
            return reject()
        }
        val stored = drawers
        if (drawersSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingcartularium3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < DRAWERS_MIN || raw > DRAWERS_MAX
        drawers = raw.coerceIn(DRAWERS_MIN, DRAWERS_MAX)
        drawersSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Readingcartularium3Mark.CLAMPED else Readingcartularium3Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCounter(raw: Int): Cartularium3State {
        if (stage == Readingcartularium3Stage.Failed) {
            return reject()
        }
        if (!drawersSet) {
            return reject()
        }
        if (counterSet && raw == counter) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingcartularium3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < COUNTER_MIN || raw > COUNTER_MAX
        counter = raw.coerceIn(COUNTER_MIN, COUNTER_MAX)
        counterSet = true
        val cramped = counter < CRAMPED_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (cramped) {
            degraded = true
            stats = stats.copy(crampedCount = stats.crampedCount + 1)
        }
        lastMark = when {
            cramped -> Readingcartularium3Mark.CRAMPED
            clamped -> Readingcartularium3Mark.CLAMPED
            else -> Readingcartularium3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Cartularium3State {
        drawers = null
        counter = 0
        drawersSet = false
        counterSet = false
        degraded = false
        reason = null
        stage = Readingcartularium3Stage.Empty
        lastMark = Readingcartularium3Mark.PLAIN
        return publish()
    }

    /** 典藏感：抽屉/30×0.5 + 案台宽/3600×0.5，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun archiveOf(): Float {
        val drawerPart = (drawers ?: 0) / DRAWERS_MAX.toFloat() * WEIGHT_DRAWERS
        val counterPart = counter / COUNTER_MAX.toFloat() * WEIGHT_COUNTER
        val raw = minOf(1f, drawerPart + counterPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 局促：案台宽严格小于 1600，且案台宽已成功设过（判据④；未设不按默认值误判）。 */
    private fun crampedOf(): Boolean = counterSet && counter < CRAMPED_BELOW

    private fun refreshStage() {
        if (stage == Readingcartularium3Stage.Failed) {
            return
        }
        stage = when {
            !drawersSet -> Readingcartularium3Stage.Empty
            degraded -> Readingcartularium3Stage.Degraded
            else -> Readingcartularium3Stage.Ready
        }
    }

    private fun reject(): Cartularium3State {
        lastMark = Readingcartularium3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /** 落 Failed（本包入参为 Int，无有限性校验入口，方法为三包契约对称保留）。 */
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Readingcartularium3Stage.Failed
        lastMark = Readingcartularium3Mark.INVALID
    }

    private fun publish(): Cartularium3State {
        val spec = Cartularium3Spec(drawers = drawers ?: 0, counterMm = counter)
        state = Cartularium3State(spec = spec, archive = archiveOf(), cramped = crampedOf())
        return state
    }
}
