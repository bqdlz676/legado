package io.legado.app.core.a11yspeak.focusorder

/**
 * 朗读焦点链规划纯计算内核：过滤不可聚焦项 → 同 id 去重 → 跨栏阅读序排序 → 留痕。
 *
 * 为什么是纯对象：不读系统钟、不接平台焦点 API；同一份输入两次调用链序逐字一致。
 * 本件与既有 `a11y.deepen.focus`、`a11y.focus` 各包按 FQN 隔离，互不 import。
 */
object SpeakFocusPlanner {

    /** 空链原因：过滤后无任何可聚焦节点。 */
    const val REASON_EMPTY: String = "过滤后无可聚焦节点"

    /** 规划后的一个焦点位（不可变）。 */
    data class PlannedFocus(
        val seq: Int,
        val item: FocusItem,
        val column: Int,
        val row: Int,
    )

    /** 规划封闭结果：就绪 / 空链两态互斥，禁 `null`。 */
    sealed class PlanResult {

        /** 就绪：有序焦点链 + 规划留痕。 */
        data class Ready(
            val ordered: List<PlannedFocus>,
            val trace: FocusOrderTrace,
        ) : PlanResult()

        /** 空链：无可聚焦节点，上层须先回传页面内容。 */
        data class EmptyChain(val reason: String) : PlanResult()
    }

    /**
     * 规划留痕载体：首末锚点、跳过与去重计数、时刻入参，供回放对账。
     *
     * @param firstId 链首焦点 id；空链为空串。
     * @param lastId 链尾焦点 id；空链为空串。
     * @param skippedUnfocusable 不可聚焦被跳过的项数。
     * @param duplicateSkipped 同 id 重复被去重的项数。
     * @param nowMs 本次规划时刻（毫秒，入参化，禁读系统钟）。
     * @param reason 判定分支一句话说明。
     */
    data class FocusOrderTrace(
        val firstId: String,
        val lastId: String,
        val skippedUnfocusable: Int,
        val duplicateSkipped: Int,
        val nowMs: Long,
        val reason: String,
    )

    /**
     * 规划入口。
     *
     * 规则：不可聚焦项整项跳过；同 id 只保留首条；余下项交 [CrossColumnOrder.order]
     * 出确定性链序；空链时锚点不闭合、首末 id 留空串。
     *
     * @param items 候选焦点项序列。
     * @param nowMs 规划时刻（毫秒，入参化，禁读系统钟）。
     */
    fun plan(items: List<FocusItem>, nowMs: Long): PlanResult {
        // 第一道闸：不可聚焦项不进候选；跳过计数留痕。
        val focusable = items.filter { it.focusable }
        val skippedUnfocusable = items.size - focusable.size

        // 第二道闸：同 id 去重，只保留首条；空白 id 按入参序号兜底成唯一键。
        val seen = mutableSetOf<String>()
        val retained = mutableListOf<FocusItem>()
        var duplicateSkipped = 0
        focusable.forEachIndexed { index, item ->
            val key = item.id.trim().ifBlank { "焦点${index + 1}" }
            if (seen.add(key)) retained += item else duplicateSkipped += 1
        }

        if (retained.isEmpty()) {
            return PlanResult.EmptyChain(reason = REASON_EMPTY)
        }

        val ordered = CrossColumnOrder.order(retained)
        val planned = ordered.map { entry ->
            PlannedFocus(seq = entry.seq, item = entry.item, column = entry.column, row = entry.row)
        }

        val trace = FocusOrderTrace(
            firstId = planned.first().item.id,
            lastId = planned.last().item.id,
            skippedUnfocusable = skippedUnfocusable,
            duplicateSkipped = duplicateSkipped,
            nowMs = nowMs,
            reason = "焦点链规划就绪",
        )
        return PlanResult.Ready(ordered = planned, trace = trace)
    }
}
