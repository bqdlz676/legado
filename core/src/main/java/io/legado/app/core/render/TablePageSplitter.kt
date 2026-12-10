package io.legado.app.core.render

/**
 * 表格跨页排布器（纯函数、确定性；零 Android / ui 依赖）。
 *
 * 〔职责〕给定一行模型序列（行号 / 行高 / 是否表头）、页面可用高与表头行数，输出
 * [TablePageState] 三态之一：已分页（页数 + 每页行区间 + 表头重复次数）、单页（未换页，
 * 携带行数）、拒绝（带原因码与实测取值）。本件不读字形度量、不读皮肤字号、不分配列宽、
 * 不绘边框像素；真实行高由接线层度量端口回填。
 *
 * 〔判定顺序〕页面可用高闸 → 行数上限闸 → 表头行数闸 → 行号 / 行高逐行闸 → 表头合计超整页高
 * 闸 → 单行超整页高闸 → 贪心装页（首页装表头 + 数据行；装不下换页，新页重复表头行）→
 * 新页首行放不下闸 → 页数上限闸。任一非法维度落封闭 sealed 分支，不抛裸异常、不补默认行高。
 *
 * 〔装页口径〕每页先计入表头占高，数据行按输入序贪心续装；剩余高容得下才落本页，容不下
 * 整块换页（不在行内切断）。新页起始重复一遍表头行，表头出现次数恒等于页数。
 *
 * 〔幂等口径〕纯函数：同一组 [TablePageRow] 与同一配置重复排布，状态、字段与事件序列逐项
 * 相等；不依赖调用次序、不保留跨表可变状态、不依赖哈希序（行顺序固定为输入行序，按序遍历）。
 */
object TablePageSplitter {

    /**
     * 排布规格：行数上限 / 页数上限 / 浮点容差集中一处注入，阈值边界见 [TablePageThresholds]。
     *
     * @property maxRows 行数上限；越界显式驳回。
     * @property maxPages 页数上限；换页触及此限显式驳回。
     * @property epsilon 浮点比较容差，避免累计误差把「恰好装满」误判为超页。
     */
    data class SplitConfig(
        val maxRows: Int = TablePageThresholds.MAX_ROWS,
        val maxPages: Int = TablePageThresholds.MAX_PAGES,
        val epsilon: Float = TablePageThresholds.HEIGHT_EPSILON,
    ) {
        companion object {
            /** 默认规格：行数上限 200、页数上限 12、容差 1e-6；接线层可按页面口径覆盖。 */
            val Default: SplitConfig = SplitConfig()
        }
    }

    /**
     * 排布结果：最终状态 + 按序记录的事件序列；事件供接线层追溯判定路径，不参与几何计算。
     *
     * @property state 三态互斥排布结果。
     * @property events 事件序列，末条恒为 [TablePageEvent.DecisionRecorded]。
     */
    data class SplitOutcome(
        val state: TablePageState,
        val events: List<TablePageEvent>,
    )

    /**
     * 排布便捷入口：只取最终状态；需要判定路径事件时走 [splitWithEvents]。
     *
     * @param rows 行模型序列，顺序即落位行序；前段为表头行。
     * @param availableCells 页面可用高（格）；必须 > 0，否则拒绝。
     * @param headerRowCount 表头行数（前段连续表头行个数）；必须 ≥ 1，否则拒绝。
     * @param config 排布规格，缺省走 [SplitConfig.Default]。
     * @return 三态互斥排布结果。
     */
    fun split(
        rows: List<TablePageRow>,
        availableCells: Float,
        headerRowCount: Int,
        config: SplitConfig = SplitConfig.Default,
    ): TablePageState = splitWithEvents(rows, availableCells, headerRowCount, config).state

