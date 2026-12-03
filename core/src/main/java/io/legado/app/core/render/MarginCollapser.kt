package io.legado.app.core.render

/**
 * 块级元素垂直外边距合并器（纯函数、确定性；零 Android / ui 依赖）。
 *
 * 〔职责〕给定一串块元素（键、上下外边距、空块标记、浮动 / 贴边标记），逐相邻对判决合并后
 * 垂直间距：相邻非空普通块外边距取大（不累加）；连续空块整串塌陷为串内最大外边距；
 * 浮动 / 贴边块不参与合并，相邻对按不合并直加；容差内负外边距代数合并，超容差拒绝、不静默
 * 归零。输出相邻对按块键稳定序排列，重复调用结果逐项相等，不依赖调用次序与哈希序。
 * 本件不算块自身正文高度、不折行、不分页、不读字形度量、不绘像素。
 *
 * 〔分工划界〕单行行高与字号联动归 [LineHeightState]，图文绕排占位归 [FloatWrapPlanner]，
 * 表格列宽与跨页归 [TableLayoutPlanner]；本件只算块间垂直外边距的合并判决，块体高度、
 * 行内基线与上屏落格由后置接线层另单消费。
 *
 * 〔判定顺序〕空列表闸 → 键重复闸 → 负边距超容差闸 → 空块串超长闸 → 逐对判决 →
 * 单对间距超上限闸 → 落已判决态。任一非法输入落封闭 sealed 分支，不抛裸异常、不补默认间距。
 *
 * 〔幂等口径〕纯函数：同一块列表重复判决，相邻对、间距、规则与总高逐项相等；不保留跨块
 * 可变状态，不依赖哈希遍历序。
 */
object MarginCollapser {

    /**
     * 合并结果：最终状态 + 按序记录的事件序列；事件供接线层追溯判决路径，不参与算术。
     */
    data class CollapseOutcome(
        val state: MarginCollapseState,
        val events: List<MarginCollapseEvent>,
    )

    /**
     * 块级外边距合并便捷入口：只取最终状态；需要判决路径事件时走 [collapseWithEvents]。
     *
     * @param blocks 待判决块列表；相邻关系按表内次序，输出按块键稳定序。
     * @return 已判决 / 拒绝两态互斥结果。
     */
    fun collapse(blocks: List<MarginCollapseBlock>): MarginCollapseState =
        collapseWithEvents(blocks).state

