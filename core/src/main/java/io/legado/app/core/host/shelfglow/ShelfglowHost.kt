package io.legado.app.core.host.shelfglow

import io.legado.app.core.host.shelfglow.GlowSpot
import io.legado.app.core.host.shelfglow.ShelfglowEvent
import io.legado.app.core.host.shelfglow.ShelfglowMark
import io.legado.app.core.host.shelfglow.ShelfglowStage
import io.legado.app.core.host.shelfglow.ShelfglowState
import io.legado.app.core.host.shelfglow.ShelfglowStats

/**
 * 书架柔光状态机迁移器（纯 JVM，可单测；为什么这样做：光斑序列、选中位置与距离衰减 / 钳制
 * 规则收口在本类，视觉侧只发事件不就地改光斑强度，避免同一选中位在壳层各算一套；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 职责：接收 [ShelfglowEvent]，依据本包冻结的迁移规则产出下一个 [ShelfglowState] 与显式
 * [ShelfglowStage]。视觉侧不得就地改状态，只能发事件；本包不读系统时钟。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：count ≤0 不放光斑，计 rejected；
 * - 判据②：radius 恒 1.0，intensity 按到选中态距离衰减；
 * - 判据③：intensity 钳到 [0, 0.5]，越界计 clamped；
 * - 判据④：Select 越界被拒，计 rejected；
 * - 判据⑤：选中索引变化时所有 intensity 重算，计 reflowed；
 * - 判据⑥：Ready 常规；Degraded 有 clamped / reflowed；Empty 无书；Failed 保留位。
 *
 * 空态口径（D3/T2-a）：Empty 只由「尚无被接受落定事件」的显式交互标志判定，
 * 不用光斑列表为空隐式判空；已交互后出现的 Degraded 不得被空态门控压回 Empty；
 * Reset 清交互标志与降级锁存。
 */
class ShelfglowHost {

    /** 当前柔光快照（不可变，外部只读）。 */
    var state: ShelfglowState = ShelfglowState(spots = emptyList(), selectedIndex = -1)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfglowStage = ShelfglowStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfglowMark = ShelfglowMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfglowStats = ShelfglowStats.Empty
        private set

    /** 是否已有被接受落定的事件；Empty 口径用交互标志，而非光斑计数 == 0。 */
    private var interacted: Boolean = false

    /** 是否出现过 clamped / reflowed；一旦出现持续保持 Degraded，Reset 才清。 */
    private var degradedSeen: Boolean = false

    /** 事件入口；事件总数无条件累计。 */
    fun dispatch(event: ShelfglowEvent): ShelfglowState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfglowEvent.DataReady -> onDataReady(event.count)
            is ShelfglowEvent.Select -> onSelect(event.index)
            is ShelfglowEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(count: Int): ShelfglowState {
        // 判据①：count 非正不放光斑。
        if (count <= 0) {
            state = ShelfglowState(spots = emptyList(), selectedIndex = -1)
            lastMark = ShelfglowMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }
        // 新书目仍含当前选中则保留，否则回落首条。
        val selected = if (state.selectedIndex in 0 until count) state.selectedIndex else 0
        val spots = buildSpots(count, selected)
        state = ShelfglowState(spots = spots, selectedIndex = selected)
        interacted = true
        lastMark = ShelfglowMark.PLAIN
        refreshStage()
        return state
    }

    private fun onSelect(index: Int): ShelfglowState {
        // 判据④：空书架或下标越界一律驳回。
        if (state.spots.isEmpty() || index < 0 || index >= state.spots.size) {
            lastMark = ShelfglowMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }
        // 选中未变：幂等，不触发重算。
        if (index == state.selectedIndex) {
            interacted = true
            lastMark = ShelfglowMark.PLAIN
            refreshStage()
            return state
        }
        // 判据⑤：选中变化，全部光斑强度按新选中重算。
        val spots = buildSpots(state.spots.size, index)
        state = ShelfglowState(spots = spots, selectedIndex = index)
        interacted = true
        lastMark = ShelfglowMark.REFLOWED
        degradedSeen = true
        stats = stats.copy(reflowedCount = stats.reflowedCount + 1)
        refreshStage()
        return state
    }

    private fun onReset(): ShelfglowState {
        state = ShelfglowState(spots = emptyList(), selectedIndex = -1)
        interacted = false
        degradedSeen = false
        lastMark = ShelfglowMark.PLAIN
        refreshStage()
        return state
    }

    /** 按书序下标与选中位生成光斑；半径统一，强度随距离反比衰减后防御性钳制。 */
    private fun buildSpots(count: Int, selected: Int): List<GlowSpot> {
        return (0 until count).map { index ->
            val distance = if (index >= selected) index - selected else selected - index
            val rawIntensity = MAX_INTENSITY / (1f + distance.toFloat())
            val intensity = rawIntensity.coerceIn(INTENSITY_MIN, MAX_INTENSITY)
            GlowSpot(index = index, radius = RADIUS, intensity = intensity)
        }
    }

    /** 按交互标志与降级标记落四态；统计累计值不在复位时清零。 */
    private fun refreshStage() {
        stage = when {
            !interacted -> ShelfglowStage.Empty
            degradedSeen -> ShelfglowStage.Degraded
            else -> ShelfglowStage.Ready
        }
    }

    companion object {
        /** 判据②：统一柔光半径。 */
        const val RADIUS: Float = 1.0f

        /** 判据③：强度合法区间。 */
        const val INTENSITY_MIN: Float = 0f
        const val MAX_INTENSITY: Float = 0.5f
    }
}
