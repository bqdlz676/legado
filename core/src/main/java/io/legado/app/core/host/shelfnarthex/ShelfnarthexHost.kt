package io.legado.app.core.host.shelfnarthex

import io.legado.app.core.host.shelfnarthex.NarthexEvent
import io.legado.app.core.host.shelfnarthex.NarthexSpec
import io.legado.app.core.host.shelfnarthex.NarthexState
import io.legado.app.core.host.shelfnarthex.ShelfnarthexMark
import io.legado.app.core.host.shelfnarthex.ShelfnarthexStage
import io.legado.app.core.host.shelfnarthex.ShelfnarthexStats

/**
 * 前廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，门数 / 廊宽钳制与
 * 拥堵判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① doors 钳到 [1, 6]，越界计 clamped。
 * - ② porchMm 钳到 [600, 3000]，越界计 clamped。
 * - ③ throughput = 门数/6×0.5 + 廊宽/3000×0.5，取 min(1) 后钳到 [0,1]。
 * - ④ porchMm < 900 时 congested=true，计 congested（900 不判）。
 * - ⑤ 同门数同廊宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped/congested）/ Empty（未设门数）/ Failed。
 */
class ShelfnarthexHost {

    private companion object {
        /** 门数下限（判据①）。 */
        const val DOOR_MIN = 1

        /** 门数上限（判据①）。 */
        const val DOOR_MAX = 6

        /** 廊宽下限（判据②）。 */
        const val PORCH_MIN = 600

        /** 廊宽上限（判据②）。 */
        const val PORCH_MAX = 3000

        /** 拥堵阈值：廊宽严格小于此值判 congested（判据④）。 */
        const val CONGESTED_BELOW = 900

        /** 门数折合通行效率权重（判据③）。 */
        const val WEIGHT_DOOR = 0.5f

        /** 廊宽折合通行效率权重（判据③）。 */
        const val WEIGHT_PORCH = 0.5f

        /** 廊宽折算满额（判据③）。 */
        const val PORCH_DENOM = 3000f

        /** 门数折算满额（判据③）。 */
        const val DOOR_DENOM = 6f
    }

    /** 当前前廊快照（不可变，外部只读）；未设门数时规格为零值。 */
    var state: NarthexState = NarthexState(
        spec = NarthexSpec(doors = 0, porchMm = 0),
        throughput = 0f,
        congested = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfnarthexStage = ShelfnarthexStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfnarthexMark = ShelfnarthexMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfnarthexStats = ShelfnarthexStats.Empty
        private set

    /** 当前门数；null 表示未设门数（Empty）。 */
    private var doors: Int? = null

    /** 当前廊宽（毫米，判据②）。 */
    private var porch: Int = 0

    /** 是否已设过门数；未设落 Empty（判据⑥）。 */
    private var doorsSet: Boolean = false

    /** 廊宽是否已设过；用于区分首次下发与同值幂等。 */
    private var porchSet: Boolean = false

    /** 降级置位：发生过 clamped / congested 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: NarthexEvent): NarthexState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is NarthexEvent.SetDoors -> onSetDoors(event.n)
            is NarthexEvent.SetPorch -> onSetPorch(event.mm)
            is NarthexEvent.Reset -> onReset()
        }
    }

    private fun onSetDoors(raw: Int): NarthexState {
        if (stage == ShelfnarthexStage.Failed) {
            return reject()
        }
        val stored = doors
        if (doorsSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfnarthexMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < DOOR_MIN || raw > DOOR_MAX
        doors = raw.coerceIn(DOOR_MIN, DOOR_MAX)
        doorsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) ShelfnarthexMark.CLAMPED else ShelfnarthexMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPorch(raw: Int): NarthexState {
        if (stage == ShelfnarthexStage.Failed) {
            return reject()
        }
        if (!doorsSet) {
            return reject()
        }
        if (porchSet && raw == porch) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfnarthexMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < PORCH_MIN || raw > PORCH_MAX
        porch = raw.coerceIn(PORCH_MIN, PORCH_MAX)
        porchSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (congestedOf()) {
            degraded = true
            stats = stats.copy(congestedCount = stats.congestedCount + 1)
        }
        lastMark = when {
            congestedOf() -> ShelfnarthexMark.CONGESTED
            clamped -> ShelfnarthexMark.CLAMPED
            else -> ShelfnarthexMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): NarthexState {
        doors = null
        porch = 0
        doorsSet = false
        porchSet = false
        degraded = false
        reason = null
        stage = ShelfnarthexStage.Empty
        lastMark = ShelfnarthexMark.PLAIN
        return publish()
    }

    /** 通行效率：门数/6×0.5 + 廊宽/3000×0.5，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun throughputOf(): Float {
        if (!doorsSet) {
            return 0f
        }
        val doorPart = (doors ?: 0).toFloat() / DOOR_DENOM * WEIGHT_DOOR
        val porchPart = porch.toFloat() / PORCH_DENOM * WEIGHT_PORCH
        val raw = minOf(1f, doorPart + porchPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 拥堵：廊宽已设且严格小于 900 毫米（判据④）。 */
    private fun congestedOf(): Boolean = porchSet && porch < CONGESTED_BELOW

    private fun refreshStage() {
        if (stage == ShelfnarthexStage.Failed) {
            return
        }
        stage = when {
            !doorsSet -> ShelfnarthexStage.Empty
            degraded -> ShelfnarthexStage.Degraded
            else -> ShelfnarthexStage.Ready
        }
    }

    private fun reject(): NarthexState {
        lastMark = ShelfnarthexMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfnarthexStage.Failed
        lastMark = ShelfnarthexMark.INVALID
    }

    private fun publish(): NarthexState {
        val spec = NarthexSpec(doors = doors ?: 0, porchMm = porch)
        state = NarthexState(spec = spec, throughput = throughputOf(), congested = congestedOf())
        return state
    }
}
