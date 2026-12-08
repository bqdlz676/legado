package io.legado.app.core.host.shelfvolute3

import io.legado.app.core.host.shelfvolute3.Shelfvolute3Event
import io.legado.app.core.host.shelfvolute3.Shelfvolute3Mark
import io.legado.app.core.host.shelfvolute3.Shelfvolute3Stage
import io.legado.app.core.host.shelfvolute3.Shelfvolute3Stats
import io.legado.app.core.host.shelfvolute3.Volute3Spec
import io.legado.app.core.host.shelfvolute3.Volute3State

/**
 * 涡卷饰状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，圈数 / 进深钳制与松脱判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① turns 钳到 [1, 8]，越界计 clamped。
 * - ② depthMm 钳到 [10, 120]，越界计 clamped。
 * - ③ coil = min(1, 圈数/8×0.55 + 进深/120×0.45)，钳到 [0,1]。
 * - ④ turns < 3 时 loose=true，计 loose（3 不判）。
 * - ⑤ 同一 (turns, depthMm) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / loose）/ Empty（未设圈数）/ Failed。
 * - ⑦ 未设圈数时进深动作被拒，计 rejected。
 */
class Shelfvolute3Host {

    private companion object {
        /** 圈数下限（判据①）。 */
        const val TURN_MIN = 1

        /** 圈数上限（判据①）。 */
        const val TURN_MAX = 8

        /** 进深下限 mm（判据②）。 */
        const val DEPTH_MIN = 10

        /** 进深上限 mm（判据②）。 */
        const val DEPTH_MAX = 120

        /** 松脱阈值：圈数严格小于此值判 loose（判据④）。 */
        const val LOOSE_BELOW = 3

        /** 圈数折合卷曲度权重（判据③）。 */
        const val WEIGHT_TURN = 0.55f

        /** 进深折合卷曲度权重（判据③）。 */
        const val WEIGHT_DEPTH = 0.45f

        /** 圈数归一满量程（判据③）。 */
        const val TURN_FULL = 8f

        /** 进深归一满量程（判据③）。 */
        const val DEPTH_FULL = 120f
    }

    /** 当前涡卷饰快照（不可变，外部只读）；未设圈数时规格为下限值。 */
    var state: Volute3State = Volute3State(
        spec = Volute3Spec(turns = TURN_MIN, depthMm = DEPTH_MIN),
        coil = 0f,
        loose = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfvolute3Stage = Shelfvolute3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfvolute3Mark = Shelfvolute3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfvolute3Stats = Shelfvolute3Stats.Empty
        private set

    /** 圈数是否已设置；未设置落 Empty（判据⑥）。 */
    private var turnsSet: Boolean = false
    /** 进深是否已设置；未设置前钳后默认值与初值相撞会被误判幂等。 */
    private var depthSet: Boolean = false

    /** 当前归一后的圈数。 */
    private var turns: Int = TURN_MIN

    /** 当前归一后的进深 mm。 */
    private var depth: Int = DEPTH_MIN

    /** 当前卷曲度。 */
    private var coil: Float = 0f

    /** 当前是否松脱。 */
    private var loose: Boolean = false

    /** 降级置位：发生过 clamped / loose 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfvolute3Event): Volute3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfvolute3Event.SetTurns -> onSetTurns(event.n)
            is Shelfvolute3Event.SetDepth -> onSetDepth(event.mm)
            Shelfvolute3Event.Reset -> onReset()
        }
    }

    private fun onSetTurns(n: Int): Volute3State {
        if (stage == Shelfvolute3Stage.Failed) {
            return reject()
        }
        val clamped = n < TURN_MIN || n > TURN_MAX
        val turnClamped = n.coerceIn(TURN_MIN, TURN_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (turnsSet && turnClamped == turns && depth == this.depth) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfvolute3Mark.IDEMPOTENT
            return publish()
        }

        turns = turnClamped
        turnsSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (loose) {
            degraded = true
            stats = stats.copy(looseCount = stats.looseCount + 1)
        }
        lastMark = when {
            clamped -> Shelfvolute3Mark.CLAMPED
            loose -> Shelfvolute3Mark.LOOSE
            else -> Shelfvolute3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(mm: Int): Volute3State {
        if (stage == Shelfvolute3Stage.Failed) {
            return reject()
        }
        // 判据⑦：未设圈数时进深动作被拒，快照保持空态。
        if (!turnsSet) {
            return reject()
        }

        val clamped = mm < DEPTH_MIN || mm > DEPTH_MAX
        val depthClamped = mm.coerceIn(DEPTH_MIN, DEPTH_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (depthSet && depthClamped == depth && turns == this.turns) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfvolute3Mark.IDEMPOTENT
            return publish()
        }

        depth = depthClamped
        depthSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (loose) {
            degraded = true
            stats = stats.copy(looseCount = stats.looseCount + 1)
        }
        lastMark = when {
            clamped -> Shelfvolute3Mark.CLAMPED
            loose -> Shelfvolute3Mark.LOOSE
            else -> Shelfvolute3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 卷曲度 = 圈数/8×0.55 + 进深/120×0.45，钳到 [0,1]；松脱 = 圈数 < 3（判据③④）。 */
    private fun recompute() {
        val turnPart = turns.toFloat() / TURN_FULL * WEIGHT_TURN
        val depthPart = depth.toFloat() / DEPTH_FULL * WEIGHT_DEPTH
        coil = minOf(1f, turnPart + depthPart).coerceIn(0f, 1f)
        loose = turns < LOOSE_BELOW
    }

    private fun onReset(): Volute3State {
        turnsSet = false
        depthSet = false
        turns = TURN_MIN
        depth = DEPTH_MIN
        coil = 0f
        loose = false
        degraded = false
        stage = Shelfvolute3Stage.Empty
        reason = null
        lastMark = Shelfvolute3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Shelfvolute3Stage.Failed) {
            return
        }
        stage = when {
            !turnsSet -> Shelfvolute3Stage.Empty
            degraded -> Shelfvolute3Stage.Degraded
            else -> Shelfvolute3Stage.Ready
        }
    }

    private fun reject(): Volute3State {
        lastMark = Shelfvolute3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): Volute3State {
        state = Volute3State(
            spec = Volute3Spec(turns = turns, depthMm = depth),
            coil = coil,
            loose = loose,
        )
        return state
    }
}
