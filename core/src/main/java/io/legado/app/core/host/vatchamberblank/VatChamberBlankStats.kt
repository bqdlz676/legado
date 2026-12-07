package io.legado.app.core.host.vatchamberblank

/**
 * 兜底场景累计统计：处理条数、降级条数、一次入档条数、边界全过条数、分场景计数。
 * 为什么用 data class：统计件不手写 copy/equals/hashCode，由编译器生成；Map 计数随 data class 一并比对。
 */
data class VatChamberBlankStats(
    val processedCount: Int,
    val degradedCount: Int,
    val cleanCount: Int,
    val fullBoundsCount: Int,
    val byKind: Map<BlankKind, Int>
) {

    /** 快照：统计对象即不可变状态，snapshot 原样返回供上层留档。 */
    fun snapshot(): VatChamberBlankStats = this

    /**
     * 累计一条兜底结果，返回新统计对象。
     * 为什么分场景计数单列：六种兜底各自发生率不同，单列后可直接看出哪类坏输入最常出现。
     * 为什么 fullBounds 单列：归一化后边界复核全过的条数，是兜底口径是否守住的直接证据。
     */
    fun apply(result: BlankResult): VatChamberBlankStats {
        val nextProcessed = processedCount + 1
        val nextDegraded = degradedCount + if (result.degraded) 1 else 0
        val nextClean = nextProcessed - nextDegraded
        val nextFullBounds = fullBoundsCount + if (result.report.fieldCount == 4) 1 else 0
        val nextMap = byKind.toMutableMap()
        nextMap[result.kind] = (nextMap[result.kind] ?: 0) + 1
        return VatChamberBlankStats(
            processedCount = nextProcessed,
            degradedCount = nextDegraded,
            cleanCount = nextClean,
            fullBoundsCount = nextFullBounds,
            byKind = nextMap
        )
    }

    companion object {
        /** 空态统计：尚无任何兜底记录，计数为零、分场景为空表。 */
        val Empty = VatChamberBlankStats(0, 0, 0, 0, emptyMap())
    }
}
