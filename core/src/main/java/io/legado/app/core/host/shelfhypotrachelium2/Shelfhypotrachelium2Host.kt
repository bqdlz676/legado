package io.legado.app.core.host.shelfhypotrachelium2

import io.legado.app.core.host.shelfhypotrachelium2.Hypotrachelium2Spec
import io.legado.app.core.host.shelfhypotrachelium2.Hypotrachelium2State
import io.legado.app.core.host.shelfhypotrachelium2.Shelfhypotrachelium2Event
import io.legado.app.core.host.shelfhypotrachelium2.Shelfhypotrachelium2Mark
import io.legado.app.core.host.shelfhypotrachelium2.Shelfhypotrachelium2Stage
import io.legado.app.core.host.shelfhypotrachelium2.Shelfhypotrachelium2Stats

/**
 * 柱颈状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，颈高 / 凹槽数钳制与
 * 掐腰判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① neckMm 钳到 [20, 140]，越界计 clamped。
 * - ② flutes 钳到 [8, 24]，越界计 clamped；未设颈高时先到的凹槽动作被拒。
 * - ③ transition = 颈高/140×0.55 + 凹槽数/24×0.45，取 min(1) 后钳到 [0,1]。
 * - ④ neckMm < 40 时 pinched=true，计 pinched（40 不判）。
 * - ⑤ 同 neck / flutes 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / pinched）/ Empty（未设颈高）/ Failed。
 */
class Shelfhypotrachelium2Host {

    private companion object {
        /** 颈高下限（判据①）。 */
        const val NECK_MIN = 20

        /** 颈高上限（判据①）。 */
        const val NECK_MAX = 140

        /** 凹槽数下限（判据②）。 */
        const val FLUTE_MIN = 8

        /** 凹槽数上限（判据②）。 */
        const val FLUTE_MAX = 24

        /** 掐腰阈值：颈高严格小于此值判 pinched（判据④）。 */
        const val PINCHED_BELOW = 40

        /** 颈高折合柔顺度权重（判据③）。 */
        const val WEIGHT_NECK = 0.55f

        /** 凹槽数折合柔顺度权重（判据③）。 */
        const val WEIGHT_FLUTE = 0.45f
    }

    /** 当前柱颈快照（不可变，外部只读）；未设颈高时规格为零值。 */
    var state: Hypotrachelium2State = Hypotrachelium2State(
        spec = Hypotrachelium2Spec(neckMm = 0, flutes = 0),
        transition = 0f,
        pinched = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfhypotrachelium2Stage = Shelfhypotrachelium2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfhypotrachelium2Mark = Shelfhypotrachelium2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfhypotrachelium2Stats = Shelfhypotrachelium2Stats.Empty
        private set

    /** 当前颈高；null 表示未设颈高（Empty）。 */
    private var neck: Int? = null

    /** 当前凹槽数（判据②）。 */
    private var flutes: Int = FLUTE_MIN

    /** 是否已设过颈高；未设落 Empty（判据⑥）。 */
    private var neckSet: Boolean = false

    /** 凹槽数是否已设过；用于区分首次下发与同值幂等。 */
    private var fluteSet: Boolean = false

    /** 降级置位：发生过 clamped / pinched 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfhypotrachelium2Event): Hypotrachelium2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfhypotrachelium2Event.SetNeck -> onSetNeck(event.mm)
            is Shelfhypotrachelium2Event.SetFlutes -> onSetFlutes(event.n)
            is Shelfhypotrachelium2Event.Reset -> onReset()
        }
    }

    private fun onSetNeck(raw: Int): Hypotrachelium2State {
        if (stage == Shelfhypotrachelium2Stage.Failed) {
            return reject()
        }
        val stored = neck
        if (neckSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfhypotrachelium2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < NECK_MIN || raw > NECK_MAX
        neck = raw.coerceIn(NECK_MIN, NECK_MAX)
        neckSet = true
        val pinched = pinchedOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (pinched) {
            degraded = true
            stats = stats.copy(pinchedCount = stats.pinchedCount + 1)
        }
        lastMark = when {
            pinched -> Shelfhypotrachelium2Mark.PINCHED
            clamped -> Shelfhypotrachelium2Mark.CLAMPED
            else -> Shelfhypotrachelium2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetFlutes(raw: Int): Hypotrachelium2State {
        if (stage == Shelfhypotrachelium2Stage.Failed) {
            return reject()
        }
        if (!neckSet) {
            return reject()
        }
        if (fluteSet && raw == flutes) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfhypotrachelium2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < FLUTE_MIN || raw > FLUTE_MAX
        flutes = raw.coerceIn(FLUTE_MIN, FLUTE_MAX)
        fluteSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Shelfhypotrachelium2Mark.CLAMPED else Shelfhypotrachelium2Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Hypotrachelium2State {
        neck = null
        flutes = FLUTE_MIN
        neckSet = false
        fluteSet = false
        degraded = false
        reason = null
        stage = Shelfhypotrachelium2Stage.Empty
        lastMark = Shelfhypotrachelium2Mark.PLAIN
        return publish()
    }

    /** 柔顺度：颈高/140×0.55 + 凹槽数/24×0.45，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun transitionOf(): Float {
        val neckPart = (neck ?: 0).toFloat() / NECK_MAX.toFloat() * WEIGHT_NECK
        val flutePart = flutes.toFloat() / FLUTE_MAX.toFloat() * WEIGHT_FLUTE
        val raw = minOf(1f, neckPart + flutePart)
        return raw.coerceIn(0f, 1f)
    }

    /** 掐腰：颈高严格小于 40（判据④）。 */
    private fun pinchedOf(): Boolean = (neck ?: 0) < PINCHED_BELOW

    private fun refreshStage() {
        if (stage == Shelfhypotrachelium2Stage.Failed) {
            return
        }
        stage = when {
            !neckSet -> Shelfhypotrachelium2Stage.Empty
            degraded -> Shelfhypotrachelium2Stage.Degraded
            else -> Shelfhypotrachelium2Stage.Ready
        }
    }

    private fun reject(): Hypotrachelium2State {
        lastMark = Shelfhypotrachelium2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): Hypotrachelium2State {
        val spec = Hypotrachelium2Spec(neckMm = neck ?: 0, flutes = flutes)
        state = Hypotrachelium2State(spec = spec, transition = transitionOf(), pinched = pinchedOf())
        return state
    }
}
