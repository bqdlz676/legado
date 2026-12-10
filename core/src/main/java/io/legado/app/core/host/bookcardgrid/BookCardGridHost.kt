package io.legado.app.core.host.bookcardgrid

import io.legado.app.core.host.bookcardgrid.BookCardGridStats
import io.legado.app.core.host.bookcardgrid.CardItem
import io.legado.app.core.host.bookcardgrid.CardSize
import io.legado.app.core.host.bookcardgrid.GridEvent
import io.legado.app.core.host.bookcardgrid.GridMark
import io.legado.app.core.host.bookcardgrid.GridStage
import io.legado.app.core.host.bookcardgrid.GridState
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * 书架卡片网格状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：spanCount 按宽度与档位推导（COMPACT 4 / NORMAL 3 / LARGE 2 列 @360dp），
 *   等比缩放取整，最少 2 列，计 derived；
 * - 判据②：readPercent 钳到 [0,100]，越界计 clamped；
 * - 判据③：标题空 / 作者空走兜底文案「未知书名」/「佚名」，计 fallback；
 * - 判据④：layoutRows = ceil(items / spanCount)；
 * - 判据⑤：空表进 Empty；DataMissing 保留已有项进 Failed；
 * - 判据⑥：Ready / Degraded(有兜底或钳制) / Empty / Failed。
 */
class BookCardGridHost {

    /** 基准宽度（dp）：列数在该宽度下取基准列数。 */
    private val refWidthDp: Int = 360

    /** 标题兜底文案。 */
    private val fallbackTitle: String = "未知书名"

    /** 作者兜底文案。 */
    private val fallbackAuthor: String = "佚名"

    /** 当前网格快照（不可变，外部只读）。 */
    var state: GridState = GridState(
        items = emptyList(),
        size = CardSize.NORMAL,
        spanCount = 3,
        layoutRows = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: GridStage = GridStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GridMark = GridMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BookCardGridStats = BookCardGridStats.Empty
        private set

    /** 最近一次上报宽度（dp）。 */
    private var widthDp: Int = refWidthDp

    /** 事件入口：每条事件先计入总数，再按封闭集合分发；统一收口分派，外部不直接改内部状态，迁移口径只此一处。 */
    fun dispatch(event: GridEvent): GridState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GridEvent.DataReady -> onDataReady(event.items)
            is GridEvent.DataMissing -> onDataMissing(event.reason)
            is GridEvent.SetSize -> onSetSize(event.size)
            is GridEvent.Resize -> onResize(event.widthDp)
            GridEvent.Reset -> onReset()
        }
    }

    /** 判据⑤：空表进 Empty；非空归一化进度与兜底后推导列数行数。 */
    private fun onDataReady(items: List<CardItem>): GridState {
        if (items.isEmpty()) {
            state = state.copy(items = emptyList(), layoutRows = 0)
            lastMark = GridMark.PLAIN
            lastHint = "empty"
            refreshStage()
            return state
        }
        var clamped = 0
        var fallback = 0
        val normalized = items.map { item ->
            val percent = item.readPercent.coerceIn(0, 100)
            if (percent != item.readPercent) clamped++
            if (item.title.isNullOrBlank() || item.author.isNullOrBlank()) fallback++
            item.copy(readPercent = percent)
        }
        if (clamped > 0) stats = stats.copy(clampedCount = stats.clampedCount + clamped)
        if (fallback > 0) stats = stats.copy(fallbackCount = stats.fallbackCount + fallback)

        val span = deriveSpan(state.size, widthDp)
        val rows = rowsOf(normalized.size, span)
        stats = stats.copy(derivedCount = stats.derivedCount + 1)
        state = state.copy(items = normalized, spanCount = span, layoutRows = rows)
        lastMark = when {
            fallback > 0 -> GridMark.FALLBACK
            clamped > 0 -> GridMark.CLAMPED
            else -> GridMark.DERIVED
        }
        lastHint = "data-ready"
        refreshStage()
        return state
    }

    /** 判据⑤：数据缺失保留已有项，落 Failed，不清空列表。 */
    private fun onDataMissing(reason: String): GridState {
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        stage = GridStage.Failed
        this.reason = reason
        lastMark = GridMark.FAILED
        lastHint = "data-missing"
        return state
    }

    /** 判据①：切换档位，重排列数与行数。 */
    private fun onSetSize(size: CardSize): GridState {
        val span = deriveSpan(size, widthDp)
        val rows = rowsOf(state.items.size, span)
        stats = stats.copy(derivedCount = stats.derivedCount + 1)
        state = state.copy(size = size, spanCount = span, layoutRows = rows)
        lastMark = GridMark.DERIVED
        lastHint = "set-size"
        refreshStage()
        return state
    }

    /** 判据①：宽度等比重算列数；宽度 ≤0 拒收并保留旧列数。 */
    private fun onResize(widthDp: Int): GridState {
        if (widthDp <= 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = GridMark.REJECTED
            lastHint = "bad-width"
            refreshStage()
            return state
        }
        this.widthDp = widthDp
        val span = deriveSpan(state.size, widthDp)
        val rows = rowsOf(state.items.size, span)
        stats = stats.copy(derivedCount = stats.derivedCount + 1)
        state = state.copy(spanCount = span, layoutRows = rows)
        lastMark = GridMark.DERIVED
        lastHint = "resize"
        refreshStage()
        return state
    }

    /** 复位到初始快照；累计统计不清零。 */
    private fun onReset(): GridState {
        widthDp = refWidthDp
        state = GridState(emptyList(), CardSize.NORMAL, spanCount = 3, layoutRows = 0)
        stage = GridStage.Empty
        reason = null
        lastMark = GridMark.PLAIN
        lastHint = null
        return state
    }

    /** 展示侧解析标题：空值走兜底。 */
    fun displayTitle(item: CardItem): String =
        if (item.title.isNullOrBlank()) fallbackTitle else item.title

    /** 展示侧解析作者：空值走兜底。 */
    fun displayAuthor(item: CardItem): String =
        if (item.author.isNullOrBlank()) fallbackAuthor else item.author

    /** 判据①：基准列数按档位，宽度等比缩放取整，最少 2 列。 */
    private fun deriveSpan(size: CardSize, widthDp: Int): Int {
        val base = when (size) {
            CardSize.COMPACT -> 4
            CardSize.NORMAL -> 3
            CardSize.LARGE -> 2
        }
        val scaled = (base * widthDp / refWidthDp.toDouble()).roundToInt()
        return scaled.coerceAtLeast(2)
    }

    /** 判据④：行数 = ceil(条目数 / 列数)。 */
    private fun rowsOf(count: Int, span: Int): Int =
        ceil(count.toDouble() / span).toInt()

    /** 按口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == GridStage.Failed) return
        stage = when {
            state.items.isEmpty() -> GridStage.Empty
            stats.clampedCount > 0 || stats.fallbackCount > 0 -> GridStage.Degraded
            else -> GridStage.Ready
        }
    }
}
