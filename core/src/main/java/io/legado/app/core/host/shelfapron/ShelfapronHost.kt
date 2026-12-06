package io.legado.app.core.host.shelfapron

import io.legado.app.core.host.shelfapron.ShelfapronEvent
import io.legado.app.core.host.shelfapron.ShelfapronMark
import io.legado.app.core.host.shelfapron.ShelfapronSpec
import io.legado.app.core.host.shelfapron.ShelfapronStage
import io.legado.app.core.host.shelfapron.ShelfapronState
import io.legado.app.core.host.shelfapron.ShelfapronStats
import kotlin.math.min

/**
 * 书架裙板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，裙板高 / 离地隙钳制、
 * 防尘折算与碍脚判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① apronHeightMm 钳到 [0, 200]，越界计 clamped。
 * - ② floorClearanceMm 钳到 [0, 100]，越界计 clamped。
 * - ③ dustGuard = min(1, apronHeightMm/200 × 0.7 + floorClearanceMm/100 × 0.3)，钳到 [0, 1]。
 * - ④ floorClearanceMm < 20 时 toeStub=true，计 toeStub。
 * - ⑤ 同高同隙幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / toeStub）/ Empty（未设裙板高）/ Failed。
 */
class ShelfapronHost {

    private companion object {
        /** 裙板高下限（判据①）。 */
        const val HEIGHT_MIN = 0f

        /** 裙板高上限（判据①）。 */
        const val HEIGHT_MAX = 200f

        /** 离地隙下限（判据②）。 */
        const val CLEAR_MIN = 0f

        /** 离地隙上限（判据②）。 */
        const val CLEAR_MAX = 100f

        /** 裙板高满档基准：200mm 时高比为 1（判据③）。 */
        const val HEIGHT_BASE = 200f

        /** 离地隙满档基准：100mm 时隙比为 1（判据③）。 */
        const val CLEAR_BASE = 100f

        /** 裙板高项权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.7f

        /** 离地隙项权重（判据③）。 */
        const val CLEAR_WEIGHT = 0.3f

        /** 防尘度下限（判据③）。 */
        const val GUARD_MIN = 0f

        /** 防尘度上限（判据③）。 */
        const val GUARD_MAX = 1f

        /** 碍脚闸门：离地隙严格小于 20mm 才碍脚（判据④）。 */
        const val TOE_GATE = 20f
    }

    /** 当前裙板快照（不可变，外部只读）。 */
    var state: ShelfapronState = ShelfapronState(
        spec = ShelfapronSpec(apronHeightMm = 0f, floorClearanceMm = 0f),
        dustGuard = 0f,
        toeStub = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfapronStage = ShelfapronStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfapronMark = ShelfapronMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfapronStats = ShelfapronStats.Empty
        private set

    /** 当前裙板高（已钳制）。 */
    private var heightMm: Float = 0f

    /** 当前离地隙（已钳制）。 */
    private var clearanceMm: Float = 0f

    /** 是否已设裙板高（判据⑥ Empty 口径）。 */
    private var heightKnown: Boolean = false

    /** 是否已设离地隙；未设前默认 0mm 不触发碍脚标记，避免空数据误报。 */
    private var clearanceKnown: Boolean = false

    /** 当前碍脚标记（快照回读）。 */
    private var toeStub: Boolean = false

    /** 当前防尘度（快照回读）。 */
    private var dustGuard: Float = 0f

    /** 上一条原始裙板高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 上一条原始离地隙；用于判据⑤幂等比对。 */
    private var rawClear: Float? = null

    /** 降级置位：发生过 clamped / toeStub 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfapronEvent): ShelfapronState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfapronEvent.SetHeight -> onSetHeight(event.h)
            is ShelfapronEvent.SetClearance -> onSetClearance(event.c)
            ShelfapronEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(h: Float): ShelfapronState {
        if (stage == ShelfapronStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("裙板高非有限值：$h")
            return state
        }
        heightKnown = true

        // 判据⑤：连续同高同隙幂等，早退不改状态，避免重复累加碍脚 / 钳制计数。
        val idempotent = rawHeight != null && rawHeight == h && rawClear != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfapronMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        heightMm = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = h

        recomputeGuard()
        toeStub = clearanceKnown && clearanceMm < TOE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfapronMark.CLAMPED
            }
            toeStub -> {
                degraded = true
                stats = stats.copy(toeStubCount = stats.toeStubCount + 1)
                lastMark = ShelfapronMark.TOE_STUB
            }
            else -> lastMark = ShelfapronMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetClearance(c: Float): ShelfapronState {
        if (stage == ShelfapronStage.Failed) {
            return reject()
        }
        // 判据⑥：未设裙板高时离地隙上报被拒，快照保持 Empty。
        if (!heightKnown) {
            return reject()
        }
        if (c.isNaN() || c.isInfinite()) {
            fail("离地隙非有限值：$c")
            return state
        }
        clearanceKnown = true

        // 判据⑤：连续同隙同高幂等，早退不改状态。
        val idempotent = rawHeight != null && rawClear != null && rawClear == c
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfapronMark.IDEMPOTENT
            return publish()
        }

        val clamped = c < CLEAR_MIN || c > CLEAR_MAX
        clearanceMm = c.coerceIn(CLEAR_MIN, CLEAR_MAX)
        rawClear = c

        recomputeGuard()
        toeStub = clearanceMm < TOE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfapronMark.CLAMPED
            }
            toeStub -> {
                degraded = true
                stats = stats.copy(toeStubCount = stats.toeStubCount + 1)
                lastMark = ShelfapronMark.TOE_STUB
            }
            else -> lastMark = ShelfapronMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ShelfapronState {
        heightMm = 0f
        clearanceMm = 0f
        heightKnown = false
        clearanceKnown = false
        toeStub = false
        dustGuard = 0f
        rawHeight = null
        rawClear = null
        degraded = false
        stage = ShelfapronStage.Empty
        reason = null
        lastMark = ShelfapronMark.PLAIN
        return publish()
    }

    /** 判据③：防尘度 = min(1, 高/200×0.7 + 隙/100×0.3)，再钳到 [0, 1]。 */
    private fun recomputeGuard() {
        val heightPart = heightMm / HEIGHT_BASE * HEIGHT_WEIGHT
        val clearPart = clearanceMm / CLEAR_BASE * CLEAR_WEIGHT
        val rawGuard = heightPart + clearPart
        dustGuard = min(GUARD_MAX, rawGuard.coerceIn(GUARD_MIN, GUARD_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelfapronStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ShelfapronStage.Empty
            degraded -> ShelfapronStage.Degraded
            else -> ShelfapronStage.Ready
        }
    }

    private fun reject(): ShelfapronState {
        lastMark = ShelfapronMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfapronStage.Failed
        lastMark = ShelfapronMark.INVALID
    }

    private fun publish(): ShelfapronState {
        state = ShelfapronState(
            spec = ShelfapronSpec(apronHeightMm = heightMm, floorClearanceMm = clearanceMm),
            dustGuard = dustGuard,
            toeStub = toeStub,
        )
        return state
    }
}
