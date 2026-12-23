package io.legado.app.core.host.shelfannex

import io.legado.app.core.host.shelfannex.AnnexSpec
import io.legado.app.core.host.shelfannex.AnnexState
import io.legado.app.core.host.shelfannex.ShelfannexEvent
import io.legado.app.core.host.shelfannex.ShelfannexMark
import io.legado.app.core.host.shelfannex.ShelfannexStage
import io.legado.app.core.host.shelfannex.ShelfannexStats
import kotlin.math.min

/**
 * 副册侧栏状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，宽度钳制 / 自动折叠 /
 * 折叠归零规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① annexCount ≤ 0 侧栏不可用，ToggleCollapse 被拒计 rejected。
 * - ② mainWidthDp 钳到 [240, 840]，越界计 clamped。
 * - ③ expandRatio = min(0.42, annexCount×0.06×mainWidth/480)，钳到 [0, 0.42]。
 * - ④ mainWidthDp < 300 自动 collapsed=true，计 autoCollapsed。
 * - ⑤ 折叠态 expandRatio 恒 0，计 collapsedZero。
 * - ⑥ 四态 Ready / Degraded（clamped / autoCollapsed）/ Empty（无副册）/ Failed。
 */
class ShelfannexHost {

    private companion object {
        /** 主列宽度下限（dp，判据②）。 */
        const val WIDTH_MIN = 240f

        /** 主列宽度上限（dp，判据②）。 */
        const val WIDTH_MAX = 840f

        /** 自动折叠宽度阈值（dp，判据④）。 */
        const val AUTO_COLLAPSE_WIDTH = 300f

        /** 宽度折算基准（dp，判据③）。 */
        const val WIDTH_BASE = 480f

        /** 每个副册贡献的展开度系数（判据③）。 */
        const val RATIO_PER_ANNEX = 0.06f

        /** 展开度上限（判据③）。 */
        const val MAX_RATIO = 0.42f
    }

    /** 当前副册快照（不可变，外部只读）。 */
    var state: AnnexState = AnnexState(
        spec = AnnexSpec(annexCount = 0, mainWidthDp = 0f),
        expandRatio = 0f,
        collapsed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfannexStage = ShelfannexStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfannexMark = ShelfannexMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfannexStats = ShelfannexStats.Empty
        private set

    /** 副册数量是否已就绪；未就绪落 Empty（判据⑥）。 */
    private var countSet: Boolean = false

    /** 当前副册数量。 */
    private var annexCount: Int = 0

    /** 主列宽度是否已设置；未设置按基准宽度折算。 */
    private var widthSet: Boolean = false

    /** 当前主列宽度（dp，钳制后）。 */
    private var mainWidthDp: Float = 0f

    /** 当前折叠态。 */
    private var collapsed: Boolean = false

    /** 降级置位：发生过 clamped / autoCollapsed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfannexEvent): AnnexState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfannexEvent.DataReady -> onDataReady(event.count)
            is ShelfannexEvent.SetMainWidth -> onSetMainWidth(event.w)
            ShelfannexEvent.ToggleCollapse -> onToggleCollapse()
            ShelfannexEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(count: Int): AnnexState {
        if (stage == ShelfannexStage.Failed) {
            return reject()
        }
        countSet = true
        annexCount = count
        val auto = applyAutoCollapse()
        var mark = ShelfannexMark.PLAIN
        if (auto != null) {
            mark = auto
        }
        if (collapsed) {
            stats = stats.copy(collapsedZeroCount = stats.collapsedZeroCount + 1)
            if (mark == ShelfannexMark.PLAIN) {
                mark = ShelfannexMark.FOLDED
            }
        }
        lastMark = mark
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMainWidth(w: Float): AnnexState {
        if (stage == ShelfannexStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            return reject()
        }

        val clamped = w < WIDTH_MIN || w > WIDTH_MAX
        mainWidthDp = w.coerceIn(WIDTH_MIN, WIDTH_MAX)
        widthSet = true
        var mark = ShelfannexMark.PLAIN
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            mark = ShelfannexMark.CLAMPED
        }
        val auto = applyAutoCollapse()
        // 同帧钳制与自动折叠并存时钳制标记优先；自动折叠的置位与计数仍由闸口收口。
        if (auto != null && mark != ShelfannexMark.CLAMPED) {
            mark = auto
        }
        if (collapsed) {
            stats = stats.copy(collapsedZeroCount = stats.collapsedZeroCount + 1)
            if (mark == ShelfannexMark.PLAIN) {
                mark = ShelfannexMark.FOLDED
            }
        }
        lastMark = mark
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onToggleCollapse(): AnnexState {
        if (stage == ShelfannexStage.Failed) {
            return reject()
        }
        if (annexCount <= 0) {
            return reject()
        }

        collapsed = !collapsed
        if (collapsed) {
            stats = stats.copy(collapsedZeroCount = stats.collapsedZeroCount + 1)
            lastMark = ShelfannexMark.FOLDED
        } else {
            lastMark = ShelfannexMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 宽度低于自动折叠阈值时强制折叠；仅在本次动作由展开转入折叠时记一次 autoCollapsed。 */
    private fun applyAutoCollapse(): ShelfannexMark? {
        if (effectiveWidth() < AUTO_COLLAPSE_WIDTH && !collapsed) {
            collapsed = true
            degraded = true
            stats = stats.copy(autoCollapsedCount = stats.autoCollapsedCount + 1)
            return ShelfannexMark.AUTO_COLLAPSED
        }
        return null
    }

    private fun onReset(): AnnexState {
        countSet = false
        annexCount = 0
        widthSet = false
        mainWidthDp = 0f
        collapsed = false
        degraded = false
        stage = ShelfannexStage.Empty
        reason = null
        lastMark = ShelfannexMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfannexStage.Failed) {
            return
        }
        stage = when {
            !countSet || annexCount <= 0 -> ShelfannexStage.Empty
            degraded -> ShelfannexStage.Degraded
            else -> ShelfannexStage.Ready
        }
    }

    private fun reject(): AnnexState {
        lastMark = ShelfannexMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun effectiveWidth(): Float = if (widthSet) mainWidthDp else WIDTH_BASE

    private fun publish(): AnnexState {
        state = AnnexState(
            spec = AnnexSpec(annexCount = annexCount, mainWidthDp = mainWidthDp),
            expandRatio = computeRatio(),
            collapsed = collapsed,
        )
        return state
    }

    /** 展开度 = min(0.42, 副册数×0.06×宽度/480)，折叠态恒 0（判据③⑤）。 */
    private fun computeRatio(): Float {
        if (collapsed) {
            return 0f
        }
        val raw = annexCount.toFloat() * RATIO_PER_ANNEX * effectiveWidth() / WIDTH_BASE
        return min(MAX_RATIO, raw.coerceIn(0f, MAX_RATIO))
    }
}