    /**
     * 块级外边距合并全量入口：返回状态与事件序列；纯函数，重复调用结果逐项相等。
     *
     * @param blocks 待判决块列表。
     */
    fun collapseWithEvents(blocks: List<MarginCollapseBlock>): CollapseOutcome {
        val events = mutableListOf<MarginCollapseEvent>()
        events += MarginCollapseEvent.BlocksReceived(blocks)

        // 空列表闸：没有可判决的相邻对，拒绝而非落零高结果。
        if (blocks.isEmpty()) {
            return reject(
                events,
                reason = "块列表为空：没有可判决的相邻对；须上层回传至少一个块",
                reasonCode = MarginCollapseRejectReason.BLOCK_LIST_EMPTY,
                offendingKey = "",
            )
        }

        // 键重复闸：同一键出现两次，相邻对无法按键稳定对齐。
        val duplicate = blocks.groupingBy { it.key }.eachCount()
            .entries.firstOrNull { it.value > 1 }?.key
        if (duplicate != null) {
            return reject(
                events,
                reason = "块键「$duplicate」重复出现 ${blocks.count { it.key == duplicate }} 次；" +
                    "须上层保证块键唯一",
                reasonCode = MarginCollapseRejectReason.DUPLICATE_KEY,
                offendingKey = duplicate,
            )
        }

        // 负边距闸：小于负容差即拒绝，不静默归零、不夹到 0。
        val overTolerance = blocks.firstOrNull {
            it.marginTop < -MarginCollapseThresholds.NEGATIVE_MARGIN_TOLERANCE ||
                it.marginBottom < -MarginCollapseThresholds.NEGATIVE_MARGIN_TOLERANCE
        }
        if (overTolerance != null) {
            return reject(
                events,
                reason = "块「${overTolerance.key}」外边距 " +
                    "上 ${overTolerance.marginTop} / 下 ${overTolerance.marginBottom} " +
                    "超负容差 -${MarginCollapseThresholds.NEGATIVE_MARGIN_TOLERANCE}；" +
                    "须上层收紧到容差内",
                reasonCode = MarginCollapseRejectReason.NEGATIVE_EXCEEDS_TOLERANCE,
                offendingKey = overTolerance.key,
            )
        }

        // 空块串闸：连续空块数超上限即拒绝，不把长串静默塌成零高。
        val longRun = findEmptyRun(blocks, MarginCollapseThresholds.EMPTY_RUN_MAX + 1)
        if (longRun != null) {
            val (start, end) = longRun
            return reject(
                events,
                reason = "空块串 ${start}..${end} 共 ${end - start + 1} 块，超上限 " +
                    "${MarginCollapseThresholds.EMPTY_RUN_MAX}；须上游消除解析残留空块",
                reasonCode = MarginCollapseRejectReason.EMPTY_RUN_EXCEEDS_MAX,
                offendingKey = blocks[start].key,
            )
        }

        // 空块串塌陷表：每个串覆盖的下标区间 → 串内（含两侧贴住的非空块边距）最大外边距。
        val runMaxByIndex = emptyRunMaxMap(blocks)

        val pairs = mutableListOf<MarginCollapsePair>()
        for (i in 0 until blocks.size - 1) {
            val upper = blocks[i]
            val lower = blocks[i + 1]

            // 隔离对：浮动 / 贴边块不参与塌陷，两侧外边距直加并标记不合并。
            if (upper.sideTacked || lower.sideTacked) {
                val spacing = upper.marginBottom + lower.marginTop
                pairs += MarginCollapsePair(
                    upperKey = upper.key,
                    lowerKey = lower.key,
                    collapsedSpacing = spacing,
                    rule = MarginCollapseRule.NO_MERGE,
                )
                events += MarginCollapseEvent.IsolatedPairBypassed(upper.key, lower.key)
                continue
            }

            // 空块串对：整串塌陷为串内最大外边距，串内与贴串边界对同取该最大值。
            val runMax = runMaxByIndex[i] ?: runMaxByIndex[i + 1]
            if (runMax != null) {
                pairs += MarginCollapsePair(
                    upperKey = upper.key,
                    lowerKey = lower.key,
                    collapsedSpacing = runMax,
                    rule = MarginCollapseRule.TAKE_MAX,
                )
                continue
            }

            // 普通相邻非空块：双正取大；一正一负在容差内代数合并；双负取较大（较少负）一侧。
            val spacing = collapseNormal(upper.marginBottom, lower.marginTop)
            val rule = when {
                upper.marginBottom >= 0f && lower.marginTop >= 0f -> MarginCollapseRule.TAKE_MAX
                upper.marginBottom < 0f && lower.marginTop < 0f -> MarginCollapseRule.TAKE_MAX
                else -> MarginCollapseRule.ADD_SUM
            }
            pairs += MarginCollapsePair(
                upperKey = upper.key,
                lowerKey = lower.key,
                collapsedSpacing = spacing,
                rule = rule,
            )
        }

        // 单对间距超上限闸：任一合并间距越界即整块拒绝，不在内核按比例压缩放行。
        val overLimit = pairs.firstOrNull {
            it.collapsedSpacing > MarginCollapseThresholds.PAIR_SPACING_LIMIT
        }
        if (overLimit != null) {
            return reject(
                events,
                reason = "相邻对「${overLimit.upperKey} → ${overLimit.lowerKey}」间距 " +
                    "${overLimit.collapsedSpacing} 超上限 " +
                    "${MarginCollapseThresholds.PAIR_SPACING_LIMIT}；须上层收窄外边距",
                reasonCode = MarginCollapseRejectReason.PAIR_SPACING_EXCEEDS_LIMIT,
                offendingKey = overLimit.upperKey,
            )
        }

        // 稳定序：按上行键、下行键升序；不依赖输入哈希遍历序，同表重复判决序一致。
        val orderedPairs = pairs.sortedWith(
            compareBy({ it.upperKey }, { it.lowerKey }),
        )
        orderedPairs.forEach { pair -> events += MarginCollapseEvent.PairEvaluated(pair) }

        val totalHeight = blocks.first().marginTop +
            orderedPairs.sumOf { it.collapsedSpacing.toDouble() }.toFloat() +
            blocks.last().marginBottom

        val state = MarginCollapseState.Decided(
            pairs = orderedPairs,
            totalStackHeight = totalHeight,
        )
        events += MarginCollapseEvent.DecisionRecorded(state)
        return CollapseOutcome(state, events)
    }

