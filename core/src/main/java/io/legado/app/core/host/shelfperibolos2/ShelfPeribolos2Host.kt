package io.legado.app.core.host.shelfperibolos2

import io.legado.app.core.host.shelfperibolos2.Peribolos2Spec
import io.legado.app.core.host.shelfperibolos2.Peribolos2State
import io.legado.app.core.host.shelfperibolos2.ShelfPeribolos2Mark
import io.legado.app.core.host.shelfperibolos2.ShelfPeribolos2Stage
import io.legado.app.core.host.shelfperibolos2.Shelfperibolos2Event
import io.legado.app.core.host.shelfperibolos2.ShelfPeribolos2Stats

/**
 * 围院（peribolos2）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，墙数 / 院深钳制与敞口判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① walls 钳到 [2, 12]，越界计 clamped。
 * - ② courtMm 钳到 [1000, 5000]，越界计 clamped。
 * - ③ enclosure = min(1, 墙数/12×0.5 + 院深/5000×0.5)，钳到 [0,1]。
 * - ④ courtMm 严格大于 4200 时 open=true，计 open（4200 不判）。
 * - ⑤ 同一 (walls, courtMm) 幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（有 clamped / open）/ Empty（未设墙数）/ Failed。
 * - ⑦ 未设墙数时院深动作被拒，计 rejected。
 */
class ShelfPeribolos2Host {

    private companion object {
        /** 墙数下限（判据①）。 */
        const val WALLS_MIN = 2

        /** 墙数上限（判据①）。 */
        const val WALLS_MAX = 12

        /** 院深下限（判据②）。 */
        const val COURT_MIN = 1000

        /** 院深上限（判据②）。 */
        const val COURT_MAX = 5000

        /** 敞口阈值：院深严格大于此值判 open（判据④）。 */
        const val OPEN_ABOVE = 4200

        /** 墙数折合围合感权重（判据③）。 */
        const val WEIGHT_WALLS = 0.5f

        /** 院深折合围合感权重（判据③）。 */
        const val WEIGHT_COURT = 0.5f

        /** 墙数归一满量程（判据③）。 */
        const val WALLS_FULL = 12f

        /** 院深归一满量程（判据③）。 */
        const val COURT_FULL = 5000f
    }

    /** 当前围院快照（不可变，外部只读）；未设墙数时规格为零值。 */
    var state: Peribolos2State = Peribolos2State(
        spec = Peribolos2Spec(walls = 0, courtMm = 0),
        enclosure = 0f,
        open = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfPeribolos2Stage = ShelfPeribolos2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfPeribolos2Mark = ShelfPeribolos2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfPeribolos2Stats = ShelfPeribolos2Stats.Empty
        private set

    /** 当前墙数；null 表示未设墙数（Empty）。 */
    private var walls: Int? = null

    /** 当前归一后的院深 mm（判据②）。 */
    private var court: Int = COURT_MIN

    /** 院深是否已设过；用于敞口守卫与首次下发区分。 */
    private var courtSet: Boolean = false

    /** 降级置位：发生过 clamped / open 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfperibolos2Event): Peribolos2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfperibolos2Event.SetWalls -> onSetWalls(event.n)
            is Shelfperibolos2Event.SetCourt -> onSetCourt(event.mm)
            Shelfperibolos2Event.Reset -> onReset()
        }
    }

    private fun onSetWalls(raw: Int): Peribolos2State {
        if (stage == ShelfPeribolos2Stage.Failed) {
            return reject()
        }
        val stored = walls
        val clamped = raw < WALLS_MIN || raw > WALLS_MAX
        val wallsClamped = raw.coerceIn(WALLS_MIN, WALLS_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (stored != null && wallsClamped == stored && court == this.court) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfPeribolos2Mark.IDEMPOTENT
            return publish()
        }

        walls = wallsClamped
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        // 敞口只由院深决定，墙数 setter 不触发 open 计数与 OPEN 标记（W586 守卫口径）。
        lastMark = if (clamped) ShelfPeribolos2Mark.CLAMPED else ShelfPeribolos2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCourt(raw: Int): Peribolos2State {
        if (stage == ShelfPeribolos2Stage.Failed) {
            return reject()
        }
        // 判据⑦：未设墙数时院深动作被拒，快照保持空态。
        if (walls == null) {
            return reject()
        }

        val clamped = raw < COURT_MIN || raw > COURT_MAX
        val courtClamped = raw.coerceIn(COURT_MIN, COURT_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (courtSet && courtClamped == court && walls == this.walls) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfPeribolos2Mark.IDEMPOTENT
            return publish()
        }

        // 判据④：只在 false→true 跃迁时落一次敞口账，重复落定事件不重复累计；
        // 旧值须在改 court 之前捕获，否则新旧同值，跃迁漏判。
        val wasOpen = openOf()
        court = courtClamped
        courtSet = true
        val open = openOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (open) {
            degraded = true
            if (!wasOpen) {
                stats = stats.copy(openCount = stats.openCount + 1)
            }
        }
        lastMark = when {
            open -> ShelfPeribolos2Mark.OPEN
            clamped -> ShelfPeribolos2Mark.CLAMPED
            else -> ShelfPeribolos2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 围合感：墙数/12×0.5 + 院深/5000×0.5，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun enclosureOf(): Float {
        val wallsPart = (walls ?: 0).toFloat() / WALLS_FULL * WEIGHT_WALLS
        val courtPart = court.toFloat() / COURT_FULL * WEIGHT_COURT
        val raw = minOf(1f, wallsPart + courtPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 敞口：院深严格大于 4200；院深未设过守卫为 false（判据④）。 */
    private fun openOf(): Boolean = courtSet && court > OPEN_ABOVE

    private fun onReset(): Peribolos2State {
        walls = null
        court = COURT_MIN
        courtSet = false
        degraded = false
        stage = ShelfPeribolos2Stage.Empty
        reason = null
        lastMark = ShelfPeribolos2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfPeribolos2Stage.Failed) {
            return
        }
        stage = when {
            walls == null -> ShelfPeribolos2Stage.Empty
            degraded -> ShelfPeribolos2Stage.Degraded
            else -> ShelfPeribolos2Stage.Ready
        }
    }

    private fun reject(): Peribolos2State {
        lastMark = ShelfPeribolos2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfPeribolos2Stage.Failed
        lastMark = ShelfPeribolos2Mark.INVALID
    }

    private fun publish(): Peribolos2State {
        state = Peribolos2State(
            spec = Peribolos2Spec(walls = walls ?: 0, courtMm = court),
            enclosure = enclosureOf(),
            open = openOf(),
        )
        return state
    }
}
