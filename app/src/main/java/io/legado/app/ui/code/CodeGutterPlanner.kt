package io.legado.app.ui.code

/**
 * 行号栏规划器：纯函数、零平台依赖，把总行数、视觉行归属与原始标记集排布成行号栏状态，
 * 并把负行数、非法折行序号、标记越界、标记超上限四类边界落成 sealed 拒绝分支。
 *
 * 为什么存在：编辑器壳需要一个不依赖 `TextView` / 绘制度量的纯口径内核，先算「行号栏多宽、
 * 哪条视觉行显示哪个行号、每条逻辑行画哪一类标记」，再接绘制；排布规则固定为确定性函数，
 * 同输入恒得同输出，行号与标记顺序不依赖任何 hash 遍历序。
 *
 * 与 WB19 缩进裁决器分工（W22 域区别）：`CodeIndentMachine` 算源码行首空格 / Tab 的显示列数
 * 与缩进层级；本件算行号栏槽位归属、位宽与标记按行聚合，二者输入体裁、决策对象均不同，互不引用。
 */
object CodeGutterPlanner {

    /**
     * 规划入口：校验阈值配置与输入边界，合法则产出已布局 / 无标记状态，非法落 [CodeGutterState.Rejected]。
     *
     * 校验顺序固定：配置闸 → 总行数闸 → 视觉行归属闸 → 标记上限闸 → 标记行号闸 → 聚合排布；
     * 任一非法维度落封闭 sealed 分支，不抛裸异常、不补默认槽位、不在多类标记间静默取其一。
     *
     * @param totalLines 逻辑总行数（0 为合法空态，负数拒绝）。
     * @param rows 视觉行序列；须按逻辑行号、折行序号稳定升序，归属行号在 `1..totalLines` 内。
     * @param markers 原始标记列表；顺序不限，聚合后按逻辑行号稳定升序输出。
     * @param config 行号栏阈值配置，缺省取 [GutterConfig.default]。
     * @return 已布局 / 无标记 / 拒绝三态之一。
     */
    fun plan(
        totalLines: Int,
        rows: List<GutterRow>,
        markers: List<GutterMarker>,
        config: GutterConfig = GutterConfig.default,
    ): CodeGutterState {
        validateConfig(config).let { invalid ->
            if (invalid is CodeGutterState.Rejected) return invalid
        }

        if (totalLines < 0) {
            return CodeGutterState.Rejected(
                reason = GutterRejectReason.NEGATIVE_LINE_COUNT,
                detail = "逻辑总行数为负：$totalLines；总行数必须 ≥ 0",
            )
        }

        validateRows(rows, totalLines).let { invalid ->
            if (invalid is CodeGutterState.Rejected) return invalid
        }

        if (markers.size > config.maxMarkers) {
            return CodeGutterState.Rejected(
                reason = GutterRejectReason.MARKER_LIMIT_EXCEEDED,
                detail = "原始标记 ${markers.size} 条超过上限 ${config.maxMarkers} 条；" +
                    "不静默裁剪，整段退回",
            )
        }

        validateMarkers(markers, totalLines).let { invalid ->
            if (invalid is CodeGutterState.Rejected) return invalid
        }

        val aggregated = aggregate(markers)
        val gutterDigits = gutterDigits(totalLines, config)

        return if (aggregated.isEmpty()) {
            CodeGutterState.NoMarkers(
                gutterDigits = gutterDigits,
                rows = rows,
                config = config,
            )
        } else {
            CodeGutterState.LaidOut(
                gutterDigits = gutterDigits,
                rows = rows,
                markers = aggregated,
                config = config,
            )
        }
    }

