package io.legado.app.core.a11y.deepen.focus

/**
 * 焦点顺序纯计算内核：按阅读序档位与视觉位置生成确定性焦点链，跳过不可聚焦项，
 * 首尾成环并留痕。
 *
 * 为什么是纯对象：不读系统钟、不引平台焦点 API；同一份输入两次调用链序逐字一致，
 * 离线可重放、测试可固定断言。排序多重键兜底，杜绝坐标相同 / 标识相同时顺序随哈希漂移。
 */
object FocusOrderPlanner {

    /** 空链原因：过滤后无任何可聚焦节点。 */
    const val REASON_EMPTY: String = "过滤后无可聚焦节点"

    /** 成环原因：末项下一焦点回绕首项，焦点链闭合。 */
    private const val REASON_RING_CLOSED: String = "末项之后回绕首项，焦点链成环"

    /**
     * 规划入口：跳过不可聚焦项 → 确定性排序 → 成环留痕。
     *
     * 规则：先按阅读序档位升序；同层按 x 再 y；仍并列按 id 字典序；最后按入参序号兜底。
     * 不可聚焦项整项跳过，不报错、不补默认节点。
     *
     * @param nodes 候选节点序列；空表 / 全不可聚焦返回 [FocusChainResult.EmptyChain]。
     * @param nowMs 规划时刻（毫秒，入参化，禁读系统钟）。
     */
    fun plan(nodes: List<FocusNode>, nowMs: Long): FocusChainResult {
        // 跳过不可聚焦项：装饰 / 禁用 / 不可见节点不进链；空链时锚点不闭合。
        val normalized = nodes.mapIndexedNotNull { index, node ->
            if (!node.focusable) return@mapIndexedNotNull null
            Normalized(
                node = node,
                inputIndex = index,
                id = node.id.trim().ifBlank { "节点${index + 1}" },
                x = normalizeCoord(node.x),
                y = normalizeCoord(node.y),
                label = node.label.trim().ifBlank { "焦点${index + 1}" },
            )
        }

        if (normalized.isEmpty()) {
            return FocusChainResult.EmptyChain(reason = REASON_EMPTY)
        }

        // 确定性排序：layer → x → y → id → 入参序号；多重键保证任意并列都有确定次序。
        val sorted = normalized.sortedWith(
            compareBy(
                { it.node.layer },
                { it.x },
                { it.y },
                { it.id },
                { it.inputIndex },
            ),
        )

        val entries = sorted.mapIndexed { seq, item ->
            FocusChainEntry(
                seq = seq,
                nodeId = item.id,
                layer = item.node.layer,
                x = item.x,
                y = item.y,
                label = item.label,
            )
        }

        // 成环锚点：读屏在末项之后回到首项；首末节点与回绕标记原样留痕，供回放对账。
        val anchor = Trace(
            firstNodeId = entries.first().nodeId,
            lastNodeId = entries.last().nodeId,
            wrapsToFirst = true,
            nowMs = nowMs,
            reason = REASON_RING_CLOSED,
        )
        return FocusChainResult.Ready(entries = entries, anchor = anchor)
    }

    /** 规划期内部归一化快照：坐标 / 标识 / 标签兜底后留存，输出后外部改不到。 */
    private class Normalized(
        val node: FocusNode,
        val inputIndex: Int,
        val id: String,
        val x: Float,
        val y: Float,
        val label: String,
    )

    /** 坐标兜底：NaN 与负值归 0；纯有限量才参与坐标比较。 */
    private fun normalizeCoord(v: Float): Float = if (v.isNaN() || v < 0f) 0f else v
}
