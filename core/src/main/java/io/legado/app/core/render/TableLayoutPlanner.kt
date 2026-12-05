package io.legado.app.core.render

import kotlin.math.ceil
import kotlin.math.max

/**
 * 表格列宽分配规划器（纯函数、确定性；零 Android / ui 依赖）。
 *
 * 〔职责〕给定一组列模型（自然内容宽 + 是否可压缩）与可用格宽，输出 [TableLayoutState] 三态之一：
 * 已分配（列宽集 + 总占用宽 + 单元格换行数 + 超宽标志）、需横向滚动（兜底宽之和超可用宽并回报
 * 差额）、拒绝（可用宽非正 / 列数为 0 / 列数超上限 / 内容宽为负，带原因码）。本件不读字形度量、
 * 不切文本断点、不做分页；真实字形宽度由接线层度量端口回填。
 *
 * 〔判定顺序〕可用宽度闸 → 列数为空闸 → 列数上限闸 → 内容宽负值闸 → 兜底宽之和滚动闸 →
 * 自然总宽直排 / 超宽压缩分配 → 单元格换行数估算。任一非法维度落封闭 sealed 分支，不抛裸异常、
 * 不补默认列宽。
 *
 * 〔分配口径〕自然总宽容得下时各列按自然宽落位；超宽时不可压缩列先按自然宽预留，剩余预算在
 * 可压缩列间按「超出最小列宽的需求宽」权重分配，可压缩列不低于最小列宽；末列吸收舍入余量。
 *
 * 〔幂等口径〕纯函数：同一组 [TableColumn] 与同一配置重复规划，状态、字段与事件序列逐项相等；
 * 不依赖调用次序、不保留跨表可变状态、不依赖哈希序（列顺序固定为输入列序，链表按序遍历）。
 */
object TableLayoutPlanner {

    /**
     * 规划规格：最小列宽 / 列数上限 / 浮点容差集中一处注入，阈值边界见 [TableLayoutThresholds]。
     *
     * @property minColumnCells 单列可排最小格宽；可压缩列压到此宽即止。
     * @property maxColumns 列数上限；越界显式驳回。
     * @property epsilon 浮点比较容差，避免累计误差把「恰好塞下」误判为超宽。
     */
    data class PlanConfig(
        val minColumnCells: Int = TableLayoutThresholds.MIN_COLUMN_CELLS,
        val maxColumns: Int = TableLayoutThresholds.MAX_COLUMNS,
        val epsilon: Float = TableLayoutThresholds.SQUEEZE_EPSILON,
    ) {
        companion object {
            /** 默认规格：最小列宽两格、列数上限 20、容差 1e-6；接线层可按页面口径覆盖。 */
            val Default: PlanConfig = PlanConfig()
        }
    }

    /**
     * 规划结果：最终状态 + 按序记录的事件序列；事件供接线层追溯判定路径，不参与几何计算。
     *
     * @property state 三态互斥规划结果。
     * @property events 事件序列，末条恒为 [TableLayoutEvent.DecisionRecorded]。
     */
    data class PlanOutcome(
        val state: TableLayoutState,
        val events: List<TableLayoutEvent>,
    )

    /**
     * 规划便捷入口：只取最终状态；需要判定路径事件时走 [planWithEvents]。
     *
     * @param columns 列模型序列，顺序即落位列序。
     * @param availableCells 可用格宽；必须 > 0，否则拒绝。
     * @param config 规划规格，缺省走 [PlanConfig.Default]。
     * @return 三态互斥规划结果。
     */
    fun plan(
        columns: List<TableColumn>,
        availableCells: Float,
        config: PlanConfig = PlanConfig.Default,
    ): TableLayoutState = planWithEvents(columns, availableCells, config).state

