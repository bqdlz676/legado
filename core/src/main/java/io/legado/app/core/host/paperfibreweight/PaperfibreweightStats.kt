package io.legado.app.core.host.paperfibreweight

/**
 * 纸样排序批量统计：平均分、头名、整体墨量占比与上榜条数。
 * 统计层只读排序结果，不回改榜单，重复汇总幂等。
 */
class PaperfibreweightStats {

    /** 批量报告：样数、平均总分、头名编号、整体墨量分量、整体纤维分量、整体墨量占比。 */
    data class PaperfibreStatsReport(
        val sampleCount: Int,
        val avgScore: Double,
        val topSampleId: String,
        val totalInkPart: Double,
        val totalFibrePart: Double,
        val overallInkShare: Double,
        val overallFibreShare: Double,
        val scoreSpread: Double,
        val topKSize: Int
    )

    /** 空报告定标：空榜时计数归零、头名留空文案，分量与占比记 0.0。 */
    private fun emptyReport(): PaperfibreStatsReport {
        return PaperfibreStatsReport(
            sampleCount = 0,
            avgScore = 0.0,
            topSampleId = "无上榜",
            totalInkPart = 0.0,
            totalFibrePart = 0.0,
            overallInkShare = 0.0,
            overallFibreShare = 0.0,
            scoreSpread = 0.0,
            topKSize = 0
        )
    }

    /** 主汇总入口：榜单为空直接回落空报告；否则按条目累加分量并求均分。 */
    fun summarize(result: PaperfibreRankResult): PaperfibreStatsReport {
        if (result.entries.isEmpty()) {
            return emptyReport()
        }
        val avgScore = result.entries.map { it.score }.average()
        val topSampleId = result.entries.firstOrNull()?.sampleId ?: "无上榜"
        val totalInkPart = result.entries.sumOf { it.inkPart }
        val totalFibrePart = result.entries.sumOf { it.fibrePart }
        val overallShare = overallInkShare(totalInkPart, totalFibrePart)
        val spread = scoreSpread(result.entries)
        return PaperfibreStatsReport(
            sampleCount = result.entries.size,
            avgScore = avgScore,
            topSampleId = topSampleId,
            totalInkPart = totalInkPart,
            totalFibrePart = totalFibrePart,
            overallInkShare = overallShare,
            overallFibreShare = 1.0 - overallShare,
            scoreSpread = spread,
            topKSize = result.topK.size
        )
    }

    /** 整体墨量占比：墨量总量除以分量总和；分量全零时记 0.0，避免除零。 */
    fun overallInkShare(inkTotal: Double, fibreTotal: Double): Double {
        val total = inkTotal + fibreTotal
        if (total <= 0.0) {
            return 0.0
        }
        return inkTotal / total
    }

    /** 分差跨度：榜首分减去榜尾分；空榜或单条返 0.0，反映榜单拉开程度。 */
    fun scoreSpread(entries: List<RankedEntry>): Double {
        if (entries.size <= 1) {
            return 0.0
        }
        val top = entries.maxOf { it.score }
        val bottom = entries.minOf { it.score }
        return top - bottom
    }

    /** 平均总分单独取数：空榜回落 0.0。 */
    fun averageScore(result: PaperfibreRankResult): Double {
        if (result.entries.isEmpty()) {
            return 0.0
        }
        return result.entries.map { it.score }.average()
    }

    /** 头名编号：空榜回落固定文案，不返 null。 */
    fun topSample(result: PaperfibreRankResult): String {
        return result.entries.firstOrNull()?.sampleId ?: "无上榜"
    }

    /** 榜尾总分：末位条目分数；空榜回落 0.0，供分差跨度反查对照。 */
    fun lowestScore(result: PaperfibreRankResult): Double {
        return result.entries.minOfOrNull { it.score } ?: 0.0
    }

    /** 榜首总分：首位条目分数；空榜回落 0.0，与榜尾成对取数。 */
    fun highestScore(result: PaperfibreRankResult): Double {
        return result.entries.maxOfOrNull { it.score } ?: 0.0
    }

    /** 上榜编号序列：按名次导出编号清单，供上层列表直接渲染。 */
    fun rankedIds(result: PaperfibreRankResult): List<String> {
        return result.entries.map { it.sampleId }
    }

    /** 合格条数：总分不低于定标线的条目数；供推荐榜口径核对淘汰比例。 */
    fun passingCount(result: PaperfibreRankResult): Int {
        return result.entries.count { it.score >= PaperfibreRef.PASS_SCORE }
    }

    /** 合格条目清单：按原名次导出达标线的条目，上层推荐区直接取用。 */
    fun passingEntries(result: PaperfibreRankResult): List<RankedEntry> {
        return result.entries.filter { it.score >= PaperfibreRef.PASS_SCORE }
    }

    /** 分量核对：每条目墨量加分片应等于总分；供测试反查分解口径是否自洽。 */
    fun partsMatchScore(entry: RankedEntry): Boolean {
        val recomposed = entry.inkPart + entry.fibrePart
        return kotlin.math.abs(recomposed - entry.score) <= 1e-9
    }

    /** 幂等校验：同一榜单汇总两次报告相等；统计层无可变状态。 */
    fun idempotent(result: PaperfibreRankResult): Boolean {
        return summarize(result) == summarize(result)
    }
}
