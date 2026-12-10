package io.legado.app.core.render

/**
 * 表格列宽分配器（纯函数、确定性；零 Android / ui 依赖）。
 *
 * 〔职责〕给定一组列输入模型（各列最宽单元格字符数）与可用格宽，输出 [TableColumnWidthState]
 * 三态之一：已分配（列宽集 + 总占用宽 + 残差 + 分配口径）、最小宽超总宽（最小宽总和超可用宽并
 * 回报差额）、拒绝（总宽非正 / 列数为 0 / 列数超上限 / 字符数为负 / 字符数为零，带原因码）。
 * 本件不读字形度量、不切文本断点、不做分页；真实字形宽度由接线层度量端口回填。
 *
 * 〔判定顺序〕可用宽度闸 → 列数为空闸 → 列数上限闸 → 字符数负值闸 → 字符数为零闸 →
 * 最小宽总和超总宽闸 → 比例分配 / 等分回退 → 末列吸余落位。任一非法维度落封闭 sealed 分支，
 * 不抛裸异常、不补默认列宽。
 *
 * 〔分配口径〕总宽按各列字符数占总字符数的原始比例切分；任一比例份额跌破最小列宽下限，整批
 * 回退为各列等分总宽；落位宽不低于最小列宽（Insufficient 态除外）。末列吸收舍入残差，
 * 保证总占用宽等于可用宽；残差为负由末列确定性吸收，不静默砍宽。
 *
 * 〔幂等口径〕纯函数：同一组 [TableColumnWidthInput] 与同一配置重复分配，状态、字段与事件
 * 序列逐项相等；不依赖调用次序、不保留跨表可变状态、不依赖哈希序（列顺序固定为输入列序，
 * 按序遍历）。
 */
object TableColumnWidthAllocator {

    /**
     * 分配规格：最小列宽 / 列数上限 / 浮点容差集中一处注入，阈值边界见
     * [TableColumnWidthThresholds]。
     *
     * @property minColumnCells 单列可排最小格宽；比例份额跌破此宽即触发等分回退。
     * @property maxColumns 列数上限；越界显式驳回。
     * @property epsilon 浮点比较容差，避免累计误差把「恰好塞下」误判为超宽。
     */
    data class WidthConfig(
        val minColumnCells: Int = TableColumnWidthThresholds.MIN_COLUMN_CELLS,
        val maxColumns: Int = TableColumnWidthThresholds.MAX_COLUMNS,
        val epsilon: Float = TableColumnWidthThresholds.RESIDUAL_EPSILON,
    ) {
        companion object {
            /** 默认规格：最小列宽两格、列数上限 20、容差 1e-6；接线层可按页面口径覆盖。 */
            val Default: WidthConfig = WidthConfig()
        }
    }

    /**
     * 分配结果：最终状态 + 按序记录的事件序列；事件供接线层追溯判定路径，不参与几何计算。
     *
     * @property state 三态互斥分配结果。
     * @property events 事件序列，末条恒为 [TableColumnWidthEvent.DecisionRecorded]。
     */
    data class WidthOutcome(
        val state: TableColumnWidthState,
        val events: List<TableColumnWidthEvent>,
    )

    /**
     * 分配便捷入口：只取最终状态；需要判定路径事件时走 [planWithEvents]。
     *
     * @param columns 列输入模型序列，顺序即落位列序。
     * @param availableCells 可用格宽；必须 > 0，否则拒绝。
     * @param config 分配规格，缺省走 [WidthConfig.Default]。
     * @return 三态互斥分配结果。
     */
    fun plan(
        columns: List<TableColumnWidthInput>,
        availableCells: Float,
        config: WidthConfig = WidthConfig.Default,
    ): TableColumnWidthState = planWithEvents(columns, availableCells, config).state

