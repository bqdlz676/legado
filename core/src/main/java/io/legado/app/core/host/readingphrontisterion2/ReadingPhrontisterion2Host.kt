package io.legado.app.core.host.readingphrontisterion2

import io.legado.app.core.host.readingphrontisterion2.Phrontisterion2Spec
import io.legado.app.core.host.readingphrontisterion2.Phrontisterion2State
import io.legado.app.core.host.readingphrontisterion2.ReadingPhrontisterion2Stats
import io.legado.app.core.host.readingphrontisterion2.Readingphrontisterion2Event
import io.legado.app.core.host.readingphrontisterion2.Readingphrontisterion2Mark
import io.legado.app.core.host.readingphrontisterion2.Readingphrontisterion2Stage

/**
 * 思辨堂状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，书案 / 厅宽钳制与
 * 静穆判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① desks 钳到 [3, 18]，越界计 clamped。
 * - ② hallMm 钳到 [1500, 6000]，越界计 clamped。
 * - ③ studious = 书案/18×0.45 + 厅宽/6000×0.55，取 min(1) 后钳到 [0,1]。
 * - ④ hallMm < 2000 毫米时 hushed=true，计 hushed；2000 毫米不判。
 * - ⑤ 同书案 / 厅宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 厅宽在书案未设时被拒，计 rejected；四态 Ready / Degraded / Empty / Failed。
 */
class ReadingPhrontisterion2Host {

    private companion object {
        /** 书案数下限（判据①）。 */
        const val DESKS_MIN = 3

        /** 书案数上限（判据①）。 */
        const val DESKS_MAX = 18

        /** 厅宽下限（判据②）。 */
        const val HALL_MIN = 1500

        /** 厅宽上限（判据②）。 */
        const val HALL_MAX = 6000

        /** 静穆阈值：厅宽严格小于此值判 hushed（判据④）。 */
        const val HUSHED_BELOW = 2000

        /** 书案折合笃学感权重（判据③）。 */
        const val WEIGHT_DESKS = 0.45f

        /** 厅宽折合笃学感权重（判据③）。 */
        const val WEIGHT_HALL = 0.55f
    }

    /** 当前思辨堂快照（不可变，外部只读）；未设书案时规格为零值。 */
    var state: Phrontisterion2State = Phrontisterion2State(
        spec = Phrontisterion2Spec(desks = 0, hallMm = 0),
        studious = 0f,
        hushed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingphrontisterion2Stage = Readingphrontisterion2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingphrontisterion2Mark = Readingphrontisterion2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingPhrontisterion2Stats = ReadingPhrontisterion2Stats.Empty
        private set

    /** 当前书案数；null 表示未设书案（Empty）。 */
    private var desks: Int? = null

    /** 当前厅宽（毫米，判据②）。 */
    private var hall: Int = 0

    /** 是否已设过书案；未设落 Empty（判据⑥）。 */
    private var desksSet: Boolean = false

    /** 厅宽是否已设过；用于区分首次下发、同值幂等与默认误判。 */
    private var hallSet: Boolean = false

    /** 降级置位：发生过 clamped / hushed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingphrontisterion2Event): Phrontisterion2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingphrontisterion2Event.SetDesks -> onSetDesks(event.n)
            is Readingphrontisterion2Event.SetHall -> onSetHall(event.mm)
            is Readingphrontisterion2Event.Reset -> onReset()
        }
    }

    private fun onSetDesks(raw: Int): Phrontisterion2State {
        if (stage == Readingphrontisterion2Stage.Failed) {
            return reject()
        }
        val stored = desks
        if (desksSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingphrontisterion2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < DESKS_MIN || raw > DESKS_MAX
        desks = raw.coerceIn(DESKS_MIN, DESKS_MAX)
        desksSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Readingphrontisterion2Mark.CLAMPED else Readingphrontisterion2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetHall(raw: Int): Phrontisterion2State {
        if (stage == Readingphrontisterion2Stage.Failed) {
            return reject()
        }
        if (!desksSet) {
            return reject()
        }
        if (hallSet && raw == hall) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingphrontisterion2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < HALL_MIN || raw > HALL_MAX
        hall = raw.coerceIn(HALL_MIN, HALL_MAX)
        hallSet = true
        val hushed = hall < HUSHED_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (hushed) {
            degraded = true
            stats = stats.copy(hushedCount = stats.hushedCount + 1)
        }
        lastMark = when {
            hushed -> Readingphrontisterion2Mark.HUSHED
            clamped -> Readingphrontisterion2Mark.CLAMPED
            else -> Readingphrontisterion2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Phrontisterion2State {
        desks = null
        hall = 0
        desksSet = false
        hallSet = false
        degraded = false
        reason = null
        stage = Readingphrontisterion2Stage.Empty
        lastMark = Readingphrontisterion2Mark.PLAIN
        return publish()
    }

    /** 笃学感：书案/18×0.45 + 厅宽/6000×0.55，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun studiousOf(): Float {
        val desksPart = (desks ?: 0) / DESKS_MAX.toFloat() * WEIGHT_DESKS
        val hallPart = hall / HALL_MAX.toFloat() * WEIGHT_HALL
        val raw = minOf(1f, desksPart + hallPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 静穆：厅宽严格小于 2000，且厅宽已成功设过（判据④；未设不按默认值误判）。 */
    private fun hushedOf(): Boolean = hallSet && hall < HUSHED_BELOW

    private fun refreshStage() {
        if (stage == Readingphrontisterion2Stage.Failed) {
            return
        }
        stage = when {
            !desksSet -> Readingphrontisterion2Stage.Empty
            degraded -> Readingphrontisterion2Stage.Degraded
            else -> Readingphrontisterion2Stage.Ready
        }
    }

    private fun reject(): Phrontisterion2State {
        lastMark = Readingphrontisterion2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /** 落 Failed（本包入参为 Int，无有限性校验入口，方法为三包契约对称保留）。 */
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Readingphrontisterion2Stage.Failed
        lastMark = Readingphrontisterion2Mark.INVALID
    }

    private fun publish(): Phrontisterion2State {
        val spec = Phrontisterion2Spec(desks = desks ?: 0, hallMm = hall)
        state = Phrontisterion2State(spec = spec, studious = studiousOf(), hushed = hushedOf())
        return state
    }
}
