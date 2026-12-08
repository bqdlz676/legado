package io.legado.app.core.host.bookcovermosaic

import io.legado.app.core.host.bookcovermosaic.BookCoverMosaicStats
import io.legado.app.core.host.bookcovermosaic.CoverCell
import io.legado.app.core.host.bookcovermosaic.MosaicEvent
import io.legado.app.core.host.bookcovermosaic.MosaicMark
import io.legado.app.core.host.bookcovermosaic.MosaicStage
import io.legado.app.core.host.bookcovermosaic.MosaicState

/**
 * 封面马赛克状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单 §2 判据）：
 * - 列数只接受 2..6，其余回落默认 [DEFAULT_COLUMNS] 并记 invalid；
 * - 间距钳到 [MIN_GAP_DP, MAX_GAP_DP]，越界记 clamped；
 * - 格子 weight 非有限（NaN/Inf）或 ≤0 归一为 1.0 并记 invalid；缺封面格子保留占位，不塌陷；
 * - 输出稳定排序：weight 降序，同 weight 按 id 字典序；
 * - 三态 Ready / Degraded(有 invalid/clamped/placeholder) / Empty / Failed。
 */
class BookCoverMosaicHost {

    /** 当前马赛克快照（不可变，外部只读）。 */
    var state: MosaicState = MosaicState(emptyList(), DEFAULT_COLUMNS, DEFAULT_GAP_DP)
        private set

    /** 宿主显式三态。 */
    var stage: MosaicStage = MosaicStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MosaicMark = MosaicMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BookCoverMosaicStats = BookCoverMosaicStats.Empty
        private set

    /** 是否曾出现非法 / 钳制 / 占位：Degraded 靠这个标志判，不能看当前快照长度。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入总数，再按封闭集合分发；统一收口分派，外部不直接改内部状态，归一与排序口径只此一处。 */
    fun dispatch(event: MosaicEvent): MosaicState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is MosaicEvent.DataReady -> onDataReady(event.cells)
            is MosaicEvent.DataMissing -> onDataMissing(event.reason)
            is MosaicEvent.SetColumns -> onSetColumns(event.n)
            is MosaicEvent.SetGap -> onSetGap(event.g)
            MosaicEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(cells: List<CoverCell>): MosaicState {
        var invalid = 0
        var placeholder = 0
        val normalized = cells.map { raw ->
            // 非有限（NaN/Inf）与非正权重一并归一：NaN 参与大小比较恒为 false，只判 <=0 会穿透进排序。
            val fixedWeight = if (!raw.weight.isFinite() || raw.weight <= 0f) {
                invalid += 1
                1.0f
            } else {
                raw.weight
            }
            val missing = raw.coverPath == null || raw.coverPath.isBlank()
            if (missing) {
                placeholder += 1
            }
            raw.copy(weight = fixedWeight)
        }
        val sorted = normalized.sortedWith(
            compareByDescending<CoverCell> { it.weight }.thenBy { it.id }
        )
        state = state.copy(cells = sorted)
        if (invalid > 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + invalid)
        }
        if (placeholder > 0) {
            stats = stats.copy(placeholderCount = stats.placeholderCount + placeholder)
        }
        if (invalid > 0 || placeholder > 0) {
            degraded = true
        }
        lastMark = when {
            invalid > 0 -> MosaicMark.INVALID
            placeholder > 0 -> MosaicMark.PLACEHOLDER
            else -> MosaicMark.PLAIN
        }
        lastHint = null
        stats = stats.copy(successCount = stats.successCount + 1)
        recomputeStage()
        return state
    }

    private fun onDataMissing(reason: String): MosaicState {
        state = state.copy(cells = emptyList())
        stage = MosaicStage.Failed
        lastMark = MosaicMark.FAILED
        lastHint = reason
        recomputeStage()
        return state
    }

    private fun onSetColumns(n: Int): MosaicState {
        val valid = n in MIN_COLUMNS..MAX_COLUMNS
        val effective = if (valid) n else DEFAULT_COLUMNS
        state = state.copy(columns = effective)
        if (!valid) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            degraded = true
            lastMark = MosaicMark.INVALID
            lastHint = "COLUMNS"
        } else {
            lastMark = MosaicMark.PLAIN
            lastHint = null
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        recomputeStage()
        return state
    }

    private fun onSetGap(g: Float): MosaicState {
        val outOfRange = g < MIN_GAP_DP || g > MAX_GAP_DP
        val effective = if (outOfRange) {
            if (g < MIN_GAP_DP) MIN_GAP_DP else MAX_GAP_DP
        } else {
            g
        }
        state = state.copy(gapDp = effective)
        if (outOfRange) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            degraded = true
            lastMark = MosaicMark.CLAMPED
            lastHint = "GAP"
        } else {
            lastMark = MosaicMark.PLAIN
            lastHint = null
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        recomputeStage()
        return state
    }

    private fun onReset(): MosaicState {
        state = MosaicState(emptyList(), DEFAULT_COLUMNS, DEFAULT_GAP_DP)
        stage = MosaicStage.Empty
        lastMark = MosaicMark.PLAIN
        lastHint = null
        return state
    }

    private fun recomputeStage() {
        // Failed 只由 onDataMissing 直接落定；后续 DataReady / Reset 可恢复到普通三态。
        stage = when {
            state.cells.isEmpty() -> MosaicStage.Empty
            degraded -> MosaicStage.Degraded
            else -> MosaicStage.Ready
        }
    }

    companion object {
        /** 合法列数下限。 */
        const val MIN_COLUMNS: Int = 2

        /** 合法列数上限。 */
        const val MAX_COLUMNS: Int = 6

        /** 非法列数回落默认值。 */
        const val DEFAULT_COLUMNS: Int = 3

        /** 间距下限（dp）。 */
        const val MIN_GAP_DP: Float = 0f

        /** 间距上限（dp）。 */
        const val MAX_GAP_DP: Float = 16f

        /** 初始默认间距（dp）。 */
        const val DEFAULT_GAP_DP: Float = 8f
    }
}
