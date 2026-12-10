package io.legado.app.core.render

/**
 * 分页剩余高度与尾页判定器（纯函数、确定性；零 Android / ui 依赖）。
 *
 * 〔职责〕给定页高与块高序列，输出 [PageResidualState]：度量完成（逐页填充量 / 剩余高度 +
 * 尾页判定）或拒绝（带原因码与实测取值）。本件不读字形度量、不读皮肤字号、不分配列宽、
 * 不绘像素；真实块高由接线层度量端口回填。
 *
 * 〔判定顺序〕页高闸 → 空序列闸 → 块数上限闸 → 块高逐块闸（非正 / 超整页高）→ 贪心填页 →
 * 剩余高度非负不变量闸 → 尾页余量判定。任一非法维度落封闭 sealed 分支，不抛裸异常、
 * 不补默认值、不静默降级。
 *
 * 〔填页口径〕块按输入序贪心续装：当前页剩余高容得下才落本页，容不下整块换页（不在块内
 * 切断）。每页记录已占高与剩余高；末页剩余高低于 [PageResidualThresholds.MIN_TAIL_MARGIN_FRACTION]
 * 判 [TailVerdict.TailExhausted]，否则判 [TailVerdict.TailWithMargin]。
 *
 * 〔幂等口径〕纯函数：同一组块高与同一配置重复度量，状态、字段与事件序列逐项相等；
 * 不依赖调用次序、不保留跨次可变状态、不依赖哈希序（块顺序固定为输入序，按序遍历）。
 */
object PageResidualMeasurer {

    /**
     * 度量规格：块数上限 / 尾页余量下限比例 / 浮点容差集中一处注入，阈值边界见
     * [PageResidualThresholds]。
     *
     * @property maxBlocks 块数上限；越界显式驳回。
     * @property minTailMarginFraction 尾页可用余量下限比例（相对页高）；越出 (0, 1] 由调用方保证。
     * @property epsilon 浮点比较容差，避免累计误差把「恰好装满」误判为超页。
     */
    data class MeasureConfig(
        val maxBlocks: Int = PageResidualThresholds.MAX_BLOCKS,
        val minTailMarginFraction: Float = PageResidualThresholds.MIN_TAIL_MARGIN_FRACTION,
        val epsilon: Float = PageResidualThresholds.HEIGHT_EPSILON,
    ) {
        companion object {
            /** 默认规格：块数上限 200、尾页余量下限 0.15、容差 1e-6；接线层可按页面口径覆盖。 */
            val Default: MeasureConfig = MeasureConfig()
        }
    }

    /**
     * 度量结果：最终状态 + 按序记录的事件序列；事件供接线层追溯判定路径，不参与几何计算。
     *
     * @property state 两态互斥度量结果。
     * @property events 事件序列，末条恒为 [PageResidualEvent.DecisionRecorded]。
     */
    data class MeasureOutcome(
        val state: PageResidualState,
        val events: List<PageResidualEvent>,
    )

    /**
     * 度量便捷入口：只取最终状态；需要判定路径事件时走 [measureWithEvents]。
     *
     * @param blockHeights 块高序列（格），顺序即落位块序；空序列走拒绝分支。
     * @param pageHeightCells 页面可用高（格）；必须 > 0，否则拒绝。
     * @param config 度量规格，缺省走 [MeasureConfig.Default]。
     * @return 两态互斥度量结果。
     */
    fun measure(
        blockHeights: List<Float>,
        pageHeightCells: Float,
        config: MeasureConfig = MeasureConfig.Default,
    ): PageResidualState = measureWithEvents(blockHeights, pageHeightCells, config).state

