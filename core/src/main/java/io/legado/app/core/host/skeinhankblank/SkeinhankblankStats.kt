package io.legado.app.core.host.skeinhankblank

/**
 * 兜底结果汇总：六种类别各自计数、全零退化条目计数与兜底占比。
 * 空列表返回全零统计；六类键先置 0，保证台账遍历不缺桶。
 */

/** 汇总结果：perKind 六键齐全，zeroCount 为三项计量全零的条目数 */
data class BlankStats(
    val total: Int,
    val perKind: Map<BlankKind, Int>,
    val zeroCount: Int,
    val fallbackCount: Int,
    val normalCount: Int
)

class SkeinhankblankStats {

    /** 主入口：对兜底结果列表做分类汇总；入参为空时返回零值统计 */
    fun summarize(results: List<BlankResult>): BlankStats {
        if (results.isEmpty()) {
            return zeroStats()
        }

        val counter = mutableMapOf<BlankKind, Int>()
        for (kind in BlankKind.values()) {
            counter[kind] = 0
        }

        var zero = 0
        var fallback = 0
        var normal = 0

        for (result in results) {
            counter[result.kind] = (counter[result.kind] ?: 0) + 1
            if (result.errorCode != 0) {
                fallback++
            } else {
                normal++
            }
            // 三项计量全零视为全零退化条目；布量不计入，避免负布量钳零误判
            if (result.surfaceArea == 0.0 && result.doDemandGrams == 0.0 &&
                result.dyeableLength == 0.0
            ) {
                zero++
            }
        }

        return BlankStats(
            total = results.size,
            perKind = counter,
            zeroCount = zero,
            fallbackCount = fallback,
            normalCount = normal
        )
    }

    /** 单类计数反查：从汇总结果取某一兜底类别的条目数 */
    fun countOf(stats: BlankStats, kind: BlankKind): Int {
        return stats.perKind[kind] ?: 0
    }

    /** 兜底占比：触发兜底的条目占总数；总数为 0 时回 0，不做除法 */
    fun fallbackRatio(stats: BlankStats): Double {
        return if (stats.total > 0) stats.fallbackCount.toDouble() / stats.total else 0.0
    }

    /** 全零占比：全零退化条目 ÷ 总数；总数为 0 回 0 */
    fun zeroRatio(stats: BlankStats): Double {
        return if (stats.total > 0) stats.zeroCount.toDouble() / stats.total else 0.0
    }

    /** 类别清单反查：六种兜底类别，供表头与图例渲染 */
    fun kinds(): List<BlankKind> = BlankKind.values().toList()

    /** 正常占比：未触发兜底的条目 ÷ 总数；总数 0 回 0 */
    fun normalRatio(stats: BlankStats): Double {
        return if (stats.total > 0) stats.normalCount.toDouble() / stats.total else 0.0
    }

    /** 零值统计构造：六类计数均为 0，供空态与退化路径共用 */
    private fun zeroStats(): BlankStats {
        val empty = mutableMapOf<BlankKind, Int>()
        for (kind in BlankKind.values()) {
            empty[kind] = 0
        }
        return BlankStats(
            total = 0,
            perKind = empty,
            zeroCount = 0,
            fallbackCount = 0,
            normalCount = 0
        )
    }
}
