package io.legado.app.core.host.moldbreakblank

/** 兜底批量统计：六类各自计数、修回条数、健全性通过条数。 */
data class BlankStats(
    val total: Int,
    val recoveredCount: Int,
    val sanityPassCount: Int,
    val byKind: Map<BlankKind, Int>,
    val averagePowder: Double,
    val averageMinutes: Double
)

/** 统计器：空列表返回全零；所有均值分母为零时记零，不抛异常。 */
class MoldBreakBlankStats {

    private val host = MoldBreakBlankHost()

    fun summarize(results: List<BlankResult>): BlankStats {
        val total = results.size
        if (total == 0) {
            return BlankStats(
                total = 0,
                recoveredCount = 0,
                sanityPassCount = 0,
                byKind = emptyMap(),
                averagePowder = 0.0,
                averageMinutes = 0.0
            )
        }

        val byKind = HashMap<BlankKind, Int>()
        var recovered = 0
        var sanityPass = 0
        var powderSum = 0.0
        var minutesSum = 0.0

        for (r in results) {
            byKind[r.kind] = (byKind[r.kind] ?: 0) + 1
            if (r.recovered) recovered += 1
            if (host.sanityCheck(r)) sanityPass += 1
            powderSum += r.powderGrams
            minutesSum += r.burnMinutes
        }

        return BlankStats(
            total = total,
            recoveredCount = recovered,
            sanityPassCount = sanityPass,
            byKind = byKind,
            averagePowder = powderSum / total,
            averageMinutes = minutesSum / total
        )
    }

    /** 六类样例一次统计：回归用例直接对照各类是否各占一条。 */
    fun summarizeAllSix(): BlankStats = summarize(host.allSix())

    /** 修回率：坏值被钳位/替换成功的条目占比；空列表记零。 */
    fun recoveredRate(results: List<BlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.recovered }.toDouble() / results.size
    }

    /** 健全通过率：与 sanityCheck 逐条对应；统计层不再重复实现数值规则。 */
    fun sanityPassRate(results: List<BlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { host.sanityCheck(it) }.toDouble() / results.size
    }

    /** 指定类别计数：上层按类复盘兜底触发频率。 */
    fun countByKind(results: List<BlankResult>, kind: BlankKind): Int =
        results.count { it.kind == kind }

    /** 严重度归集：空态 / 可修回 / 安全兜底三档各计条数，供复盘坏值构成。 */
    fun severityBreakdown(results: List<BlankResult>): Map<DefectSeverity, Int> {
        val bucket = HashMap<DefectSeverity, Int>()
        for (r in results) {
            val severity = host.severityOf(r.kind)
            bucket[severity] = (bucket[severity] ?: 0) + 1
        }
        return bucket
    }

    /** 可修回占比：钳位类坏值在全部兜底数中的比例；空列表记零。 */
    fun recoverableRate(results: List<BlankResult>): Double {
        if (results.isEmpty()) return 0.0
        val recoverable = results.count { host.severityOf(it.kind) == DefectSeverity.RECOVERABLE }
        return recoverable.toDouble() / results.size
    }
}
