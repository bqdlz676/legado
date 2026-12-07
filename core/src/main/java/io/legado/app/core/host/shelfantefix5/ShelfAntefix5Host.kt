package io.legado.app.core.host.shelfantefix5

import io.legado.app.core.host.shelfantefix5.Shelfantefix5Event
import io.legado.app.core.host.shelfantefix5.Shelfantefix5Mark
import io.legado.app.core.host.shelfantefix5.Shelfantefix5Stage
import io.legado.app.core.host.shelfantefix5.ShelfAntefix5Stats
import io.legado.app.core.host.shelfantefix5.Antefix5Spec
import io.legado.app.core.host.shelfantefix5.Antefix5State

/**
 * 瓦檐饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，叶片 / 棕叶宽钳制与
 * 发脆判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① leaves 钳到 [3, 14]，越界计 clamped。
 * - ② palmetteMm 钳到 [40, 220]，越界计 clamped。
 * - ③ ornament = 叶片/14×0.5 + 棕叶宽/220×0.5，取 min(1) 后钳到 [0,1]。
 * - ④ palmetteMm < 70 毫米时 brittle=true，计 brittle；70 毫米不判。
 * - ⑤ 同叶片 / 棕叶宽重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 棕叶宽在叶片未设时被拒，计 rejected；四态 Ready / Degraded / Empty / Failed。
 */
class ShelfAntefix5Host {

    private companion object {
        /** 叶片数下限（判据①）。 */
        const val LEAVES_MIN = 3

        /** 叶片数上限（判据①）。 */
        const val LEAVES_MAX = 14

        /** 棕叶宽下限（判据②）。 */
        const val PALMETTE_MIN = 40

        /** 棕叶宽上限（判据②）。 */
        const val PALMETTE_MAX = 220

        /** 发脆阈值：棕叶宽严格小于此值判 brittle（判据④）。 */
        const val BRITTLE_BELOW = 70

        /** 叶片折合装饰度权重（判据③）。 */
        const val WEIGHT_LEAVES = 0.5f

        /** 棕叶宽折合装饰度权重（判据③）。 */
        const val WEIGHT_PALMETTE = 0.5f
    }

    /** 当前檐饰快照（不可变，外部只读）；未设叶片时规格为零值。 */
    var state: Antefix5State = Antefix5State(
        spec = Antefix5Spec(leaves = 0, palmetteMm = 0),
        ornament = 0f,
        brittle = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfantefix5Stage = Shelfantefix5Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfantefix5Mark = Shelfantefix5Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfAntefix5Stats = ShelfAntefix5Stats.Empty
        private set

    /** 当前叶片数；null 表示未设叶片（Empty）。 */
    private var leaves: Int? = null

    /** 当前棕叶饰宽（毫米，判据②）。 */
    private var palmette: Int = 0

    /** 是否已设过叶片；未设落 Empty（判据⑥）。 */
    private var leavesSet: Boolean = false

    /** 棕叶宽是否已设过；用于区分首次下发、同值幂等与默认误判。 */
    private var palmetteSet: Boolean = false

    /** 降级置位：发生过 clamped / brittle 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfantefix5Event): Antefix5State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfantefix5Event.SetLeaves -> onSetLeaves(event.n)
            is Shelfantefix5Event.SetPalmette -> onSetPalmette(event.mm)
            is Shelfantefix5Event.Reset -> onReset()
        }
    }

    private fun onSetLeaves(raw: Int): Antefix5State {
        if (stage == Shelfantefix5Stage.Failed) {
            return reject()
        }
        val stored = leaves
        if (leavesSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfantefix5Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < LEAVES_MIN || raw > LEAVES_MAX
        leaves = raw.coerceIn(LEAVES_MIN, LEAVES_MAX)
        leavesSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) Shelfantefix5Mark.CLAMPED else Shelfantefix5Mark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPalmette(raw: Int): Antefix5State {
        if (stage == Shelfantefix5Stage.Failed) {
            return reject()
        }
        if (!leavesSet) {
            return reject()
        }
        if (palmetteSet && raw == palmette) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfantefix5Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < PALMETTE_MIN || raw > PALMETTE_MAX
        palmette = raw.coerceIn(PALMETTE_MIN, PALMETTE_MAX)
        palmetteSet = true
        val brittle = palmette < BRITTLE_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (brittle) {
            degraded = true
            stats = stats.copy(brittleCount = stats.brittleCount + 1)
        }
        lastMark = when {
            brittle -> Shelfantefix5Mark.BRITTLE
            clamped -> Shelfantefix5Mark.CLAMPED
            else -> Shelfantefix5Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): Antefix5State {
        leaves = null
        palmette = 0
        leavesSet = false
        palmetteSet = false
        degraded = false
        reason = null
        stage = Shelfantefix5Stage.Empty
        lastMark = Shelfantefix5Mark.PLAIN
        return publish()
    }

    /** 装饰度：叶片/14×0.5 + 棕叶宽/220×0.5，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun ornamentOf(): Float {
        val leafPart = (leaves ?: 0) / LEAVES_MAX.toFloat() * WEIGHT_LEAVES
        val palmPart = palmette / PALMETTE_MAX.toFloat() * WEIGHT_PALMETTE
        val raw = minOf(1f, leafPart + palmPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 发脆：棕叶宽严格小于 70，且棕叶宽已成功设过（判据④；未设不按默认值误判）。 */
    private fun brittleOf(): Boolean = palmetteSet && palmette < BRITTLE_BELOW

    private fun refreshStage() {
        if (stage == Shelfantefix5Stage.Failed) {
            return
        }
        stage = when {
            !leavesSet -> Shelfantefix5Stage.Empty
            degraded -> Shelfantefix5Stage.Degraded
            else -> Shelfantefix5Stage.Ready
        }
    }

    private fun reject(): Antefix5State {
        lastMark = Shelfantefix5Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /** 落 Failed（本包入参为 Int，无有限性校验入口，方法为三包契约对称保留）。 */
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Shelfantefix5Stage.Failed
        lastMark = Shelfantefix5Mark.INVALID
    }

    private fun publish(): Antefix5State {
        val spec = Antefix5Spec(leaves = leaves ?: 0, palmetteMm = palmette)
        state = Antefix5State(spec = spec, ornament = ornamentOf(), brittle = brittleOf())
        return state
    }
}