    /**
     * 校验阈值配置：最小位宽必须 ≥ 1，标记上限必须 ≥ 0；非法落 [GutterRejectReason.INVALID_CONFIG]。
     *
     * @param config 待校验配置。
     * @return 合法返回无标记占位态供链式复用；非法返回拒绝分支。
     */
    fun validateConfig(config: GutterConfig): CodeGutterState {
        if (config.minGutterDigits < 1) {
            return CodeGutterState.Rejected(
                reason = GutterRejectReason.INVALID_CONFIG,
                detail = "最小位宽 ${config.minGutterDigits} 非法：必须 ≥ 1 位",
            )
        }
        if (config.maxMarkers < 0) {
            return CodeGutterState.Rejected(
                reason = GutterRejectReason.INVALID_CONFIG,
                detail = "标记上限 ${config.maxMarkers} 非法：必须 ≥ 0",
            )
        }
        return CodeGutterState.NoMarkers(
            gutterDigits = config.minGutterDigits,
            rows = emptyList(),
            config = config,
        )
    }

    /**
     * 校验视觉行序列：归属行号在 `1..totalLines` 内；首行折行序号为 0、续行序号 ≥ 1；
     * 续行前必须有同一逻辑行的首行；整序列按（逻辑行号, 折行序号）稳定升序。
     *
     * @param rows 待校验视觉行序列。
     * @param totalLines 逻辑总行数。
     * @return 合法返回无标记占位态；非法落 [GutterRejectReason.ILLEGAL_WRAP_INDEX]。
     */
    fun validateRows(rows: List<GutterRow>, totalLines: Int): CodeGutterState {
        var prevLine = Int.MIN_VALUE
        var prevWrap = Int.MIN_VALUE
        var headSeen = false

        for (row in rows) {
            if (row.logicalLine < 1 || row.logicalLine > totalLines) {
                return CodeGutterState.Rejected(
                    reason = GutterRejectReason.ILLEGAL_WRAP_INDEX,
                    detail = "视觉行归属逻辑行号 ${row.logicalLine} 越界（总行数 $totalLines）",
                    offendingLine = row.logicalLine,
                )
            }

            if (!row.isContinuation && row.wrapIndex != 0) {
                return CodeGutterState.Rejected(
                    reason = GutterRejectReason.ILLEGAL_WRAP_INDEX,
                    detail = "首行（非续行）折行序号必须为 0，实际 ${row.wrapIndex}，" +
                        "归属行 ${row.logicalLine}",
                    offendingLine = row.logicalLine,
                )
            }
            if (row.isContinuation && row.wrapIndex < 1) {
                return CodeGutterState.Rejected(
                    reason = GutterRejectReason.ILLEGAL_WRAP_INDEX,
                    detail = "续行折行序号必须 ≥ 1，实际 ${row.wrapIndex}，" +
                        "归属行 ${row.logicalLine}",
                    offendingLine = row.logicalLine,
                )
            }

            // 升序校验先于分组归并：用上一行（未被本行重置）的行号 / 折行序号比较，
            // 避免新逻辑行分支把 prevLine 重置后再判，导致倒序行漏检。
            if (prevLine != Int.MIN_VALUE &&
                (row.logicalLine < prevLine ||
                    (row.logicalLine == prevLine && row.wrapIndex < prevWrap))
            ) {
                return CodeGutterState.Rejected(
                    reason = GutterRejectReason.ILLEGAL_WRAP_INDEX,
                    detail = "视觉行未按（逻辑行号, 折行序号）稳定升序：" +
                        "上一行 ($prevLine, $prevWrap)，本行 (${row.logicalLine}, ${row.wrapIndex})",
                    offendingLine = row.logicalLine,
                )
            }

            if (row.logicalLine != prevLine) {
                // 新逻辑行的第一条视觉行必须是首行；续行打头缺少首行归属。
                if (row.isContinuation) {
                    return CodeGutterState.Rejected(
                        reason = GutterRejectReason.ILLEGAL_WRAP_INDEX,
                        detail = "行 ${row.logicalLine} 以续行（序号 ${row.wrapIndex}）" +
                            "打头，缺少首行",
                        offendingLine = row.logicalLine,
                    )
                }
                headSeen = true
                prevLine = row.logicalLine
                prevWrap = Int.MIN_VALUE
            } else {
                if (row.isContinuation && !headSeen) {
                    return CodeGutterState.Rejected(
                        reason = GutterRejectReason.ILLEGAL_WRAP_INDEX,
                        detail = "行 ${row.logicalLine} 的续行（序号 ${row.wrapIndex}）" +
                            "之前缺少首行",
                        offendingLine = row.logicalLine,
                    )
                }
                if (!row.isContinuation) headSeen = true
            }

            prevWrap = row.wrapIndex
        }
        return CodeGutterState.NoMarkers(
            gutterDigits = 1,
            rows = emptyList(),
            config = GutterConfig.default,
        )
    }

