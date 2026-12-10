package io.legado.app.core.host.saltbrickweight

import kotlin.math.max
import kotlin.math.min

/**
 * 双权重排序宿主：归一化后加权打分，输出全量排行与 TopK；
 * 所有除法先判分母，非法批次返回空列表结果对象，不抛异常。
 */
class SaltbrickWeightHost {

    /**
     * 排序入口。
     * k 为 TopK 条数：k ≤ 0 切片为空；k 超列表长度取全量；
     * 并列时按 id 升序兜底，保证同一份输入两次排行完全一致。
     */
    fun rank(items: List<SaltpanYield>, scheme: WeightScheme, k: Int): RankResult {
        val code = validate(items)
        if (code != RANK_OK) {
            return RankResult(scheme, emptyList(), emptyList(), code, messageOf(code))
        }
        val maxYield = items.maxOf { it.yieldKg }
        val maxCycle = items.maxOf { it.cycleDays }
        val rawRows = items.map { item ->
            // 出盐归一：出盐越高越好，除以批次最大出盐；最大为零时全体记 0，不除零。
            val normYield = if (maxYield > 0.0) item.yieldKg / maxYield else 0.0
            // 周期归一：周期越短越好，(最大周期 − 本池周期)/最大周期；
            // 最大周期为零说明全池当天起盐，周期分全体记 0；结果钳在 0–1 防越界。
            val normCycle = if (maxCycle > 0.0) {
                min(1.0, max(0.0, (maxCycle - item.cycleDays) / maxCycle))
            } else {
                0.0
            }
            val composite = scheme.yieldWeight * normYield + scheme.cycleWeight * normCycle
            // 贡献分解：两段在综合分里各占多少；综合分为零时两段都记 0，不做零除。
            val yieldShare = if (composite > 0.0) scheme.yieldWeight * normYield / composite else 0.0
            val cycleShare = if (composite > 0.0) scheme.cycleWeight * normCycle / composite else 0.0
            RankRow(
                id = item.id,
                rawYield = item.yieldKg,
                rawCycle = item.cycleDays,
                normYield = normYield,
                normCycle = normCycle,
                composite = composite,
                yieldShare = yieldShare,
                cycleShare = cycleShare,
                rank = 0
            )
        }
        // 排序：综合分降序，并列按 id 升序；rank 在此之后按位次回填。
        val ordered = rawRows.sortedWith(
            compareByDescending<RankRow> { it.composite }.thenBy { it.id }
        )
        val rows = ordered.mapIndexed { index, row -> row.copy(rank = index + 1) }
        val safeK = min(max(0, k), rows.size)
        val topK = rows.take(safeK)
        return RankResult(scheme, rows, topK, RANK_OK, "排序完成")
    }

    /** 批次校验：空批次先挡，再查数值有效性，最后查负值；顺序与形制模块一致。 */
    private fun validate(items: List<SaltpanYield>): Int {
        if (items.isEmpty()) return RANK_EMPTY
        if (items.any { !isFinite(it.yieldKg) || !isFinite(it.cycleDays) }) return RANK_NUMERIC
        if (items.any { it.yieldKg < 0.0 || it.cycleDays < 0.0 }) return RANK_NEGATIVE
        return RANK_OK
    }

    /** 错误码转注记文案：判读以 code 为准。 */
    private fun messageOf(code: Int): String = when (code) {
        RANK_OK -> "排序完成"
        RANK_EMPTY -> "批次为空"
        RANK_NEGATIVE -> "出盐量或周期为负"
        RANK_NUMERIC -> "含 NaN 或无穷"
        else -> "未知错误"
    }

    /**
     * 单池两段占比和：正常情况下应等于 1；
     * 抽出来供测试与 Stats 复核，避免占比分解后两段加总偏离综合分。
     */
    fun shareSum(row: RankRow): Double = row.yieldShare + row.cycleShare

    /**
     * 分段绝对得分：出盐段 = 出盐权重 × 出盐归一，周期段 = 周期权重 × 周期归一；
     * 与占比不同，两段绝对值相加即综合分，归因时看哪一段绝对贡献更大。
     */
    fun segmentScores(row: RankRow, scheme: WeightScheme): SegmentScore {
        return SegmentScore(
            yieldSegment = scheme.yieldWeight * row.normYield,
            cycleSegment = scheme.cycleWeight * row.normCycle
        )
    }

    /** 综合分档位：≥0.7 靠前，≥0.4 中游，其余偏后；非法空批次不调用本方法。 */
    fun compositeBand(composite: Double): ScoreBand {
        return when {
            composite >= BAND_STRONG -> ScoreBand.STRONG
            composite >= BAND_MIDDLE -> ScoreBand.MIDDLE
            else -> ScoreBand.WEAK
        }
    }

    /** TopK 编号清单：按排行顺序取前 k；k 非法时回退全量编号。 */
    fun topIds(result: RankResult, k: Int): List<String> {
        if (result.errorCode != RANK_OK) return emptyList()
        val safeK = min(max(0, k), result.rows.size)
        return result.rows.take(safeK).map { it.id }
    }

    /** 综合分离差：榜首与榜尾综合分之差；只有一行时差记 0。 */
    fun scoreSpread(result: RankResult): Double {
        if (result.rows.size < 2) return 0.0
        val max = result.rows.maxOf { it.composite }
        val min = result.rows.minOf { it.composite }
        return max - min
    }

    /** 综合分中位数：偶数条取中间两位平均；空批次记 0。 */
    fun medianComposite(result: RankResult): Double {
        if (result.rows.isEmpty()) return 0.0
        val sorted = result.rows.map { it.composite }.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 分段主导：返回出盐段或周期段哪段绝对贡献更大；两段持平记周期段兜底，结果确定。 */
    fun dominantSegment(row: RankRow, scheme: WeightScheme): String {
        val seg = segmentScores(row, scheme)
        return if (seg.yieldSegment >= seg.cycleSegment) "出盐段" else "周期段"
    }

    /** 按综合分档位筛选排行行：供看板只看靠前池或只复盘偏后池。 */
    fun rowsByBand(result: RankResult, band: ScoreBand): List<RankRow> {
        return result.rows.filter { compositeBand(it.composite) == band }
    }

    /** 排行位次是否靠前：rank 落在前 k 名；k 非正记 false。 */
    fun isTopK(row: RankRow, k: Int): Boolean {
        if (k <= 0) return false
        return row.rank <= k
    }

    /** 有限性判断：NaN 与正负无穷都视为不可用。 */
    private fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()
}
