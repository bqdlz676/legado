package io.legado.app.ui.font

/**
 * 回退链指针图裁决纯函数状态机：沿「字体键 → 后备键」单向指针从起点前进，遇环 / 超深 / 非法表显式拒绝。
 *
 * 为什么存在：把「起点存在性 → 表内判重 → 自引用 → 逐跳成环 / 超深 / 悬空」的图结构规则从装配层抽成
 * 无状态纯函数：同一输入两次调用结论逐字段一致；不联网、不读时钟 / 随机源、不持有可变状态、不就地改动入参，
 * 普通 JVM 单测可逐分支推演。空后备视为终点正常收束；成环整链拒绝并回传最小环，不静默截断。
 *
 * 〔分域〕本件只做图结构判定：不选字（覆盖 / 命中率归 [FontFallbackMachine]）、不加载（归 [InkFontLoader]）、
 * 不装配注册表（归 [FontRegistry]）、不淘汰缓存（归 [FontCacheEvictor]）。
 */
object FallbackChainResolver {

    /**
     * 主入口：从 [startKey] 沿后备指针单向前进，裁决整条指针链。
     *
     * @param startKey 起点字体名义键；不在节点表内落 [FallbackChainState.Rejected.StartMissing]。
     * @param nodes 节点表；条数超上限 / 键重复 / 自引用先于走链校验。
     * @return 封闭裁决结论；不返回 `null`。
     */
    fun resolve(startKey: String, nodes: List<FallbackChainNode>): FallbackChainState {
        if (nodes.size > FallbackChainLimits.MAX_NODE_COUNT) {
            return FallbackChainState.Rejected.NodeCountExceeded(
                nodeCount = nodes.size,
                reason = "链节点数 ${nodes.size} 超上限 ${FallbackChainLimits.MAX_NODE_COUNT}；须上层收敛节点表",
            )
        }

        findDuplicateKey(nodes)?.let { duplicate ->
            return FallbackChainState.Rejected.DuplicateKey(
                key = duplicate,
                reason = "节点键重复：名义键 \"$duplicate\" 在表内出现多次；按名义键判重，须收敛为一条",
            )
        }

        findSelfReference(nodes)?.let { selfRef ->
            return FallbackChainState.Rejected.SelfReference(
                key = selfRef,
                reason = "自引用：节点 \"$selfRef\" 的后备键指向自身；属单节点环，须改挂真实后备或置空",
            )
        }

        val byKey = LinkedHashMap<String, FallbackChainNode>()
        nodes.forEach { byKey[it.key] = it }

        if (!byKey.containsKey(startKey)) {
            return FallbackChainState.Rejected.StartMissing(
                startKey = startKey,
                reason = "起点不存在：键 \"$startKey\" 不在节点表内；须上层先经注册表装入该节点",
            )
        }

        val path = mutableListOf<String>(startKey)
        val position = LinkedHashMap<String, Int>(mapOf(startKey to 0))

        while (true) {
            val current = path.last()
            val fallback = byKey.getValue(current).fallbackKey

            if (fallback == null) {
                return FallbackChainState.Resolved(
                    resolutionOrder = path.toList(),
                    depth = path.size - 1,
                )
            }

            if (!byKey.containsKey(fallback)) {
                return FallbackChainState.Rejected.DanglingTarget(
                    targetKey = fallback,
                    reason = "悬空指针：节点 \"$current\" 的后备键 \"$fallback\" 不在节点表内；须补登记或置空",
                )
            }

            position[fallback]?.let { firstIndex ->
                val cycle = path.subList(firstIndex, path.size).toList()
                return FallbackChainState.Rejected.CycleFound(
                    cycleKeys = cycle,
                    reason = "存在环：最小环 ${cycle.joinToString(" → ")} → $fallback；整链拒绝，不静默跳过环",
                )
            }

            val nextDepth = path.size
            if (nextDepth > FallbackChainLimits.MAX_DEPTH) {
                return FallbackChainState.Rejected.DepthExceeded(
                    depth = nextDepth,
                    reason = "深度超上限：下一跳将达 $nextDepth 跳，超上限 ${FallbackChainLimits.MAX_DEPTH}；须上层截断装配链",
                )
            }

            position[fallback] = path.size
            path += fallback
        }
    }

    // 表内重复名义键：返回首个重复键；无重复返回 null。判重按名义键，不按对象身份。
    private fun findDuplicateKey(nodes: List<FallbackChainNode>): String? {
        val seen = mutableSetOf<String>()
        for (node in nodes) {
            if (!seen.add(node.key)) return node.key
        }
        return null
    }

    // 自引用：后备键等于自身键；返回首个自引用键；无则返回 null。
    private fun findSelfReference(nodes: List<FallbackChainNode>): String? {
        for (node in nodes) {
            if (node.fallbackKey == node.key) return node.key
        }
        return null
    }
}