    /**
     * 校验标记行号：行号必须在 `1..totalLines` 内；越界标记不静默丢弃，整段退回。
     *
     * @param markers 待校验原始标记列表（条数上限已在入口校验）。
     * @param totalLines 逻辑总行数。
     * @return 合法返回无标记占位态；非法落 [GutterRejectReason.MARKER_OUT_OF_BOUNDS]。
     */
    fun validateMarkers(markers: List<GutterMarker>, totalLines: Int): CodeGutterState {
        for (marker in markers) {
            if (marker.lineNumber < 1 || marker.lineNumber > totalLines) {
                return CodeGutterState.Rejected(
                    reason = GutterRejectReason.MARKER_OUT_OF_BOUNDS,
                    detail = "标记行号 ${marker.lineNumber} 越界（总行数 $totalLines，" +
                        "合法区间 1..$totalLines）；类型 ${marker.type}",
                    offendingLine = marker.lineNumber,
                )
            }
        }
        return CodeGutterState.NoMarkers(
            gutterDigits = 1,
            rows = emptyList(),
            config = GutterConfig.default,
        )
    }

    /**
     * 聚合标记：按逻辑行分组，同位置跨类型按 [GutterMarkerType.rank] 取优先序最高者
     * （错误 > 断点 > 命中），同类型重复折叠为一条；结果按行号稳定升序（LinkedHashMap 保序），
     * 不依赖集合 hash 遍历序。
     *
     * @param markers 已通过边界校验的原始标记列表。
     * @return 行号 → 胜出标记 的升序映射。
     */
    fun aggregate(markers: List<GutterMarker>): Map<Int, GutterMarker> {
        val sorted = markers.sortedWith(
            compareBy({ it.lineNumber }, { it.type.rank }),
        )
        val aggregated = LinkedHashMap<Int, GutterMarker>()
        for (marker in sorted) {
            val incumbent = aggregated[marker.lineNumber]
            if (incumbent == null || marker.type.rank < incumbent.type.rank) {
                aggregated[marker.lineNumber] = marker
            }
        }
        return aggregated
    }

    /**
     * 行号栏位宽：取「总行数十进制位数」与配置最小位宽的较大值；0 行空态按最小位宽取槽位。
     *
     * @param totalLines 逻辑总行数。
     * @param config 阈值配置。
     * @return 位宽（十进制位数）。
     */
    fun gutterDigits(totalLines: Int, config: GutterConfig): Int {
        val lineDigits = if (totalLines <= 0) {
            1
        } else {
            digitsOf(totalLines)
        }
        return maxOf(config.minGutterDigits, lineDigits)
    }

    /**
     * 正整数的十进制位数；1–9 为 1 位，10–99 为 2 位，依此类推。
     *
     * @param n 待取位数的正整数（≤0 调用方已兜底为 1 位）。
     * @return 十进制位数。
     */
    fun digitsOf(n: Int): Int {
        if (n <= 0) return 1
        var value = n
        var digits = 0
        while (value > 0) {
            digits += 1
            value /= 10
        }
        return digits
    }
}
