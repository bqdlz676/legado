package io.legado.app.core.host.shelfpolyspaston

import io.legado.app.core.host.shelfpolyspaston.PolyspastonSpec
import io.legado.app.core.host.shelfpolyspaston.PolyspastonState
import io.legado.app.core.host.shelfpolyspaston.ShelfpolyspastonEvent
import io.legado.app.core.host.shelfpolyspaston.ShelfpolyspastonMark
import io.legado.app.core.host.shelfpolyspaston.ShelfpolyspastonStage
import io.legado.app.core.host.shelfpolyspaston.ShelfpolyspastonStats

/**
 * 滑轮组状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，绳数 / 轮径钳制与
 * 卡死判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ropes 钳到 [1, 6]，越界计 clamped。
 * - ② sheaveMm 钳到 [40, 300]，越界计 clamped；未设绳数时先到的轮径事件被拒。
 * - ③ lift = 绳数/6×0.7 + 轮径/300×0.3，取 min(1) 后钳到 [0,1]。
 * - ④ ropes < 2 时 jammed=true，计 jammed。
 * - ⑤ 同 ropes / sheave 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / jammed）/ Empty（未设绳数）/ Failed。
 */
class ShelfpolyspastonHost {

    private companion object {
        /** 绳数下限（判据①）。 */
        const val ROPES_MIN = 1

        /** 绳数上限（判据①）。 */
        const val ROPES_MAX = 6

        /** 轮径下限（判据②）。 */
        const val SHEAVE_MIN = 40

        /** 轮径上限（判据②）。 */
        const val SHEAVE_MAX = 300

        /** 卡死阈值：绳数严格小于此值判 jammed（判据④）。 */
        const val JAMMED_BELOW = 2

        /** 绳数折合提升力权重（判据③）。 */
        const val WEIGHT_ROPES = 0.7f

        /** 轮径折合提升力权重（判据③）。 */
        const val WEIGHT_SHEAVE = 0.3f
    }

    /** 当前滑轮组快照（不可变，外部只读）；未设绳数时规格为零值。 */
    var state: PolyspastonState = PolyspastonState(
        spec = PolyspastonSpec(ropes = 0, sheaveMm = 0),
        lift = 0f,
        jammed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfpolyspastonStage = ShelfpolyspastonStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfpolyspastonMark = ShelfpolyspastonMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfpolyspastonStats = ShelfpolyspastonStats.Empty
        private set

    /** 当前承重绳数；null 表示未设绳数（Empty）。 */
    private var ropes: Int? = null

    /** 当前轮径（判据②）。 */
    private var sheave: Int = 0

    /** 是否已设过绳数；未设落 Empty（判据⑥）。 */
    private var ropesSet: Boolean = false

    /** 轮径是否已设过；用于区分首次下发与同值幂等。 */
    private var sheaveSet: Boolean = false

    /** 降级置位：发生过 clamped / jammed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfpolyspastonEvent): PolyspastonState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfpolyspastonEvent.SetRopes -> onSetRopes(event.n)
            is ShelfpolyspastonEvent.SetSheave -> onSetSheave(event.mm)
            ShelfpolyspastonEvent.Reset -> onReset()
        }
    }

    private fun onSetRopes(raw: Int): PolyspastonState {
        if (stage == ShelfpolyspastonStage.Failed) {
            return reject()
        }
        val stored = ropes
        if (ropesSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfpolyspastonMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < ROPES_MIN || raw > ROPES_MAX
        val ropesNow = raw.coerceIn(ROPES_MIN, ROPES_MAX)
        ropes = ropesNow
        ropesSet = true
        val jammed = ropesNow < JAMMED_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (jammed) {
            degraded = true
            stats = stats.copy(jammedCount = stats.jammedCount + 1)
        }
        lastMark = when {
            jammed -> ShelfpolyspastonMark.JAMMED
            clamped -> ShelfpolyspastonMark.CLAMPED
            else -> ShelfpolyspastonMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSheave(raw: Int): PolyspastonState {
        if (stage == ShelfpolyspastonStage.Failed) {
            return reject()
        }
        if (!ropesSet) {
            return reject()
        }
        if (sheaveSet && raw == sheave) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfpolyspastonMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < SHEAVE_MIN || raw > SHEAVE_MAX
        sheave = raw.coerceIn(SHEAVE_MIN, SHEAVE_MAX)
        sheaveSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) ShelfpolyspastonMark.CLAMPED else ShelfpolyspastonMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PolyspastonState {
        ropes = null
        sheave = 0
        ropesSet = false
        sheaveSet = false
        degraded = false
        reason = null
        stage = ShelfpolyspastonStage.Empty
        lastMark = ShelfpolyspastonMark.PLAIN
        return publish()
    }

    /** 提升力：绳数/6×0.7 + 轮径/300×0.3，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun liftOf(): Float {
        val ropesPart = (ropes ?: 0).toFloat() / ROPES_MAX * WEIGHT_ROPES
        val sheavePart = sheave.toFloat() / SHEAVE_MAX * WEIGHT_SHEAVE
        val raw = minOf(1f, ropesPart + sheavePart)
        return raw.coerceIn(0f, 1f)
    }

    /** 卡死：绳数严格小于 2（判据④）。 */
    private fun jammedOf(): Boolean {
        val r = ropes
        return r != null && r < JAMMED_BELOW
    }

    private fun refreshStage() {
        if (stage == ShelfpolyspastonStage.Failed) {
            return
        }
        stage = when {
            !ropesSet -> ShelfpolyspastonStage.Empty
            degraded -> ShelfpolyspastonStage.Degraded
            else -> ShelfpolyspastonStage.Ready
        }
    }

    private fun reject(): PolyspastonState {
        lastMark = ShelfpolyspastonMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): PolyspastonState {
        val spec = PolyspastonSpec(ropes = ropes ?: 0, sheaveMm = sheave)
        state = PolyspastonState(spec = spec, lift = liftOf(), jammed = jammedOf())
        return state
    }
}
