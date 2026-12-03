package io.legado.app.ui.highlight

/**
 * 同一高亮跨页片段合并器：纯函数、零平台依赖，只做边界裁决、页码归一、连续性核对与首尾直拼。
 *
 * 为什么存在：一条高亮翻页后被切成多页片段，导出 / 摘录 / 展示前需要一处可单测的中立规则，
 * 判断这些片段是否属于连续跨页的同一段；把「前置校验 → 确定性定序 → 跨度核对 → 连续性核对
 * → 直拼出段」从 ViewModel 抽成无状态纯函数，同一输入两次调用逐字段一致，不读时钟、不抛
 * 运行时异常、不就地改动入参列表，可在单测里逐分支推演。
 *
 * 〔合并口径〕
 * - 片段集为空 → [CrossPageRejectReason.EMPTY_FRAGMENTS]，不按空串兜底；
 * - 页码 ≤ 0 → [CrossPageRejectReason.PAGE_NON_POSITIVE]；
 * - 段内偏移为负或终点 < 起点 → [CrossPageRejectReason.OFFSET_REVERSED]；
 * - 条数超 [CrossPageHighlightLimits.MAX_FRAGMENT_COUNT] → [CrossPageRejectReason.FRAGMENT_OVER_LIMIT]，整批拒绝；
 * - 同页码出现多片 → [CrossPageRejectReason.DUPLICATE_PAGE]，不猜同页拼接；
 * - 闭区间跨度超 [CrossPageHighlightLimits.MAX_PAGE_SPAN] → [CrossPageRejectReason.PAGE_SPAN_OVER_LIMIT]；
 * - 归一后相邻页码连续 → [CrossPageHighlightState.Merged]，原文首尾直拼；
 * - 相邻页码不连续 → [CrossPageHighlightState.HasGap]，缺口页码逐条列出，不产出合并全文。
 *
 * 〔定序口径〕按页码、段内起点、终点、原文字典序升序，稳定排序；同输入两次调用结果一致，
 * 不依赖输入原序或 hash 序。
 *
 * 〔纯度边界〕本件不接持久化、不碰排版引擎与视图对象；缺口页回填、落库与 UI 提示由外层接线。
 * 相邻批注区间合并归 core 域 AnnotationMerger，本件不引用其符号。
 */
object CrossPageHighlightMerger {

    /**
     * 事件入口：拆出事件携带的片段清单后走纯函数合并路径。
     *
     * @param event 待合并事件；只取其中片段清单，机器不持有可变状态。
     * @param fragmentLimit 片段条数上限；默认 [CrossPageHighlightLimits.MAX_FRAGMENT_COUNT]。
     * @param spanLimit 页码跨度上限；默认 [CrossPageHighlightLimits.MAX_PAGE_SPAN]。
     */
    fun transition(
        event: CrossPageHighlightEvent,
        fragmentLimit: Int = CrossPageHighlightLimits.MAX_FRAGMENT_COUNT,
        spanLimit: Int = CrossPageHighlightLimits.MAX_PAGE_SPAN,
    ): CrossPageHighlightState = when (event) {
        is CrossPageHighlightEvent.FragmentsProvided ->
            merge(event.fragments, fragmentLimit, spanLimit)
    }

    /**
     * 合并入口：前置校验 → 确定性定序 → 跨度核对 → 连续性核对 → 直拼出段。
     *
     * @param fragments 待合并片段（顺序任意，入口内按确定性键重排；不就地改动）。
     * @param fragmentLimit 片段条数上限；0 或负数由调用方保证为正整数，超限即拒绝。
     * @param spanLimit 页码跨度上限；超限即拒绝。
     */
    fun merge(
        fragments: List<HighlightPageFragment>,
        fragmentLimit: Int = CrossPageHighlightLimits.MAX_FRAGMENT_COUNT,
        spanLimit: Int = CrossPageHighlightLimits.MAX_PAGE_SPAN,
    ): CrossPageHighlightState {
        if (fragments.isEmpty()) {
            return rejected(CrossPageRejectReason.EMPTY_FRAGMENTS, "片段集为空，无可合并的页片段")
        }

        fragments.firstOrNull { it.page <= 0 }?.let { bad ->
            return rejected(
                CrossPageRejectReason.PAGE_NON_POSITIVE,
                "页码必须从 1 起始，收到第 ${bad.page} 页",
            )
        }

        fragments.firstOrNull { it.start < 0 || it.end < 0 || it.end < it.start }?.let { bad ->
            return rejected(
                CrossPageRejectReason.OFFSET_REVERSED,
                "第 ${bad.page} 页段内偏移非法：[${bad.start},${bad.end})",
            )
        }

        if (fragments.size > fragmentLimit) {
            return rejected(
                CrossPageRejectReason.FRAGMENT_OVER_LIMIT,
                "片段 ${fragments.size} 条超过上限 $fragmentLimit",
            )
        }

        duplicatePage(fragments)?.let { (page, count) ->
            return rejected(
                CrossPageRejectReason.DUPLICATE_PAGE,
                "第 $page 页出现 $count 条片段，同页多片不猜拼接",
            )
        }

        val ordered = fragments.sortedWith(
            compareBy({ it.page }, { it.start }, { it.end }, { it.text }),
        )
        val first = ordered.first().page
        val last = ordered.last().page
        val span = last - first + 1
        if (span > spanLimit) {
            return rejected(
                CrossPageRejectReason.PAGE_SPAN_OVER_LIMIT,
                "页码跨度 $span 页（$first–$last）超过上限 $spanLimit",
            )
        }

        val missing = collectMissingPages(ordered)
        if (missing.isNotEmpty()) {
            return CrossPageHighlightState.HasGap(
                missingPages = missing,
                orderedFragments = ordered,
                firstPage = first,
                lastPage = last,
            )
        }

        return CrossPageHighlightState.Merged(
            mergedText = ordered.joinToString("") { it.text },
            firstPage = first,
            lastPage = last,
            pageSpan = span,
            orderedFragments = ordered,
        )
    }

    /**
     * 同页多片核对：按页码归集，取最小重复页码与其条数；无重复返回 null。
     * 重复页码按升序选取，拒绝明细不依赖输入遍历次序。
     */
    private fun duplicatePage(
        fragments: List<HighlightPageFragment>,
    ): Pair<Int, Int>? = fragments
        .groupBy { it.page }
        .filter { (_, group) -> group.size > 1 }
        .minByOrNull { (page, _) -> page }
        ?.let { (page, group) -> page to group.size }

    /**
     * 连续性核对：相邻两页之间缺的整段页码逐条补入清单；清单升序、去重，缺口禁静默。
     */
    private fun collectMissingPages(ordered: List<HighlightPageFragment>): List<Int> {
        val missing = mutableListOf<Int>()
        for (index in 1 until ordered.size) {
            val prev = ordered[index - 1].page
            val next = ordered[index].page
            if (next != prev + 1) {
                missing += (prev + 1 until next).toList()
            }
        }
        return missing.toList()
    }

    /** 构造拒绝状态：原因码 + 人读明细，不回退默认合并结果。 */
    private fun rejected(
        reason: CrossPageRejectReason,
        detail: String,
    ): CrossPageHighlightState.Rejected =
        CrossPageHighlightState.Rejected(reason, detail)
}