    /**
     * 分配全量入口：返回状态与事件序列；纯函数，重复调用结果逐项相等。
     *
     * @param columns 列输入模型序列。
     * @param availableCells 可用格宽。
     * @param config 分配规格。
     */
    fun planWithEvents(
        columns: List<TableColumnWidthInput>,
        availableCells: Float,
        config: WidthConfig = WidthConfig.Default,
    ): WidthOutcome {
        val events = mutableListOf<TableColumnWidthEvent>()
        events += TableColumnWidthEvent.RequestReceived(columns, availableCells)

        // 可用宽度闸：非正无格位可排，几何非法，不回退默认宽度。
        if (availableCells <= 0f) {
            return reject(
                events,
                "可用宽度为 $availableCells 格（非正）；须上层回传 > 0 的格宽",
                TableColumnWidthRejectReason.WIDTH_NOT_POSITIVE,
            )
        }
        // 列数为空闸：连一列都没有，信号整体缺失。
        if (columns.isEmpty()) {
            return reject(
                events,
                "列数为 0；须上层先解析出表格列后再排",
                TableColumnWidthRejectReason.NO_COLUMNS,
            )
        }
        // 列数上限闸：越界显式驳回，不在内核里静默裁列。
        if (columns.size > config.maxColumns) {
            return reject(
                events,
                "列数 ${columns.size} 超上限 ${config.maxColumns}；须上层拆表或放宽列数上限",
                TableColumnWidthRejectReason.COLUMN_LIMIT_EXCEEDED,
            )
        }
        // 字符数负值闸：< 0 属解析口径非法，逐列定位首个负长度列。
        val negativeIndex = columns.indexOfFirst { it.contentCharCount < 0 }
        if (negativeIndex >= 0) {
            return reject(
                events,
                "第 $negativeIndex 列字符数 ${columns[negativeIndex].contentCharCount}（负）；" +
                    "须上层回传非负字符数",
                TableColumnWidthRejectReason.NEGATIVE_CONTENT_LENGTH,
            )
        }
        // 字符数为零闸：空内容列不按最小宽硬占格位，封闭拒绝由上层裁空列。
        val emptyIndex = columns.indexOfFirst { it.contentCharCount == 0 }
        if (emptyIndex >= 0) {
            return reject(
                events,
                "第 $emptyIndex 列字符数为 0；须上层回传非空列或先裁去空列",
                TableColumnWidthRejectReason.EMPTY_CONTENT_LENGTH,
            )
        }
        events += TableColumnWidthEvent.ValidityChecked(true, null)

        val minCells = config.minColumnCells.toDouble()
        val minimumTotal = columns.size * minCells
        // 最小宽总和超总宽闸：各列压到下限仍塞不下，转确定序 sealed 态回报差额，不压破下限。
        if (minimumTotal > availableCells + config.epsilon) {
            val deficit = minimumTotal - availableCells
            val state = TableColumnWidthState.InsufficientMinimumWidth(
                minimumTotalCells = minimumTotal.toFloat(),
                availableCells = availableCells,
                deficitCells = deficit.toFloat(),
                reason = "最小宽总和 ${"%.2f".format(minimumTotal)} 格超可用 $availableCells 格，" +
                    "差额 ${"%.2f".format(deficit)} 格；须上层走横向滚动 / 折表 / 放宽最小宽，" +
                    "不得压到最小列宽以下",
            )
            events += TableColumnWidthEvent.DecisionRecorded(state)
            return WidthOutcome(state, events)
        }

        val totalChars = columns.sumOf { it.contentCharCount.toLong() }
        val proportional = columns.map { column ->
            availableCells * (column.contentCharCount.toDouble() / totalChars.toDouble())
        }
        val belowMinFloor = proportional.any { share -> share < minCells - config.epsilon }

        val mode: TableColumnWidthMode
        val rawShares: List<Double>
        if (belowMinFloor) {
            // 回退等分：比例份额跌破下限，整批改为各列等分总宽；等分值 ≥ 最小宽已由上一闸保证。
            mode = TableColumnWidthMode.EQUAL_SPLIT
            events += TableColumnWidthEvent.EqualSplitFallback(
                "比例份额跌破最小列宽 $config.minColumnCells 格下限，回退等分总宽",
            )
            val equalShare = availableCells.toDouble() / columns.size
            rawShares = List(columns.size) { equalShare }
        } else {
            mode = TableColumnWidthMode.PROPORTIONAL
            rawShares = proportional
        }

        // 末列吸余：前 n−1 列按份额落位，末列取总宽减前序合计；残差为负由末列确定性吸收，
        // 保证总占用宽等于可用宽，不依赖哈希序、不靠多次四舍五入累计误差。
        val allocatedShares = mutableListOf<Double>()
        val priorSum = rawShares.dropLast(1).sum()
        rawShares.dropLast(1).forEach { allocatedShares += it }
        allocatedShares += availableCells - priorSum

        val allocations = allocatedShares.mapIndexed { index, share ->
            TableColumnWidthAllocation(
                columnIndex = index,
                contentCharCount = columns[index].contentCharCount,
                allocatedCells = share.toFloat(),
                mode = mode,
            )
        }
        allocations.forEach { events += TableColumnWidthEvent.ColumnAllocated(it) }

        val totalOccupied = allocations.sumOf { it.allocatedCells.toDouble() }.toFloat()
        val residual = availableCells - totalOccupied
        val state = TableColumnWidthState.Allocated(
            allocations = allocations,
            totalOccupiedCells = totalOccupied,
            residualCells = residual,
            mode = mode,
        )
        events += TableColumnWidthEvent.DecisionRecorded(state)
        return WidthOutcome(state, events)
    }

    /** 落拒绝分支：记录校验事件与落定事件，返回拒绝状态；原因串非空、回源到非法维度。 */
    private fun reject(
        events: MutableList<TableColumnWidthEvent>,
        reason: String,
        reasonCode: TableColumnWidthRejectReason,
    ): WidthOutcome {
        events += TableColumnWidthEvent.ValidityChecked(false, reason)
        val state = TableColumnWidthState.Rejected(reason = reason, reasonCode = reasonCode)
        events += TableColumnWidthEvent.DecisionRecorded(state)
        return WidthOutcome(state, events)
    }
}