    /**
     * 度量全量入口：返回状态与事件序列；纯函数，重复调用结果逐项相等。
     *
     * @param blockHeights 块高序列（格）。
     * @param pageHeightCells 页面可用高（格）。
     * @param config 度量规格。
     */
    fun measureWithEvents(
        blockHeights: List<Float>,
        pageHeightCells: Float,
        config: MeasureConfig = MeasureConfig.Default,
    ): MeasureOutcome {
        val events = mutableListOf<PageResidualEvent>()
        events += PageResidualEvent.BlocksReceived(blockHeights, pageHeightCells)

        // 页高闸：非正无版心高可排，几何非法，不回退默认高。
        if (pageHeightCells <= 0f) {
            return reject(
                events,
                "页面可用高 $pageHeightCells 格（非正）；须上层回传 > 0 的页高",
                ResidualRejectReason.PAGE_HEIGHT_NOT_POSITIVE,
            )
        }
        // 空序列闸：无块可度量，不猜默认位置兜底。
        if (blockHeights.isEmpty()) {
            return reject(
                events,
                "块序列为空：无段落 / 表 / 图可度量；须上层先补章节正文后再排",
                ResidualRejectReason.EMPTY_BLOCKS,
            )
        }
        // 块数上限闸：越界显式驳回，不在内核里静默裁块。
        if (blockHeights.size > config.maxBlocks) {
            return reject(
                events,
                "块数 ${blockHeights.size} 超上限 ${config.maxBlocks}；须上层拆章或放宽块数上限",
                ResidualRejectReason.BLOCK_LIMIT_EXCEEDED,
            )
        }
        // 块高逐块闸：定位首个非法块，回源到块下标与实测取值。
        blockHeights.forEachIndexed { index, height ->
            if (height <= 0f) {
                return reject(
                    events,
                    "第 $index 块高 $height 格（非正）；须上层回传 > 0 的块高",
                    ResidualRejectReason.BLOCK_HEIGHT_NOT_POSITIVE,
                )
            }
            if (height > pageHeightCells + config.epsilon) {
                return reject(
                    events,
                    "第 $index 块高 $height 格 > 整页可用 $pageHeightCells 格；" +
                        "须上层拆块 / 放宽版心",
                    ResidualRejectReason.BLOCK_TALLER_THAN_PAGE,
                )
            }
        }
        events += PageResidualEvent.ValidityChecked(true, null)

        val entries = mutableListOf<PageResidualEntry>()
        var pageIndex = 0
        var occupied = 0f
        val pageBlocks = mutableListOf<Int>()

        blockHeights.forEachIndexed { index, height ->
            // 当前页装不下：先收口当前页，整块落到新页（不在块内切断）。
            if (pageBlocks.isNotEmpty() &&
                occupied + height > pageHeightCells + config.epsilon
            ) {
                entries += entryOf(pageIndex, pageBlocks, occupied, pageHeightCells)
                events += PageResidualEvent.PageFilled(entries.last())
                pageIndex += 1
                pageBlocks.clear()
                occupied = 0f
            }
            occupied += height
            pageBlocks += index
        }
        if (pageBlocks.isNotEmpty()) {
            entries += entryOf(pageIndex, pageBlocks, occupied, pageHeightCells)
            events += PageResidualEvent.PageFilled(entries.last())
        }

        // 剩余高度非负不变量闸：成功路径任一剩余高 < −容差，视为累加不变量被打破，拒绝。
        entries.forEach { entry ->
            if (entry.residualCells < -config.epsilon) {
                return reject(
                    events,
                    "第 ${entry.pageIndex} 页剩余高 ${entry.residualCells} 格为负；" +
                        "须上层复核块高度量口径",
                    ResidualRejectReason.RESIDUAL_NEGATIVE,
                )
            }
        }

        // 尾页余量判定：末页剩余高 ≥ 页高 × 下限比例判仍有可用余量，否则判尾页耗尽。
        val lastEntry = entries.last()
        val marginFloor = pageHeightCells * config.minTailMarginFraction
        val tail: TailVerdict = if (lastEntry.residualCells + config.epsilon >= marginFloor) {
            TailVerdict.TailWithMargin
        } else {
            TailVerdict.TailExhausted(lastEntry.residualCells)
        }
        events += PageResidualEvent.TailAssessed(tail)

        val state: PageResidualState = PageResidualState.Measured(
            pages = entries,
            tail = tail,
            totalBlocks = blockHeights.size,
        )
        events += PageResidualEvent.DecisionRecorded(state)
        return MeasureOutcome(state, events)
    }

    /** 由本页块下标与已占高生成不可变页记录；剩余高 = 页高 − 已占高。 */
    private fun entryOf(
        pageIndex: Int,
        blockIndices: List<Int>,
        occupiedCells: Float,
        pageHeightCells: Float,
    ): PageResidualEntry = PageResidualEntry(
        pageIndex = pageIndex,
        blockIndices = blockIndices.toList(),
        occupiedCells = occupiedCells,
        residualCells = pageHeightCells - occupiedCells,
    )

    /** 落拒绝分支：记录校验事件与落定事件，返回拒绝结果；原因串非空、回源到非法维度。 */
    private fun reject(
        events: MutableList<PageResidualEvent>,
        reason: String,
        reasonCode: ResidualRejectReason,
    ): MeasureOutcome {
        events += PageResidualEvent.ValidityChecked(false, reason)
        val state = PageResidualState.Rejected(reason = reason, reasonCode = reasonCode)
        events += PageResidualEvent.DecisionRecorded(state)
        return MeasureOutcome(state, events)
    }
}
