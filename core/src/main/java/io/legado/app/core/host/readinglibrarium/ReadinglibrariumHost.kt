package io.legado.app.core.host.readinglibrarium

import io.legado.app.core.host.readinglibrarium.CUBBY_MAX
import io.legado.app.core.host.readinglibrarium.CUBBY_MIN
import io.legado.app.core.host.readinglibrarium.DRY_MAX
import io.legado.app.core.host.readinglibrarium.DRY_MIN
import io.legado.app.core.host.readinglibrarium.LibrariumEvent
import io.legado.app.core.host.readinglibrarium.LibrariumMark
import io.legado.app.core.host.readinglibrarium.LibrariumSpec
import io.legado.app.core.host.readinglibrarium.LibrariumStage
import io.legado.app.core.host.readinglibrarium.LibrariumState
import io.legado.app.core.host.readinglibrarium.LibrariumStats
import io.legado.app.core.host.readinglibrarium.MOULDER_ROUND

/**
 * 书橱间迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，橱格 / 防潮轮次钳制与保全度、霉变判定收口在本类，
 * 接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - 橱格数钳到 [CUBBY_MIN, CUBBY_MAX]，越界计 clamped（判据①）；
 * - 防潮轮次钳到 [DRY_MIN, DRY_MAX]，越界计 clamped（判据②）；
 * - 保全度按公式推导并钳到 [0,1]（判据③）；
 * - 防潮轮次小于 [MOULDER_ROUND] 判霉变并计 mouldering（判据④）；
 * - 同橱格数+防潮轮次重复设定计 idempotent（判据⑤）；
 * - 四态迁移；有历史 clamped 或当前霉变即 Degraded（判据⑥）。
 *
 * 边界兜底：本包事件集不含失败支路，Failed 仅作为枚举位保留；
 * 本迁移器不读文件系统、网络与系统时钟。
 */
class LibrariumHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: LibrariumState = LibrariumState.Empty
        private set

    /** 当前阶段（四态之一）。 */
    var stage: LibrariumStage = LibrariumStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LibrariumMark = LibrariumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LibrariumStats = LibrariumStats.Empty
        private set

    private var cubbies: Int? = null
    private var dry: Int? = null

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: LibrariumEvent): LibrariumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = LibrariumMark.PLAIN
        return when (event) {
            is LibrariumEvent.SetCubbies -> onSetCubbies(event.cubbies)
            is LibrariumEvent.SetDry -> onSetDry(event.rounds)
            LibrariumEvent.Reset -> onReset()
        }
    }

    private fun onSetCubbies(raw: Int): LibrariumState {
        val clamped = raw.coerceIn(CUBBY_MIN, CUBBY_MAX)
        val clampedHit = raw != clamped
        val previous = cubbies
        if (previous != null && previous == clamped) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = LibrariumMark.IDEMPOTENT
        }
        if (clampedHit) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = LibrariumMark.CLAMPED
        }
        cubbies = clamped
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    private fun onSetDry(raw: Int): LibrariumState {
        val clamped = raw.coerceIn(DRY_MIN, DRY_MAX)
        val clampedHit = raw != clamped
        val previous = dry
        if (previous != null && previous == clamped) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = LibrariumMark.IDEMPOTENT
        }
        if (clampedHit) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = LibrariumMark.CLAMPED
        }
        val mouldering = clamped < MOULDER_ROUND
        if (mouldering) {
            stats = stats.copy(moulderingCount = stats.moulderingCount + 1)
            lastMark = LibrariumMark.MOULDERING
        }
        dry = clamped
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    private fun onReset(): LibrariumState {
        cubbies = null
        dry = null
        stage = LibrariumStage.Empty
        return snapshot()
    }

    /** 保全度唯一推导处：橱格数贡献 0.35 权重、防潮轮次贡献 0.65 权重。 */
    private fun derivePreservation(cubbies: Int, dry: Int): Float {
        val raw = cubbies / CUBBY_MAX.toFloat() * 0.35f + dry / DRY_MAX.toFloat() * 0.65f
        return minOf(1f, raw).coerceIn(0f, 1f)
    }

    private fun deriveStage(): LibrariumStage {
        if (cubbies == null && dry == null) {
            return LibrariumStage.Empty
        }
        val mouldering = (dry ?: DRY_MIN) < MOULDER_ROUND
        if (stats.clampedCount > 0 || mouldering) {
            return LibrariumStage.Degraded
        }
        return LibrariumStage.Ready
    }

    private fun snapshot(): LibrariumState {
        // 空态派生量回零基线：两维均未设时不按钳制下限默认值重算保全度（Q4）。
        val known = cubbies != null || dry != null
        val curCubbies = cubbies ?: CUBBY_MIN
        val curDry = dry ?: DRY_MIN
        val preservation = if (known) derivePreservation(curCubbies, curDry) else 0f
        val mouldering = known && curDry < MOULDER_ROUND
        state = LibrariumState(
            spec = LibrariumSpec(cubbyCount = curCubbies, dryRounds = curDry),
            preservation = preservation,
            mouldering = mouldering,
            stage = stage,
        )
        return state
    }
}
