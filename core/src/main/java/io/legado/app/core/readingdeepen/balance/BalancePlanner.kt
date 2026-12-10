package io.legado.app.core.readingdeepen.balance

/**
 * 行长均衡规划器：容量约束内选断点使各行宽度方差最小；阅读顺序不变（纯 JVM 纯函数）。
 *
 * 为什么用方差而不是极差：方差同时惩罚偏长与偏短的行，极差只看首尾；同段多行排版
 * 追求整体观感齐整，方差口径与视觉均匀度更贴合。
 *
 * 等价变形：行数 k 固定、总宽 S 固定时，总体方差 = Σwi²/k - (S/k)²，最小化方差
 * 等价于最小化 Σwi²，故 DP 代价取行宽平方和。
 *
 * 顺序口径：断点只在字边界取，不重排、不换字；回执带 [BalancePlan.orderPreserved] 核对。
 */
object BalancePlanner {

    private const val INF = Double.MAX_VALUE

    /**
     * 规划均衡断点。
     *
     * 为什么收口在本入口：待排原文与容量只由上层注入，本入口不就地改写；DP 选点与
     * 兜底只随本入口推进，同输入重复规划结论一致。
     *
     * @param text 待排原文。
     * @param capacity 每行可排格数；单字超宽走极端窄宽兜底。
     * @param nowMs 调用方带入时间戳（毫秒）；本件不读系统钟。
     * @param targetLines 目标行数；null 时按容量下限取最少可排行数。
     */
    fun plan(text: String, capacity: Int, nowMs: Long, targetLines: Int? = null): BalancePlan {
        if (capacity <= 0) {
            return BalancePlan(
                slots = emptyList(),
                traces = listOf(BalanceTrace.InvalidParameter("容量必须为正")),
                variance = 0.0,
                targetLines = 0,
                fallback = false,
                orderPreserved = true,
                invalid = true,
                recordedAtMs = nowMs,
            )
        }
        if (text.isEmpty()) {
            return BalancePlan(
                slots = emptyList(),
                traces = emptyList(),
                variance = 0.0,
                targetLines = 0,
                fallback = false,
                orderPreserved = true,
                invalid = false,
                recordedAtMs = nowMs,
            )
        }

        val widths = IntArray(text.length) { CellWidth.of(text[it]) }
        val totalWidth = widths.sum()

        // 极端窄宽：单字宽都超过容量，退化为单字一行兜底，不再强行求均衡。
        if (widths.max() > capacity) {
            val slots = text.mapIndexed { i, ch -> LineSlot(ch.toString(), widths[i], i, i) }
            return BalancePlan(
                slots = slots,
                traces = listOf(BalanceTrace.NarrowFallback(slots.size)),
                variance = varianceOf(slots.map { it.width }),
                targetLines = slots.size,
                fallback = true,
                orderPreserved = slots.joinToString("") { it.text } == text,
                invalid = false,
                recordedAtMs = nowMs,
            )
        }

        val minLines = (totalWidth + capacity - 1) / capacity
        var k = targetLines ?: minLines
        if (k < 1) k = minLines
        if (k > text.length) k = text.length
        // 目标行数太少装不下总宽时压回容量下限；太多则按字数上限截。
        if (k * capacity < totalWidth) k = minLines

        val cuts = solveDp(text, widths, k, capacity)
        val slots = if (cuts.size == k - 1) buildSlots(text, widths, cuts) else greedySlots(text, widths, capacity)

        val traces = mutableListOf<BalanceTrace>()
        if (targetLines != null && targetLines > text.length) {
            traces += BalanceTrace.InsufficientText(targetLines, slots.size)
        }
        traces += BalanceTrace.VarianceChosen(slots.size, varianceOf(slots.map { it.width }))

        return BalancePlan(
            slots = slots,
            traces = traces,
            variance = varianceOf(slots.map { it.width }),
            targetLines = slots.size,
            fallback = false,
            orderPreserved = slots.joinToString("") { it.text } == text,
            invalid = false,
            recordedAtMs = nowMs,
        )
    }

    /** DP：前 i 字切 l 行的最小行宽平方和；back 记上一切点 j。 */
    private fun solveDp(text: String, widths: IntArray, k: Int, capacity: Int): List<Int> {
        val n = text.length
        val prefix = IntArray(n + 1)
        for (i in 1..n) prefix[i] = prefix[i - 1] + widths[i - 1]

        val dp = Array(k + 1) { DoubleArray(n + 1) { INF } }
        val back = Array(k + 1) { IntArray(n + 1) { -1 } }
        dp[0][0] = 0.0

        for (l in 1..k) {
            for (i in l..n) {
                var best = INF
                var bestCut = -1
                for (j in (l - 1) until i) {
                    if (dp[l - 1][j] == INF) continue
                    val lineWidth = prefix[i] - prefix[j]
                    if (lineWidth > capacity) continue
                    val cost = dp[l - 1][j] + lineWidth.toDouble() * lineWidth
                    if (cost < best) {
                        best = cost
                        bestCut = j
                    }
                }
                dp[l][i] = best
                back[l][i] = bestCut
            }
        }

        if (dp[k][n] == INF) return emptyList()

        // 回溯切点：首行起点固定为 0 不记切点，只需记 k-1 个行间边界。
        val cuts = mutableListOf<Int>()
        var i = n
        var l = k
        while (l > 1) {
            val j = back[l][i]
            if (j < 0) return emptyList()
            cuts += j
            i = j
            l--
        }
        cuts.reverse()
        return cuts
    }

    private fun buildSlots(text: String, widths: IntArray, cuts: List<Int>): List<LineSlot> {
        val bounds = listOf(0) + cuts + listOf(text.length)
        return bounds.zipWithNext().map { (from, to) ->
            val seg = text.substring(from, to)
            LineSlot(seg, CellWidth.of(seg), from, to - 1)
        }
    }

    /** DP 不可行时的贪心兜底：按容量顺序装满一行再切；不换序。 */
    private fun greedySlots(text: String, widths: IntArray, capacity: Int): List<LineSlot> {
        val slots = mutableListOf<LineSlot>()
        var start = 0
        var i = 0
        var width = 0
        while (i < text.length) {
            val w = widths[i]
            if (width + w > capacity && i > start) {
                slots += LineSlot(text.substring(start, i), width, start, i - 1)
                start = i
                width = 0
            }
            width += w
            i++
        }
        if (start < text.length) {
            slots += LineSlot(text.substring(start, text.length), width, start, text.length - 1)
        }
        return slots
    }

    /** 行宽总体方差；空表记 0。 */
    private fun varianceOf(widths: List<Int>): Double {
        if (widths.isEmpty()) return 0.0
        val mean = widths.average()
        return widths.sumOf { (it - mean) * (it - mean) } / widths.size
    }
}