    /**
     * 规划全量入口：返回状态与事件序列；纯函数，重复调用结果逐项相等。
     *
     * @param columns 列模型序列。
     * @param availableCells 可用格宽。
     * @param config 规划规格。
     */
    fun planWithEvents(
        columns: List<TableColumn>,
        availableCells: Float,
        config: PlanConfig = PlanConfig.Default,
    ): PlanOutcome {
        val events = mutableListOf<TableLayoutEvent>()
        events += TableLayoutEvent.ColumnsReceived(columns, availableCells)

        // 可用宽度闸：非正无格位可排，几何非法，不回退默认宽度。
        if (availableCells <= 0f) {
            val state = reject(
                events,
                "可用宽度为 $availableCells 格（非正）；须上层回传 > 0 的格宽",
                TableLayoutRejectReason.WIDTH_NOT_POSITIVE,
            )
            return PlanOutcome(state, events)
        }
        // 列数为空闸：连一列都没有，信号整体缺失。
        if (columns.isEmpty()) {
            val state = reject(
                events,
                "列数为 0；须上层先解析出表格列后再排",
                TableLayoutRejectReason.NO_COLUMNS,
            )
            return PlanOutcome(state, events)
        }
        // 列数上限闸：越界显式驳回，不在内核里静默裁列。
        if (columns.size > config.maxColumns) {
            val state = reject(
                events,
                "列数 ${columns.size} 超上限 ${config.maxColumns}；须上层拆表或放宽列数上限",
                TableLayoutRejectReason.COLUMN_LIMIT_EXCEEDED,
            )
            return PlanOutcome(state, events)
        }
        // 内容宽负值闸：自然宽 < 0 属测量口径非法，逐列定位首个负宽列。
        val negativeIndex = columns.indexOfFirst { it.contentWidthCells < 0f }
        if (negativeIndex >= 0) {
            val state = reject(
                events,
                "第 $negativeIndex 列内容宽 ${columns[negativeIndex].contentWidthCells} 格（负）；" +
                    "须上层回传非负内容宽",
                TableLayoutRejectReason.NEGATIVE_CONTENT_WIDTH,
            )
            return PlanOutcome(state, events)
        }
        events += TableLayoutEvent.ValidityChecked(true, null)

        val minCells = config.minColumnCells.toDouble()
        val fixedDemand = columns.filter { !it.compressible }
            .sumOf { it.contentWidthCells.toDouble() }
        val compressCount = columns.count { it.compressible }
        // 兜底宽之和：不可压缩列自然宽 + 可压缩列最小列宽；超可用宽即转横向滚动，差额如实回报。
        val lowerBound = fixedDemand + compressCount * minCells
        if (lowerBound > availableCells + config.epsilon) {
            val deficit = lowerBound - availableCells
            val state = TableLayoutState.NeedsHorizontalScroll(
                minimumTotalCells = lowerBound.toFloat(),
                availableCells = availableCells,
                deficitCells = deficit.toFloat(),
                reason = "兜底宽之和 ${"%.2f".format(lowerBound)} 格超可用 $availableCells 格，" +
                    "差额 ${"%.2f".format(deficit)} 格；须上层走横向滚动或折表，不得压到最小列宽以下",
            )
            events += TableLayoutEvent.ScrollRequired(
                minimumTotalCells = lowerBound.toFloat(),
                availableCells = availableCells,
                deficitCells = deficit.toFloat(),
            )
            events += TableLayoutEvent.DecisionRecorded(state)
            return PlanOutcome(state, events)
        }

        val naturalTotal = columns.sumOf { it.contentWidthCells.toDouble() }
        val overWidth = naturalTotal > availableCells + config.epsilon

        // 任一可压缩列自然宽低于最小列宽时，抬到下限可能挤占其余列；此时不按自然宽直排，
        // 改走压缩分配：可压缩列先落最小宽基线，余量按需求宽分摊，既保下限又不突破可用宽。
        val floorCells = config.minColumnCells.toFloat()
        // 零宽列是占位空列：不抬到最小列宽、不参与压缩分摊，保留 0 落位；
        // 仅自然宽为正但低于下限的可压缩列才需要抬档。
        val needsRaise = columns.any {
            it.compressible && it.contentWidthCells > config.epsilon &&
                it.contentWidthCells < floorCells - config.epsilon
        }
        val allocations = if (!overWidth && !needsRaise) {
            // 直排档：自然总宽容得下，且各列自然宽均不低于最小列宽，按自然宽落位。
            columns.mapIndexed { index, column ->
                ColumnAllocation(
                    columnIndex = index,
                    naturalCells = column.contentWidthCells,
                    allocatedCells = column.contentWidthCells,
                    compressed = false,
                )
            }
        } else {
            allocateCompressed(columns, availableCells, fixedDemand, minCells, config.epsilon)
        }
        allocations.forEach { events += TableLayoutEvent.ColumnAllocated(it) }

        // 单元格换行数：按落位列宽估算；空内容清单时按列自然宽出一条兜底换行结果。
        val wraps = mutableListOf<CellWrapResult>()
        allocations.forEach { allocation ->
            val column = columns[allocation.columnIndex]
            val contents = if (column.cellContentCells.isEmpty()) {
                listOf(column.contentWidthCells)
            } else {
                column.cellContentCells
            }
            contents.forEachIndexed { cellIndex, contentCells ->
                val wrap = CellWrapResult(
                    columnIndex = allocation.columnIndex,
                    cellIndex = cellIndex,
                    contentCells = contentCells,
                    lineCount = wrapLines(contentCells, allocation.allocatedCells),
                )
                wraps += wrap
                events += TableLayoutEvent.WrapComputed(wrap)
            }
        }

        val totalOccupied = allocations.sumOf { it.allocatedCells.toDouble() }.toFloat()
        val state = TableLayoutState.Allocated(
            allocations = allocations,
            totalOccupiedCells = totalOccupied,
            wraps = wraps,
            overWidth = overWidth,
        )
        events += TableLayoutEvent.DecisionRecorded(state)
        return PlanOutcome(state, events)
    }

