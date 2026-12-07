package io.legado.app.core.host.shelfmutulus

import io.legado.app.core.host.shelfmutulus.MutulusEvent
import io.legado.app.core.host.shelfmutulus.MutulusMark
import io.legado.app.core.host.shelfmutulus.MutulusStage
import io.legado.app.core.host.shelfmutulus.MutulusSpec
import io.legado.app.core.host.shelfmutulus.MutulusState
import io.legado.app.core.host.shelfmutulus.ShelfmutulusStats

/**
 * 托块状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，块长 / 栓数钳制与
 * 松动判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① blockMm 钳到 [30, 240]，越界计 clamped。
 * - ② pegs 钳到 [1, 4]，越界计 clamped。
 * - ③ hold = min(1, 块长/240×0.5 + 栓数/4×0.5)，再钳到 [0,1]。
 * - ④ pegs < 2 时 loose=true，计 loose（2 不判）。
 * - ⑤ 同块长 / 栓数重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped/loose）/ Empty（未设块长）/ Failed。
 */
class ShelfmutulusHost {

    private companion object {
        /** 块长下限（判据①）。 */
        const val BLOCK_MIN = 30

        /** 块长上限（判据①）。 */
        const val BLOCK_MAX = 240

        /** 栓数下限（判据②）。 */
        const val PEG_MIN = 1

        /** 栓数上限（判据②）。 */
        const val PEG_MAX = 4

        /** 松动阈值：栓数严格小于此值判 loose（判据④）。 */
        const val LOOSE_BELOW = 2

        /** 块长折合承接度权重（判据③）。 */
        const val WEIGHT_BLOCK = 0.5f

        /** 栓数折合承接度权重（判据③）。 */
        const val WEIGHT_PEGS = 0.5f

        /** 块长折算满额（判据③）。 */
        const val BLOCK_DENOM = 240f

        /** 栓数折算满额（判据③）。 */
        const val PEG_DENOM = 4f
    }

    /** 当前托块快照（不可变，外部只读）；未设块长时规格为零值。 */
    var state: MutulusState = MutulusState(
        spec = MutulusSpec(blockMm = 0, pegs = 0),
        hold = 0f,
        loose = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: MutulusStage = MutulusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MutulusMark = MutulusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfmutulusStats = ShelfmutulusStats.Empty
        private set

    /** 当前块长；null 表示未设块长（Empty）。 */
    private var block: Int? = null

    /** 当前栓数（判据②）。 */
    private var pegs: Int = 0

    /** 是否已设过块长；未设落 Empty（判据⑥）。 */
    private var blockSet: Boolean = false

    /** 栓数是否已设过；用于区分首次下发与同值幂等。 */
    private var pegsSet: Boolean = false

    /** 降级置位：发生过 clamped / loose 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: MutulusEvent): MutulusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is MutulusEvent.SetBlock -> onSetBlock(event.mm)
            is MutulusEvent.SetPegs -> onSetPegs(event.n)
            is MutulusEvent.Reset -> onReset()
        }
    }

    private fun onSetBlock(raw: Int): MutulusState {
        if (stage == MutulusStage.Failed) {
            return reject()
        }
        val stored = block
        if (blockSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = MutulusMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < BLOCK_MIN || raw > BLOCK_MAX
        block = raw.coerceIn(BLOCK_MIN, BLOCK_MAX)
        blockSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) MutulusMark.CLAMPED else MutulusMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPegs(raw: Int): MutulusState {
        if (stage == MutulusStage.Failed) {
            return reject()
        }
        if (!blockSet) {
            return reject()
        }
        if (pegsSet && raw == pegs) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = MutulusMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < PEG_MIN || raw > PEG_MAX
        pegs = raw.coerceIn(PEG_MIN, PEG_MAX)
        pegsSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (looseOf()) {
            degraded = true
            stats = stats.copy(looseCount = stats.looseCount + 1)
        }
        lastMark = when {
            looseOf() -> MutulusMark.LOOSE
            clamped -> MutulusMark.CLAMPED
            else -> MutulusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): MutulusState {
        block = null
        pegs = 0
        blockSet = false
        pegsSet = false
        degraded = false
        reason = null
        stage = MutulusStage.Empty
        lastMark = MutulusMark.PLAIN
        return publish()
    }

    /** 承接度：块长/240×0.5 + 栓数/4×0.5，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun holdOf(): Float {
        if (!blockSet) {
            return 0f
        }
        val blockPart = (block ?: 0).toFloat() / BLOCK_DENOM * WEIGHT_BLOCK
        val pegPart = pegs.toFloat() / PEG_DENOM * WEIGHT_PEGS
        val raw = minOf(1f, blockPart + pegPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 松动：栓数已设且严格小于 2（判据④）。 */
    private fun looseOf(): Boolean = pegsSet && pegs < LOOSE_BELOW

    private fun refreshStage() {
        if (stage == MutulusStage.Failed) {
            return
        }
        stage = when {
            !blockSet -> MutulusStage.Empty
            degraded -> MutulusStage.Degraded
            else -> MutulusStage.Ready
        }
    }

    private fun reject(): MutulusState {
        lastMark = MutulusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = MutulusStage.Failed
        lastMark = MutulusMark.INVALID
    }

    private fun publish(): MutulusState {
        val spec = MutulusSpec(blockMm = block ?: 0, pegs = pegs)
        state = MutulusState(spec = spec, hold = holdOf(), loose = looseOf())
        return state
    }
}
