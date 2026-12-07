package io.legado.app.core.host.granaryblank

/**
 * 空态兜底汇总：类别分布、修复与未修复计数、正常占比。
 * 空清单返回零值确定对象；所有类别键位保留，便于六档刻度陈列。
 */
class GranaryBlankStats {

    /** 汇总入口：按类别落账，repaired 标记区分可修复与占位两类。 */
    fun summarize(results: List<GranaryBlankResult>): GranaryBlankSummary {
        val byKind = mutableMapOf<GranaryBlankKind, Int>()
        GranaryBlankKind.values().forEach { byKind[it] = 0 }
        var normal = 0
        var repaired = 0
        var unrepaired = 0

        for (item in results) {
            byKind[item.kind] = (byKind[item.kind] ?: 0) + 1
            when (item.kind) {
                GranaryBlankKind.NORMAL -> normal += 1
                else -> if (item.repaired) repaired += 1 else unrepaired += 1
            }
        }

        return GranaryBlankSummary(
            total = results.size,
            normal = normal,
            repaired = repaired,
            unrepaired = unrepaired,
            byKind = byKind.toMap()
        )
    }

    /** 指定类别的条数；空清单返回 0。 */
    fun countOf(results: List<GranaryBlankResult>, kind: GranaryBlankKind): Int {
        return results.count { it.kind == kind }
    }

    /** 修复率：已修复条数 / 总条数；空清单返回 0。 */
    fun repairRate(results: List<GranaryBlankResult>): Double {
        if (results.isEmpty()) return 0.0
        val repaired = results.count { it.repaired }
        return repaired.toDouble() / results.size
    }

    /** 正常率：无需兜底的条目占比；空清单返回 0。 */
    fun normalRate(results: List<GranaryBlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.kind == GranaryBlankKind.NORMAL }.toDouble() / results.size
    }

    /** 未修复占位条目清单：这些条目需人工返修，单独列出便于交接。 */
    fun unrepairedList(results: List<GranaryBlankResult>): List<GranaryBlankResult> {
        return results.filter { !it.repaired && it.kind != GranaryBlankKind.NORMAL }
    }

    /** 某类别的平均安全深度；无此类条目返回 0。 */
    fun avgSafeDepth(results: List<GranaryBlankResult>, kind: GranaryBlankKind): Double {
        val group = results.filter { it.kind == kind }
        if (group.isEmpty()) return 0.0
        return group.map { it.safeDepthMm }.average()
    }

    /** 是否存在未修复占位条目；空清单视为否。 */
    fun hasUnrepaired(results: List<GranaryBlankResult>): Boolean {
        return results.any { !it.repaired && it.kind != GranaryBlankKind.NORMAL }
    }
}
