package io.legado.app.core.host.shelfpteroma

import io.legado.app.core.host.shelfpteroma.BAYS_MAX
import io.legado.app.core.host.shelfpteroma.BAYS_MIN
import io.legado.app.core.host.shelfpteroma.BULGE_THRESHOLD_MM
import io.legado.app.core.host.shelfpteroma.INSET_MAX_MM
import io.legado.app.core.host.shelfpteroma.INSET_MIN_MM
import io.legado.app.core.host.shelfpteroma.PteromaEvent
import io.legado.app.core.host.shelfpteroma.PteromaMark
import io.legado.app.core.host.shelfpteroma.PteromaSpec
import io.legado.app.core.host.shelfpteroma.PteromaStage
import io.legado.app.core.host.shelfpteroma.PteromaState
import io.legado.app.core.host.shelfpteroma.PteromaStats

/**
 * 翼墙迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，段数 / 内缩钳制、稳定度折算
 * 与鼓凸判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - 段数钳到 [BAYS_MIN, BAYS_MAX]，越界计 clamped（判据①）；
 * - 内缩量钳到 [INSET_MIN_MM, INSET_MAX_MM]，越界计 clamped（判据②）；
 * - 稳定度按公式推导并钳到 [0,1]（判据③）；
 * - 内缩量低于 [BULGE_THRESHOLD_MM] 判鼓凸并计 bulging（判据④）；
 * - 同段数+内缩量重复设定计 idempotent（判据⑤）；
 * - 四态迁移；有历史 clamped 或当前鼓凸即 Degraded（判据⑥）。
 *
 * 边界兜底：内缩量为非有限（NaN 或 ±∞）落 Failed 并拒收；Failed 后除 Reset 外常规事件一律拒收；
 * 本迁移器不读文件系统、网络与系统时钟。
 */
class PteromaHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: PteromaState = PteromaState.Empty
        private set

    /** 当前阶段（四态之一）。 */
    var stage: PteromaStage = PteromaStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PteromaMark = PteromaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PteromaStats = PteromaStats.Empty
        private set

    private var bays: Int? = null
    private var inset: Float? = null
    private var failed: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: PteromaEvent): PteromaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = PteromaMark.PLAIN
        if (failed && event !is PteromaEvent.Reset) {
            // Failed 后的常规事件只回置拒收标记，不再累加 rejectedCount（首次非法才落账）。
            lastMark = PteromaMark.REJECTED
            return snapshot()
        }
        return when (event) {
            is PteromaEvent.SetBays -> onSetBays(event.bays)
            is PteromaEvent.SetInset -> onSetInset(event.inset)
            PteromaEvent.Reset -> onReset()
        }
    }

    private fun onSetBays(raw: Int): PteromaState {
        val clamped = raw.coerceIn(BAYS_MIN, BAYS_MAX)
        val clampedHit = raw != clamped
        val previous = bays
        if (previous != null && previous == clamped) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = PteromaMark.IDEMPOTENT
        }
        if (clampedHit) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = PteromaMark.CLAMPED
        }
        bays = clamped
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    private fun onSetInset(raw: Float): PteromaState {
        if (!raw.isFinite()) {
            failed = true
            lastMark = PteromaMark.FAILED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stage = PteromaStage.Failed
            return snapshot()
        }
        val clamped = raw.coerceIn(INSET_MIN_MM, INSET_MAX_MM)
        val clampedHit = raw != clamped
        val previous = inset
        if (previous != null && previous == clamped) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = PteromaMark.IDEMPOTENT
        }
        if (clampedHit) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = PteromaMark.CLAMPED
        }
        val bulging = clamped < BULGE_THRESHOLD_MM
        if (bulging) {
            stats = stats.copy(bulgingCount = stats.bulgingCount + 1)
            lastMark = PteromaMark.BULGING
        }
        inset = clamped
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    private fun onReset(): PteromaState {
        bays = null
        inset = null
        failed = false
        stage = PteromaStage.Empty
        return snapshot()
    }

    /** 稳定度唯一推导处：段数贡献 0.5 权重、内缩贡献 0.5 权重。 */
    private fun deriveStability(bays: Int, inset: Float): Float {
        val raw = bays / BAYS_MAX.toFloat() * 0.5f + inset / INSET_MAX_MM * 0.5f
        return minOf(1f, raw).coerceIn(0f, 1f)
    }

    private fun deriveStage(): PteromaStage {
        if (failed) {
            return PteromaStage.Failed
        }
        if (bays == null && inset == null) {
            return PteromaStage.Empty
        }
        val bulging = (inset ?: INSET_MIN_MM) < BULGE_THRESHOLD_MM
        if (stats.clampedCount > 0 || bulging) {
            return PteromaStage.Degraded
        }
        return PteromaStage.Ready
    }

    private fun reject() {
        lastMark = PteromaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun snapshot(): PteromaState {
        val curBays = bays ?: BAYS_MIN
        val curInset = inset ?: INSET_MIN_MM
        val bulging = curInset < BULGE_THRESHOLD_MM
        // 未齐套（Empty）稳定度归零，不用下限占位值折算。
        val stability = if (bays == null && inset == null) 0f else deriveStability(curBays, curInset)
        state = PteromaState(
            spec = PteromaSpec(wingBays = curBays, panelInsetMm = curInset),
            stability = stability,
            bulging = bulging,
            stage = stage,
        )
        return state
    }
}
