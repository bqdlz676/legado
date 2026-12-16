package io.legado.app.core.text.layout.style

/**
 * 层叠解析统计：解析次数、各作用域生效字段数、冲突次数、钳制次数。
 *
 * 〔为什么统计只读快照〕统计用于看板与回归对账，不回写层叠或解析裁决；累加由调用方持有
 * 的快照逐次 record，统计器自身不存可变状态。
 */
data class StyleStats(
    val parseCount: Int,
    /** 各作用域最终生效字段数；未出现在表中的作用域记 0。 */
    val sourceFieldCounts: Map<StyleScope, Int>,
    val conflictCount: Int,
    val clampedCount: Int,
) {
    companion object {
        /** 空统计：零次解析，全作用域零字段。 */
        val Empty: StyleStats = StyleStats(0, emptyMap(), 0, 0)

        /** 在既有快照上叠加一次解析结果；返回新快照，不改入参。 */
        fun record(
            accum: StyleStats,
            cascaded: CascadedStyle,
            resolved: ResolvedStyle,
        ): StyleStats {
            val counts = accum.sourceFieldCounts.toMutableMap()
            for (scope in cascaded.sources.values) {
                counts[scope] = (counts[scope] ?: 0) + 1
            }
            return StyleStats(
                parseCount = accum.parseCount + 1,
                sourceFieldCounts = counts,
                conflictCount = accum.conflictCount + cascaded.conflictCount,
                clampedCount = accum.clampedCount + resolved.clamped.size,
            )
        }

        /** 汇总一批解析结果；空列表给全零统计，不抛空指针。 */
        fun summarize(results: List<Pair<CascadedStyle, ResolvedStyle>>): StyleStats {
            var acc = Empty
            for ((cascaded, resolved) in results) {
                acc = record(acc, cascaded, resolved)
            }
            return acc
        }
    }
}