    /**
     * 普通相邻非空块外边距合并：双正 / 双负取较大一侧；一正一负取正边与负边代数和。
     *
     * @param upperBottom 上行块下外边距。
     * @param lowerTop 下行块上外边距。
     */
    private fun collapseNormal(upperBottom: Float, lowerTop: Float): Float = when {
        upperBottom >= 0f && lowerTop >= 0f -> maxOf(upperBottom, lowerTop)
        upperBottom < 0f && lowerTop < 0f -> maxOf(upperBottom, lowerTop)
        else -> maxOf(upperBottom, lowerTop) + minOf(upperBottom, lowerTop)
    }

    /** 找出长度 ≥ [minRun] 的首个连续空块串下标区间；无则返回 null。 */
    private fun findEmptyRun(
        blocks: List<MarginCollapseBlock>,
        minRun: Int,
    ): Pair<Int, Int>? {
        var start = -1
        blocks.forEachIndexed { index, block ->
            when {
                block.empty && start < 0 -> start = index
                !block.empty && start >= 0 -> {
                    if (index - start >= minRun) return start to index - 1
                    start = -1
                }
            }
        }
        if (start >= 0 && blocks.size - start >= minRun) return start to blocks.size - 1
        return null
    }

    /**
     * 空块串塌陷表：下标 → 该下标所属串（含两侧贴住的非空块边距）的最大外边距；
     * 串边界下标也登记同一最大值，供贴串边界对取数。
     */
    private fun emptyRunMaxMap(blocks: List<MarginCollapseBlock>): Map<Int, Float> {
        val result = mutableMapOf<Int, Float>()
        var start = -1
        blocks.forEachIndexed { index, block ->
            val endsRun = !block.empty && start >= 0
            if (block.empty && start < 0) start = index
            if (endsRun) {
                val end = index - 1
                val max = runMax(blocks, start, end)
                for (k in start..end) result[k] = max
                start = -1
            }
        }
        if (start >= 0) {
            val max = runMax(blocks, start, blocks.size - 1)
            for (k in start..blocks.size - 1) result[k] = max
        }
        return result
    }

    /** 计算一段空块串涉及的全部外边距（两侧贴住块 + 串内上下边距）的最大值。 */
    private fun runMax(blocks: List<MarginCollapseBlock>, start: Int, end: Int): Float {
        val margins = mutableListOf<Float>()
        if (start > 0) margins += blocks[start - 1].marginBottom
        for (k in start..end) {
            margins += blocks[k].marginTop
            margins += blocks[k].marginBottom
        }
        if (end < blocks.size - 1) margins += blocks[end + 1].marginTop
        return margins.max()
    }

    /** 拒绝分支统一出口：落封闭 sealed 状态并记决策事件。 */
    private fun reject(
        events: MutableList<MarginCollapseEvent>,
        reason: String,
        reasonCode: MarginCollapseRejectReason,
        offendingKey: String,
    ): CollapseOutcome {
        val state = MarginCollapseState.Rejected(
            reason = reason,
            reasonCode = reasonCode,
            offendingKey = offendingKey,
        )
        events += MarginCollapseEvent.DecisionRecorded(state)
        return CollapseOutcome(state, events)
    }
}
