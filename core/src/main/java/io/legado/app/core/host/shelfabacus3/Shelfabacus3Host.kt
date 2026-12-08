package io.legado.app.core.host.shelfabacus3

import io.legado.app.core.host.shelfabacus3.Abacus3Spec
import io.legado.app.core.host.shelfabacus3.Abacus3State
import io.legado.app.core.host.shelfabacus3.Shelfabacus3Event
import io.legado.app.core.host.shelfabacus3.Shelfabacus3Mark
import io.legado.app.core.host.shelfabacus3.Shelfabacus3Stage
import io.legado.app.core.host.shelfabacus3.Shelfabacus3Stats

/**
 * 顶板（abacus）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，柱宽 / 线脚钳制与崩边判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① pillarMm 钳到 [8, 60]，越界计 clamped。
 * - ② mouldings 钳到 [0, 4]，越界计 clamped。
 * - ③ crisp = min(1, 线脚/4×0.6 + 柱宽/60×0.4)，钳到 [0,1]。
 * - ④ pillarMm < 14mm 时 chipped=true，计 chipped（14 不判）。
 * - ⑤ 同一 (pillarMm, mouldings) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / chipped）/ Empty（未设柱宽）/ Failed。
 * - ⑦ 未设柱宽时线脚动作被拒，计 rejected。
 */
class Shelfabacus3Host {

    private companion object {
        /** 柱宽下限 mm（判据①）。 */
        const val PILLAR_MIN = 8

        /** 柱宽上限 mm（判据①）。 */
        const val PILLAR_MAX = 60

        /** 线脚下限（判据②）。 */
        const val MOULD_MIN = 0

        /** 线脚上限（判据②）。 */
        const val MOULD_MAX = 4

        /** 崩边阈值：柱宽严格小于此值判 chipped（判据④）。 */
        const val CHIPPED_BELOW = 14

        /** 线脚折合利落度权重（判据③）。 */
        const val WEIGHT_MOULD = 0.6f

        /** 柱宽折合利落度权重（判据③）。 */
        const val WEIGHT_PILLAR = 0.4f

        /** 线脚归一满量程（判据③）。 */
        const val MOULD_FULL = 4f

        /** 柱宽归一满量程（判据③）。 */
        const val PILLAR_FULL = 60f
    }

    /** 当前顶板快照（不可变，外部只读）；未设柱宽时规格为零值。 */
    var state: Abacus3State = Abacus3State(
        spec = Abacus3Spec(pillarMm = PILLAR_MIN, mouldings = MOULD_MIN),
        crisp = 0f,
        chipped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfabacus3Stage = Shelfabacus3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfabacus3Mark = Shelfabacus3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfabacus3Stats = Shelfabacus3Stats.Empty
        private set

    /** 柱宽是否已设置；未设置落 Empty（判据⑥）。 */
    private var pillarSet: Boolean = false
    /** 线脚是否已设置；未设置前钳后默认值与初值相撞会被误判幂等。 */
    private var mouldingsSet: Boolean = false

    /** 当前归一后的柱宽 mm。 */
    private var pillar: Int = PILLAR_MIN

    /** 当前归一后的线脚道数。 */
    private var mouldings: Int = MOULD_MIN

    /** 当前轮廓利落度。 */
    private var crisp: Float = 0f

    /** 当前是否崩边。 */
    private var chipped: Boolean = false

    /** 降级置位：发生过 clamped / chipped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfabacus3Event): Abacus3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfabacus3Event.SetPillar -> onSetPillar(event.mm)
            is Shelfabacus3Event.SetMouldings -> onSetMouldings(event.n)
            Shelfabacus3Event.Reset -> onReset()
        }
    }

    private fun onSetPillar(mm: Int): Abacus3State {
        if (stage == Shelfabacus3Stage.Failed) {
            return reject()
        }
        val clamped = mm < PILLAR_MIN || mm > PILLAR_MAX
        val pillarClamped = mm.coerceIn(PILLAR_MIN, PILLAR_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (pillarSet && pillarClamped == pillar && mouldings == this.mouldings) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfabacus3Mark.IDEMPOTENT
            return publish()
        }

        pillar = pillarClamped
        pillarSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (chipped) {
            degraded = true
            stats = stats.copy(chippedCount = stats.chippedCount + 1)
        }
        lastMark = when {
            clamped -> Shelfabacus3Mark.CLAMPED
            chipped -> Shelfabacus3Mark.CHIPPED
            else -> Shelfabacus3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMouldings(n: Int): Abacus3State {
        if (stage == Shelfabacus3Stage.Failed) {
            return reject()
        }
        // 判据⑦：未设柱宽时线脚动作被拒，快照保持空态。
        if (!pillarSet) {
            return reject()
        }

        val clamped = n < MOULD_MIN || n > MOULD_MAX
        val mouldClamped = n.coerceIn(MOULD_MIN, MOULD_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (mouldingsSet && mouldClamped == mouldings && pillar == this.pillar) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfabacus3Mark.IDEMPOTENT
            return publish()
        }

        mouldings = mouldClamped
        mouldingsSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (chipped) {
            degraded = true
            stats = stats.copy(chippedCount = stats.chippedCount + 1)
        }
        lastMark = when {
            clamped -> Shelfabacus3Mark.CLAMPED
            chipped -> Shelfabacus3Mark.CHIPPED
            else -> Shelfabacus3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 利落度 = 线脚/4×0.6 + 柱宽/60×0.4，钳到 [0,1]；崩边 = 柱宽 < 14（判据③④）。 */
    private fun recompute() {
        val mouldPart = mouldings.toFloat() / MOULD_FULL * WEIGHT_MOULD
        val pillarPart = pillar.toFloat() / PILLAR_FULL * WEIGHT_PILLAR
        crisp = minOf(1f, mouldPart + pillarPart).coerceIn(0f, 1f)
        chipped = pillar < CHIPPED_BELOW
    }

    private fun onReset(): Abacus3State {
        pillarSet = false
        mouldingsSet = false
        pillar = PILLAR_MIN
        mouldings = MOULD_MIN
        crisp = 0f
        chipped = false
        degraded = false
        stage = Shelfabacus3Stage.Empty
        reason = null
        lastMark = Shelfabacus3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Shelfabacus3Stage.Failed) {
            return
        }
        stage = when {
            !pillarSet -> Shelfabacus3Stage.Empty
            degraded -> Shelfabacus3Stage.Degraded
            else -> Shelfabacus3Stage.Ready
        }
    }

    private fun reject(): Abacus3State {
        lastMark = Shelfabacus3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): Abacus3State {
        state = Abacus3State(
            spec = Abacus3Spec(pillarMm = pillar, mouldings = mouldings),
            crisp = crisp,
            chipped = chipped,
        )
        return state
    }
}
