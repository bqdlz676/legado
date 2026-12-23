package io.legado.app.core.host.readingdiplois

import io.legado.app.core.host.readingdiplois.DiploisSpec
import io.legado.app.core.host.readingdiplois.DiploisState
import io.legado.app.core.host.readingdiplois.ReadingdiploisEvent
import io.legado.app.core.host.readingdiplois.ReadingdiploisMark
import io.legado.app.core.host.readingdiplois.ReadingdiploisStage
import io.legado.app.core.host.readingdiplois.ReadingdiploisStats

/**
 * 双层架（diplois）状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，层数 / 架宽钳制与局促判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - ① tiers 钳到 [1, 8]，越界计 clamped。
 * - ② railMm 钳到 [400, 2000]，越界计 clamped。
 * - ③ access = min(1, 架宽/2000×0.65 + (8−层数)/7×0.35)，钳到 [0,1]。
 * - ④ railMm < 600mm 时 cramped=true，计 cramped（600 不判）。
 * - ⑤ 同一 (tiers, railMm) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / cramped）/ Empty（未设层数）/ Failed。
 * - ⑦ 未设层数时架宽动作被拒，计 rejected。
 */
class ReadingdiploisHost {

    private companion object {
        /** 层数下限（判据①）。 */
        const val TIERS_MIN = 1

        /** 层数上限（判据①）。 */
        const val TIERS_MAX = 8

        /** 架宽下限 mm（判据②）。 */
        const val RAIL_MIN = 400

        /** 架宽上限 mm（判据②）。 */
        const val RAIL_MAX = 2000

        /** 局促阈值：架宽严格小于此值判 cramped（判据④）。 */
        const val CRAMPED_BELOW = 600

        /** 架宽折合可达度权重（判据③）。 */
        const val WEIGHT_RAIL = 0.65f

        /** 层数折合可达度权重（判据③）。 */
        const val WEIGHT_TIER = 0.35f

        /** 架宽归一满量程（判据③）。 */
        const val RAIL_FULL = 2000f

        /** 层数归一满量程（判据③）。 */
        const val TIER_FULL = 7f
    }

    /** 当前双层架快照（不可变，外部只读）；未设层数时规格为零值。 */
    var state: DiploisState = DiploisState(
        spec = DiploisSpec(tiers = TIERS_MIN, railMm = RAIL_MIN),
        access = 0f,
        cramped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingdiploisStage = ReadingdiploisStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingdiploisMark = ReadingdiploisMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingdiploisStats = ReadingdiploisStats.Empty
        private set

    /** 层数是否已设置；未设置落 Empty（判据⑥）。 */
    private var tiersSet: Boolean = false

    /** 架宽是否已设置；局促判定只回读已设架宽（判据④）。 */
    private var railSet: Boolean = false

    /** 当前归一后的层数。 */
    private var tiers: Int = TIERS_MIN

    /** 当前归一后的架宽 mm。 */
    private var rail: Int = RAIL_MIN

    /** 上一条原始层数；用于判据⑤幂等比对。 */
    private var rawTiers: Int? = null

    /** 上一条原始架宽；用于判据⑤幂等比对。 */
    private var rawRail: Int? = null

    /** 当前取阅可达度。 */
    private var access: Float = 0f

    /** 当前是否局促。 */
    private var cramped: Boolean = false

    /** 降级置位：发生过 clamped / cramped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingdiploisEvent): DiploisState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingdiploisEvent.SetTiers -> onSetTiers(event.n)
            is ReadingdiploisEvent.SetRail -> onSetRail(event.mm)
            ReadingdiploisEvent.Reset -> onReset()
        }
    }

    private fun onSetTiers(n: Int): DiploisState {
        if (stage == ReadingdiploisStage.Failed) {
            return reject()
        }
        val clamped = n < TIERS_MIN || n > TIERS_MAX
        val tierClamped = n.coerceIn(TIERS_MIN, TIERS_MAX)
        // 判据⑤：同一原始 (tiers, railMm) 重复下发才幂等；未设过架宽不参与幂等比对。
        if (rawTiers != null && rawTiers == n && rawRail != null && rawRail == rail) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingdiploisMark.IDEMPOTENT
            return publish()
        }

        tiers = tierClamped
        tiersSet = true
        rawTiers = n
        rawRail = rail
        recompute()
        // 判据④：层数事件只回读已设架宽的局促状态；架宽未设不得按默认最小值判局促。
        cramped = railSet && rail < CRAMPED_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (cramped) {
            degraded = true
            stats = stats.copy(crampedCount = stats.crampedCount + 1)
        }
        lastMark = when {
            cramped -> ReadingdiploisMark.CRAMPED
            clamped -> ReadingdiploisMark.CLAMPED
            else -> ReadingdiploisMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRail(mm: Int): DiploisState {
        if (stage == ReadingdiploisStage.Failed) {
            return reject()
        }
        // 判据⑦：未设层数时架宽动作被拒，快照保持空态。
        if (!tiersSet) {
            return reject()
        }

        val clamped = mm < RAIL_MIN || mm > RAIL_MAX
        val railClamped = mm.coerceIn(RAIL_MIN, RAIL_MAX)
        // 判据⑤：同一原始 (tiers, railMm) 重复下发才幂等；层数未设不参与幂等比对。
        if (rawTiers != null && rawTiers == tiers && rawRail != null && rawRail == mm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingdiploisMark.IDEMPOTENT
            return publish()
        }

        rail = railClamped
        railSet = true
        rawRail = mm
        recompute()
        cramped = rail < CRAMPED_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (cramped) {
            degraded = true
            stats = stats.copy(crampedCount = stats.crampedCount + 1)
        }
        lastMark = when {
            cramped -> ReadingdiploisMark.CRAMPED
            clamped -> ReadingdiploisMark.CLAMPED
            else -> ReadingdiploisMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 可达度 = 架宽/2000×0.65 + (8−层数)/7×0.35，钳到 [0,1]（判据③）；局促在各事件处按架宽判读。 */
    private fun recompute() {
        val railPart = rail.toFloat() / RAIL_FULL * WEIGHT_RAIL
        val tierPart = (TIERS_MAX - tiers).toFloat() / TIER_FULL * WEIGHT_TIER
        access = minOf(1f, railPart + tierPart).coerceIn(0f, 1f)
    }

    private fun onReset(): DiploisState {
        tiersSet = false
        railSet = false
        tiers = TIERS_MIN
        rail = RAIL_MIN
        rawTiers = null
        rawRail = null
        access = 0f
        cramped = false
        degraded = false
        stage = ReadingdiploisStage.Empty
        reason = null
        lastMark = ReadingdiploisMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingdiploisStage.Failed) {
            return
        }
        stage = when {
            !tiersSet -> ReadingdiploisStage.Empty
            degraded -> ReadingdiploisStage.Degraded
            else -> ReadingdiploisStage.Ready
        }
    }

    private fun reject(): DiploisState {
        lastMark = ReadingdiploisMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): DiploisState {
        state = DiploisState(
            spec = DiploisSpec(tiers = tiers, railMm = rail),
            access = access,
            cramped = cramped,
        )
        return state
    }
}