    /**
     * 排布全量入口：返回状态与事件序列；纯函数，重复调用结果逐项相等。
     *
     * @param rows 行模型序列。
     * @param availableCells 页面可用高。
     * @param headerRowCount 表头行数。
     * @param config 排布规格。
     */
    fun splitWithEvents(
        rows: List<TablePageRow>,
        availableCells: Float,
        headerRowCount: Int,
        config: SplitConfig = SplitConfig.Default,
    ): SplitOutcome {
        val events = mutableListOf<TablePageEvent>()
        events += TablePageEvent.RowsReceived(rows, availableCells, headerRowCount)

        // 页面可用高闸：非正无版心高可排，几何非法，不回退默认高。
        if (availableCells <= 0f) {
            return reject(
                events,
                "页面可用高 $availableCells 格（非正）；须上层回传 > 0 的页高",
                TablePageRejectReason.PAGE_HEIGHT_NOT_POSITIVE,
            )
        }
        // 行数上限闸：越界显式驳回，不在内核里静默裁行。
        if (rows.size > config.maxRows) {
            return reject(
                events,
                "行数 ${rows.size} 超上限 ${config.maxRows}；须上层拆表或放宽行数上限",
                TablePageRejectReason.ROW_LIMIT_EXCEEDED,
            )
        }
        // 表头行数闸：0 行表头无从重复；越出序列上界同属结构非法。
        if (headerRowCount < 1 || headerRowCount > rows.size) {
            return reject(
                events,
                "表头行数 $headerRowCount 非法（须在 1..${rows.size}）；须上层先解析出表头行",
                TablePageRejectReason.NO_HEADER_ROWS,
            )
        }
        // 行号 / 行高逐行闸：定位首个非法行，回源到行号与实测取值。
        rows.forEachIndexed { position, row ->
            if (row.rowIndex < 0) {
                return reject(
                    events,
                    "第 $position 行行号 ${row.rowIndex}（非正）；须回传 0 起连续行号",
                    TablePageRejectReason.ROW_INDEX_INVALID,
                )
            }
            if (row.heightCells <= 0f) {
                return reject(
                    events,
                    "行 ${row.rowIndex} 行高 ${row.heightCells} 格（非正）；须回传 > 0 的行高",
                    TablePageRejectReason.ROW_HEIGHT_NOT_POSITIVE,
                )
            }
        }

        val headerRows = rows.subList(0, headerRowCount)
        val headerHeight = headerRows.sumOf { it.heightCells.toDouble() }.toFloat()
        val epsilon = config.epsilon.toDouble()

        // 表头合计超整页高闸：先于单行超高判定——表头行本身超高时按「表头整组放不下」回源。
        if (headerHeight.toDouble() > availableCells + epsilon) {
            return reject(
                events,
                "表头合计高 $headerHeight 格 > 整页可用 $availableCells 格；" +
                    "表头整组放不下，须上层减表头行或放宽版心",
                TablePageRejectReason.ROW_TALLER_THAN_PAGE,
            )
        }
        // 单行超整页高闸：数据行高 > 整页可用高，单页容不下，回报该行。
        val tallRow = rows.subList(headerRowCount, rows.size).firstOrNull {
            it.heightCells.toDouble() > availableCells + epsilon
        }
        if (tallRow != null) {
            return reject(
                events,
                "行 ${tallRow.rowIndex} 高 ${tallRow.heightCells} 格 > 整页可用 $availableCells 格；" +
                    "须上层拆行 / 放宽版心",
                TablePageRejectReason.ROW_TALLER_THAN_PAGE,
            )
        }
        events += TablePageEvent.ValidityChecked(true, null)

        val dataRows = rows.subList(headerRowCount, rows.size)
        val intervals = mutableListOf<PageRowInterval>()
        val rowIndices = rows.map { it.rowIndex }

        var pageIndex = 0
        var cursor = 0
        while (cursor < dataRows.size) {
            val pending = dataRows[cursor]
            // 新页首行放不下闸：扣除表头占高后该行仍容不进整页，换页也无济于事，显式拒绝。
            if (headerHeight + pending.heightCells > availableCells + epsilon) {
                return reject(
                    events,
                    "行 ${pending.rowIndex} 高 ${pending.heightCells} 格，加表头 $headerHeight 格仍超整页 " +
                        "$availableCells 格；须上层拆行 / 减表头行 / 放宽版心",
                    TablePageRejectReason.ROW_TALLER_THAN_PAGE,
                )
            }
            var occupied = headerHeight
            val placedStart = cursor
            while (cursor < dataRows.size) {
                val row = dataRows[cursor]
                if (occupied + row.heightCells <= availableCells + epsilon) {
                    occupied += row.heightCells
                    cursor++
                } else {
                    break
                }
            }
            val interval = PageRowInterval(
                pageIndex = pageIndex,
                startRowIndex = headerRowCount + placedStart,
                endRowExclusive = headerRowCount + cursor,
                headerRepeated = pageIndex > 0,
                occupiedCells = occupied,
            )
            intervals += interval
            events += TablePageEvent.PageFilled(interval)

            if (cursor < dataRows.size) {
                val nextPage = pageIndex + 1
                // 页数上限闸：换页触及上限即驳回，不把剩余行静默并入末页。
                if (nextPage >= config.maxPages) {
                    return reject(
                        events,
                        "换页后达第 ${nextPage + 1} 页，超页数上限 ${config.maxPages}；" +
                            "须上层拆表或放宽页数上限",
                        TablePageRejectReason.PAGE_LIMIT_EXCEEDED,
                    )
                }
                events += TablePageEvent.PageBroke(pageIndex, nextPage, headerRowCount)
                pageIndex = nextPage
            }
        }

        val state: TablePageState = if (intervals.size <= 1) {
            TablePageState.SinglePage(
                rowCount = rows.size,
                rowIndices = rowIndices,
                occupiedCells = if (intervals.isEmpty()) headerHeight else intervals[0].occupiedCells,
            )
        } else {
            TablePageState.Paged(
                pageCount = intervals.size,
                intervals = intervals,
                headerRepeatCount = intervals.size,
                totalRows = rows.size,
            )
        }
        events += TablePageEvent.DecisionRecorded(state)
        return SplitOutcome(state, events)
    }

    /** 落拒绝分支：记录校验事件与落定事件，返回拒绝结果；原因串非空、回源到非法维度。 */
    private fun reject(
        events: MutableList<TablePageEvent>,
        reason: String,
        reasonCode: TablePageRejectReason,
    ): SplitOutcome {
        events += TablePageEvent.ValidityChecked(false, reason)
        val state = TablePageState.Rejected(reason = reason, reasonCode = reasonCode)
        events += TablePageEvent.DecisionRecorded(state)
        return SplitOutcome(state, events)
    }
}
