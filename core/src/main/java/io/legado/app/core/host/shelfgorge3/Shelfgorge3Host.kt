package io.legado.app.core.host.shelfgorge3

import io.legado.app.core.host.shelfgorge3.Gorge3Spec
import io.legado.app.core.host.shelfgorge3.Gorge3State
import io.legado.app.core.host.shelfgorge3.Shelfgorge3Event
import io.legado.app.core.host.shelfgorge3.Shelfgorge3Mark
import io.legado.app.core.host.shelfgorge3.Shelfgorge3Stage
import io.legado.app.core.host.shelfgorge3.Shelfgorge3Stats

/**
 * 刻槽饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，槽数 / 扫掠深度钳制、
 * 刻塑感折算与钝口判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① flutes 钳到 [2, 12]，越界计 clamped。
 * - ② sweepMm 钳到 [8, 80]，越界计 clamped。
 * - ③ carve = 槽数/12×0.5 + 扫掠/80×0.5，取 min(1) 后钳到 [0,1]。
 * - ④ sweepMm < 20 时 blunt=true，计 blunt（20 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / blunt）/ Empty（未设槽数）/ Failed；未设槽数时扫掠动作被拒。
 */
class ShelfGorge3Host {

    private companion object {
        /** 槽数下限（判据①）。 */
        const val FLUTES_MIN = 2

        /** 槽数上限（判据①）。 */
        const val FLUTES_MAX = 12

        /** 扫掠深度下限 mm（判据②）。 */
        const val SWEEP_MIN = 8

        /** 扫掠深度上限 mm（判据②）。 */
        const val SWEEP_MAX = 80

        /** 钝口闸门：扫掠深度严格小于此值判 blunt（判据④）。 */
        const val BLUNT_BELOW = 20

        /** 槽数折合刻塑感权重（判据③）。 */
        const val WEIGHT_FLUTES = 0.5f

        /** 扫掠折合刻塑感权重（判据③）。 */
        const val WEIGHT_SWEEP = 0.5f

        /** 槽数归一分母（判据③）。 */
        const val FLUTES_NORM = 12f

        /** 扫掠归一分母 mm（判据③）。 */
        const val SWEEP_NORM = 80f

        /** 刻塑感归一上限（判据③）。 */
        const val CARVE_MAX = 1f
    }

    /** 当前刻槽快照（不可变，外部只读）；未设槽数时规格为零值。 */
    var state: Gorge3State = Gorge3State(
        spec = Gorge3Spec(flutes = 0, sweepMm = 0),
        carve = 0f,
        blunt = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfgorge3Stage = Shelfgorge3Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfgorge3Mark = Shelfgorge3Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfgorge3Stats = Shelfgorge3Stats.Empty
        private set

    /** 当前归一后的槽数。 */
    private var flutes: Int = 0

    /** 槽数是否已设置；未设置落 Empty（判据⑥）。 */
    private var flutesSet: Boolean = false

    /** 当前归一后的扫掠深度 mm。 */
    private var sweep: Int = 0

    /** 扫掠深度是否已设置；未设置前不触发刻塑感折算与钝口判定（边界守卫）。 */
    private var sweepSet: Boolean = false

    /** 当前刻塑感折算值。 */
    private var carve: Float = 0f

    /** 当前是否钝口。 */
    private var blunt: Boolean = false

    /** 降级置位：发生过 clamped / blunt 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfgorge3Event): Gorge3State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfgorge3Event.SetFlutes -> onSetFlutes(event.n)
            is Shelfgorge3Event.SetSweep -> onSetSweep(event.mm)
            Shelfgorge3Event.Reset -> onReset()
        }
    }

    private fun onSetFlutes(n: Int): Gorge3State {
        if (stage == Shelfgorge3Stage.Failed) {
            return reject()
        }
        val clamped = n < FLUTES_MIN || n > FLUTES_MAX
        val flutesClamped = n.coerceIn(FLUTES_MIN, FLUTES_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (flutesSet && flutes == flutesClamped && sweep == this.sweep) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfgorge3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        flutes = flutesClamped
        flutesSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (blunt) {
            degraded = true
            stats = stats.copy(bluntCount = stats.bluntCount + 1)
        }
        lastMark = when {
            blunt -> Shelfgorge3Mark.BLUNT
            clamped -> Shelfgorge3Mark.CLAMPED
            else -> Shelfgorge3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSweep(mm: Int): Gorge3State {
        if (stage == Shelfgorge3Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设槽数时扫掠动作被拒，快照保持空态。
        if (!flutesSet) {
            return reject()
        }
        val clamped = mm < SWEEP_MIN || mm > SWEEP_MAX
        val sweepClamped = mm.coerceIn(SWEEP_MIN, SWEEP_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (sweepSet && sweep == sweepClamped && flutes == this.flutes) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfgorge3Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        sweep = sweepClamped
        sweepSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (blunt) {
            degraded = true
            stats = stats.copy(bluntCount = stats.bluntCount + 1)
        }
        lastMark = when {
            blunt -> Shelfgorge3Mark.BLUNT
            clamped -> Shelfgorge3Mark.CLAMPED
            else -> Shelfgorge3Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 刻塑感 = min(1, 槽数/12×0.5 + 扫掠/80×0.5)；钝口 = 扫掠 < 20（判据③④）。 */
    private fun recompute() {
        if (!flutesSet) {
            carve = 0f
            blunt = false
            return
        }
        // W586 教训：第二字段未设前不回读钝口判定，避免拿默认值误判。
        if (!sweepSet) {
            carve = 0f
            blunt = false
            return
        }
        val flutesPart = flutes.toFloat() / FLUTES_NORM * WEIGHT_FLUTES
        val sweepPart = sweep.toFloat() / SWEEP_NORM * WEIGHT_SWEEP
        val raw = flutesPart + sweepPart
        carve = minOf(CARVE_MAX, raw).coerceIn(0f, CARVE_MAX)
        blunt = sweep < BLUNT_BELOW
    }

    private fun onReset(): Gorge3State {
        flutes = 0
        flutesSet = false
        sweep = 0
        sweepSet = false
        carve = 0f
        blunt = false
        degraded = false
        stage = Shelfgorge3Stage.Empty
        reason = null
        lastMark = Shelfgorge3Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Shelfgorge3Stage.Failed) {
            return
        }
        stage = when {
            !flutesSet -> Shelfgorge3Stage.Empty
            degraded -> Shelfgorge3Stage.Degraded
            else -> Shelfgorge3Stage.Ready
        }
    }

    private fun reject(): Gorge3State {
        lastMark = Shelfgorge3Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): Gorge3State {
        state = Gorge3State(
            spec = Gorge3Spec(flutes = flutes, sweepMm = sweep),
            carve = carve,
            blunt = blunt,
        )
        return state
    }
}