    /**
     * 超宽压缩分配：不可压缩列按自然宽预留；可压缩列先扣最小宽基线，剩余额外预算按「超出最小宽的
     * 需求宽」权重分配，可压缩列不低于最小列宽；末列吸收舍入余量，保证总占用宽等于可用宽。
     */
    private fun allocateCompressed(
        columns: List<TableColumn>,
        availableCells: Float,
        fixedDemand: Double,
        minCells: Double,
        epsilon: Float,
    ): List<ColumnAllocation> {
        val free = availableCells - fixedDemand
        // 零宽占位列不进压缩分摊：基线 / 余量都不计它，落位宽保持 0。
        val compressIndices = columns.indices.filter {
            columns[it].compressible && columns[it].contentWidthCells > config.epsilon
        }
        val baseline = compressIndices.size * minCells
        val extraBudget = free - baseline
        val extraDemand = compressIndices.associateWith { index ->
            max(0.0, columns[index].contentWidthCells.toDouble() - minCells)
        }
        val extraSum = extraDemand.values.sum()
        val rawAlloc = linkedMapOf<Int, Double>()

        if (extraSum <= epsilon.toDouble()) {
            // 可压缩列均无超出最小宽的需求：按最小宽落位，额外余量并入末列，确定性不依赖哈希序。
            compressIndices.forEach { rawAlloc[it] = minCells }
            if (compressIndices.isNotEmpty()) {
                val last = compressIndices.last()
                rawAlloc[last] = minCells + extraBudget
            }
        } else {
            var assigned = 0.0
            compressIndices.forEachIndexed { order, index ->
                if (order == compressIndices.lastIndex) {
                    rawAlloc[index] = minCells + (extraBudget - assigned)
                } else {
                    val share = extraBudget * (extraDemand[index]!! / extraSum)
                    rawAlloc[index] = minCells + share
                    assigned += share
                }
            }
        }

        return columns.mapIndexed { index, column ->
            val allocated = when {
                column.contentWidthCells <= config.epsilon -> 0.0
                column.compressible -> rawAlloc[index]!!
                else -> column.contentWidthCells.toDouble()
            }
            ColumnAllocation(
                columnIndex = index,
                naturalCells = column.contentWidthCells,
                allocatedCells = allocated.toFloat(),
                compressed = allocated < column.contentWidthCells.toDouble() - epsilon,
            )
        }
    }

    /**
     * 单元格占行数：内容宽 ÷ 落位列宽向上取整，至少 1 行；列宽非正兜底记 1 行（正常分配不会出现）。
     */
    private fun wrapLines(contentCells: Float, allocatedCells: Float): Int {
        if (allocatedCells <= 0f) return 1
        val lines = ceil((contentCells / allocatedCells).toDouble()).toInt()
        return max(1, lines)
    }

    /** 落拒绝分支：记录校验事件与落定事件，返回拒绝状态；原因串非空、回源到非法维度。 */
    private fun reject(
        events: MutableList<TableLayoutEvent>,
        reason: String,
        reasonCode: TableLayoutRejectReason,
    ): TableLayoutState.Rejected {
        events += TableLayoutEvent.ValidityChecked(false, reason)
        val state = TableLayoutState.Rejected(reason = reason, reasonCode = reasonCode)
        events += TableLayoutEvent.DecisionRecorded(state)
        return state
    }
}
