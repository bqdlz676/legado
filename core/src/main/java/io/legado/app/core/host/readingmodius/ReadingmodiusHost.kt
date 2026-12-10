package io.legado.app.core.host.readingmodius

import io.legado.app.core.host.readingmodius.ModiusSpec
import io.legado.app.core.host.readingmodius.ModiusState
import io.legado.app.core.host.readingmodius.ReadingmodiusEvent
import io.legado.app.core.host.readingmodius.ReadingmodiusMark
import io.legado.app.core.host.readingmodius.ReadingmodiusStage
import io.legado.app.core.host.readingmodius.ReadingmodiusStats

/**
 * 量斗状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，斗数 / 斗宽钳制与
 * 溢出判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① scoops 钳到 [0, 12]，越界计 clamped。
 * - ② binMm 钳到 [200, 1600]，越界计 clamped；未设斗数时先到的斗宽动作被拒。
 * - ③ fullness = 斗数/12×0.6 + 斗宽/1600×0.4，取 min(1) 后钳到 [0,1]。
 * - ④ fullness > 0.9f 时 spilling=true，计 spilling。
 * - ⑤ 同 scoops / bin 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / spilling）/ Empty（未设斗数）/ Failed。
 */
class ReadingmodiusHost {

    private companion object {
        /** 斗数下限（判据①）。 */
        const val SCOOP_MIN = 0

        /** 斗数上限（判据①）。 */
        const val SCOOP_MAX = 12

        /** 斗宽下限（判据②）。 */
        const val BIN_MIN = 200

        /** 斗宽上限（判据②）。 */
        const val BIN_MAX = 1600

        /** 溢出阈值：充盈度严格大于此值判 spilling（判据④）。 */
        const val SPILLING_ABOVE = 0.9f

        /** 斗数折合充盈度权重（判据③）。 */
        const val WEIGHT_SCOOP = 0.6f

        /** 斗宽折合充盈度权重（判据③）。 */
        const val WEIGHT_BIN = 0.4f
    }

    /** 当前量斗快照（不可变，外部只读）；未设斗数时规格为零值。 */
    var state: ModiusState = ModiusState(
        spec = ModiusSpec(scoops = 0, binMm = 0),
        fullness = 0f,
        spilling = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingmodiusStage = ReadingmodiusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingmodiusMark = ReadingmodiusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingmodiusStats = ReadingmodiusStats.Empty
        private set

    /** 当前斗数；null 表示未设斗数（Empty）。 */
    private var scoops: Int? = null

    /** 当前斗宽（判据②）。 */
    private var binMm: Int = BIN_MIN

    /** 是否已设过斗数；未设落 Empty（判据⑥）。 */
    private var scoopsSet: Boolean = false

    /** 斗宽是否已设过；用于区分首次下发与同值幂等。 */
    private var binSet: Boolean = false

    /** 降级置位：发生过 clamped / spilling 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingmodiusEvent): ModiusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingmodiusEvent.SetScoops -> onSetScoops(event.n)
            is ReadingmodiusEvent.SetBin -> onSetBin(event.mm)
            is ReadingmodiusEvent.Reset -> onReset()
        }
    }

    private fun onSetScoops(raw: Int): ModiusState {
        if (stage == ReadingmodiusStage.Failed) {
            return reject()
        }
        val stored = scoops
        if (scoopsSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingmodiusMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < SCOOP_MIN || raw > SCOOP_MAX
        scoops = raw.coerceIn(SCOOP_MIN, SCOOP_MAX)
        scoopsSet = true
        finishSuccess(clamped, false)
        return publish()
    }

    private fun onSetBin(raw: Int): ModiusState {
        if (stage == ReadingmodiusStage.Failed) {
            return reject()
        }
        if (!scoopsSet) {
            return reject()
        }
        if (binSet && raw == binMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingmodiusMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < BIN_MIN || raw > BIN_MAX
        binMm = raw.coerceIn(BIN_MIN, BIN_MAX)
        binSet = true
        finishSuccess(clamped, true)
        return publish()
    }

    private fun onReset(): ModiusState {
        scoops = null
        binMm = BIN_MIN
        scoopsSet = false
        binSet = false
        degraded = false
        reason = null
        stage = ReadingmodiusStage.Empty
        lastMark = ReadingmodiusMark.PLAIN
        return publish()
    }

    /** 充盈度：斗数/12×0.6 + 斗宽/1600×0.4，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun fullnessOf(): Float {
        val scoopPart = (scoops ?: 0).toFloat() / SCOOP_MAX.toFloat() * WEIGHT_SCOOP
        val binPart = binMm.toFloat() / BIN_MAX.toFloat() * WEIGHT_BIN
        val raw = minOf(1f, scoopPart + binPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 溢出：充盈度严格大于 0.9（判据④）。 */
    private fun spillingOf(): Boolean = fullnessOf() > SPILLING_ABOVE

    /** 成功落库后统一收口：钳制 / 溢出计数、标记与成功计数。溢出由斗数/斗宽双字段折算充盈度决定，只在斗宽 setter 收口计数，斗数事件不累计。 */
    private fun finishSuccess(clamped: Boolean, countSpilling: Boolean) {
        val spilling = spillingOf()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (countSpilling && spilling) {
            degraded = true
            stats = stats.copy(spillingCount = stats.spillingCount + 1)
        }
        lastMark = when {
            countSpilling && spilling -> ReadingmodiusMark.SPILLING
            clamped -> ReadingmodiusMark.CLAMPED
            else -> ReadingmodiusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
    }

    private fun refreshStage() {
        if (stage == ReadingmodiusStage.Failed) {
            return
        }
        stage = when {
            !scoopsSet -> ReadingmodiusStage.Empty
            degraded -> ReadingmodiusStage.Degraded
            else -> ReadingmodiusStage.Ready
        }
    }

    private fun reject(): ModiusState {
        lastMark = ReadingmodiusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): ModiusState {
        val spec = ModiusSpec(scoops = scoops ?: 0, binMm = binMm)
        state = ModiusState(spec = spec, fullness = fullnessOf(), spilling = spillingOf())
        return state
    }
}
