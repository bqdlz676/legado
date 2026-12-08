package io.legado.app.core.host.shelfbaculus

import io.legado.app.core.host.shelfbaculus.BaculusEvent
import io.legado.app.core.host.shelfbaculus.BaculusMark
import io.legado.app.core.host.shelfbaculus.BaculusStage
import io.legado.app.core.host.shelfbaculus.ShelfbaculusStats
import io.legado.app.core.host.shelfbaculus.BaculusSpec
import io.legado.app.core.host.shelfbaculus.BaculusState

/**
 * 撑杆状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，杆长 / 插槽钳制与
 * 松脱判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① rodMm 钳到 [200, 1200]，越界计 clamped。
 * - ② sockets 钳到 [1, 6]，越界计 clamped。
 * - ③ grip = min(1, (1200−杆长)/1000×0.5 + 插槽/6×0.5)，再钳到 [0,1]。
 * - ④ rodMm > 900 时 loose=true，计 loose。
 * - ⑤ 同杆长同插槽幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped/loose）/ Empty（未设杆长）/ Failed。
 */
class ShelfbaculusHost {

    private companion object {
        /** 杆长下限（判据①）。 */
        const val ROD_MIN = 200

        /** 杆长上限（判据①）。 */
        const val ROD_MAX = 1200

        /** 插槽下限（判据②）。 */
        const val SOCK_MIN = 1

        /** 插槽上限（判据②）。 */
        const val SOCK_MAX = 6

        /** 松脱阈值：杆长严格大于此值判 loose（判据④）。 */
        const val LOOSE_ABOVE = 900

        /** 杆长折合夹持度权重（判据③）。 */
        const val WEIGHT_ROD = 0.5f

        /** 插槽折合夹持度权重（判据③）。 */
        const val WEIGHT_SOCK = 0.5f

        /** 杆长折算满跨度（判据③）。 */
        const val ROD_SPAN = 1000f

        /** 插槽折算满额（判据③）。 */
        const val SOCK_DENOM = 6f
    }

    /** 当前撑杆快照（不可变，外部只读）；未设杆长时规格为零值。 */
    var state: BaculusState = BaculusState(
        spec = BaculusSpec(rodMm = 0, sockets = 0),
        grip = 0f,
        loose = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BaculusStage = BaculusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BaculusMark = BaculusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfbaculusStats = ShelfbaculusStats.Empty
        private set

    /** 当前杆长；null 表示未设杆长（Empty）。 */
    private var rod: Int? = null

    /** 当前插槽数（判据②）。 */
    private var sockets: Int = 0

    /** 是否已设过杆长；未设落 Empty（判据⑥）。 */
    private var rodSet: Boolean = false

    /** 插槽数是否已设过；用于区分首次下发与同值幂等。 */
    private var socketsSet: Boolean = false

    /** 降级置位：发生过 clamped / loose 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BaculusEvent): BaculusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BaculusEvent.SetRod -> onSetRod(event.mm)
            is BaculusEvent.SetSockets -> onSetSockets(event.n)
            is BaculusEvent.Reset -> onReset()
        }
    }

    private fun onSetRod(raw: Int): BaculusState {
        if (stage == BaculusStage.Failed) {
            return reject()
        }
        val stored = rod
        if (rodSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = BaculusMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < ROD_MIN || raw > ROD_MAX
        rod = raw.coerceIn(ROD_MIN, ROD_MAX)
        rodSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (looseOf()) {
            degraded = true
            stats = stats.copy(looseCount = stats.looseCount + 1)
        }
        lastMark = when {
            looseOf() -> BaculusMark.LOOSE
            clamped -> BaculusMark.CLAMPED
            else -> BaculusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSockets(raw: Int): BaculusState {
        if (stage == BaculusStage.Failed) {
            return reject()
        }
        if (!rodSet) {
            return reject()
        }
        if (socketsSet && raw == sockets) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = BaculusMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < SOCK_MIN || raw > SOCK_MAX
        sockets = raw.coerceIn(SOCK_MIN, SOCK_MAX)
        socketsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        // 松脱归属杆长维度：插槽事件只回读快照标记，不重复累计 loose。
        lastMark = when {
            looseOf() -> BaculusMark.LOOSE
            clamped -> BaculusMark.CLAMPED
            else -> BaculusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BaculusState {
        rod = null
        sockets = 0
        rodSet = false
        socketsSet = false
        degraded = false
        reason = null
        stage = BaculusStage.Empty
        lastMark = BaculusMark.PLAIN
        return publish()
    }

    /** 夹持度：(1200−杆长)/1000×0.5 + 插槽/6×0.5，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun gripOf(): Float {
        if (!rodSet) {
            return 0f
        }
        val rodPart = (ROD_MAX - (rod ?: 0)).toFloat() / ROD_SPAN * WEIGHT_ROD
        val sockPart = sockets.toFloat() / SOCK_DENOM * WEIGHT_SOCK
        val raw = minOf(1f, rodPart + sockPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 松脱：杆长严格大于 900（判据④）。 */
    private fun looseOf(): Boolean = (rod ?: -1) > LOOSE_ABOVE

    private fun refreshStage() {
        if (stage == BaculusStage.Failed) {
            return
        }
        stage = when {
            !rodSet -> BaculusStage.Empty
            degraded -> BaculusStage.Degraded
            else -> BaculusStage.Ready
        }
    }

    private fun reject(): BaculusState {
        lastMark = BaculusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = BaculusStage.Failed
        lastMark = BaculusMark.INVALID
    }

    private fun publish(): BaculusState {
        val spec = BaculusSpec(rodMm = rod ?: 0, sockets = sockets)
        state = BaculusState(spec = spec, grip = gripOf(), loose = looseOf())
        return state
    }
}
