package io.legado.app.core.host.glazeweight

import kotlin.math.abs

// 宿主层：条目校验 → 双权重打分 → 排序与贡献分解，纯函数输出四态状态。
// 为什么并列按批次号升序兜底：分数相同时名次必须确定，否则同输入两次排序可能翻转，破坏幂等。

/** 釉面等级归一上限：等级 0..100 折到 0..1 再进加权。 */
private const val GRADE_SCALE: Double = 100.0

/** 集中阈值：榜首占总分 60% 以上记分数集中。 */
private const val CONCENTRATED_THRESHOLD: Double = 60.0

/** 优质等级下限：85 分以上记优质。 */
private const val PRIME_GRADE: Double = 85.0

/** 合格等级下限：60 分以上记合格，以下记待整。 */
private const val PASS_GRADE: Double = 60.0

/** 均衡判定容差：成品率占比与等级占比之差 ≤ 此值记双项均衡。 */
private const val BALANCED_DELTA_MAX: Double = 10.0

/** 排序宿主：入口收条目列表、TopK 与权重方案，出口回 sealed 状态。 */
class GlazeWeightHost {

    /** 便捷重载：默认走均衡双权方案。 */
    fun evaluate(entries: List<GlazeWeightEntry>, topK: Int): GlazeWeightState {
        return evaluate(entries, topK, GlazeWeightScheme.DUAL_BALANCED)
    }

    /**
     * 主入口：先拦空列表与 TopK，再逐条校字段，全批合法后才打分排序。
     * 校验靠前先命中：任一条目非法即整条回传，不带病出排序表。
     */
    fun evaluate(
        entries: List<GlazeWeightEntry>,
        topK: Int,
        scheme: GlazeWeightScheme
    ): GlazeWeightState {
        if (entries.isEmpty()) {
            return GlazeWeightState.Empty
        }
        if (topK < 1) {
            return GlazeWeightState.Failed(GlazeWeightCode.BAD_TOPK, "TopK 必须不小于 1")
        }

        for (entry in entries) {
            val code = validate(entry)
            if (code != null) {
                return GlazeWeightState.Failed(code, "条目 ${entry.batchId} 未通过校验")
            }
        }

        val scored = scoreAll(entries, scheme)
        val stats = buildStats(entries, scored, topK, scheme)

        // 重复批次号不阻断排序，降级提示外部对账。
        if (stats.duplicateIdCount > 0) {
            return GlazeWeightState.Degraded(stats, "存在 ${stats.duplicateIdCount} 个重复批次号")
        }
        return GlazeWeightState.Ready(stats)
    }

    /** 逐条字段校验：返回错误码或 null；顺序为 号→成品率→等级→件数。 */
    private fun validate(entry: GlazeWeightEntry): GlazeWeightCode? {
        if (entry.batchId.trim().isEmpty()) {
            return GlazeWeightCode.BAD_ID
        }
        if (!entry.yield.isFinite() || entry.yield < 0.0 || entry.yield > 1.0) {
            return GlazeWeightCode.BAD_YIELD
        }
        if (!entry.grade.isFinite() || entry.grade < 0.0 || entry.grade > GRADE_SCALE) {
            return GlazeWeightCode.BAD_GRADE
        }
        if (entry.count < 0) {
            return GlazeWeightCode.BAD_COUNT
        }
        return null
    }

    /** 打中间分：成品率段与等级段分开记账，便于行级贡献分解。 */
    private fun scoreAll(
        entries: List<GlazeWeightEntry>,
        scheme: GlazeWeightScheme
    ): List<Scored> {
        return entries.map { entry ->
            val gradeNorm = entry.grade / GRADE_SCALE
            val yieldPart = entry.count * scheme.yieldWeight * entry.yield
            val gradePart = entry.count * scheme.gradeWeight * gradeNorm
            Scored(
                batchId = entry.batchId,
                count = entry.count,
                yield = entry.yield,
                grade = entry.grade,
                yieldPart = yieldPart,
                gradePart = gradePart,
                score = yieldPart + gradePart
            )
        }
    }

    /** 组装快照：排序、TopK 截断、占比分摊与汇总量一次算齐。 */
    private fun buildStats(
        entries: List<GlazeWeightEntry>,
        scored: List<Scored>,
        topK: Int,
        scheme: GlazeWeightScheme
    ): GlazeWeightStats {
        // 分数降序，并列按批次号字典序升序，保证结果可复现。
        val ordered = scored.sortedWith(
            compareByDescending<Scored> { it.score }.thenBy { it.batchId }
        )
        val totalScore = ordered.sumOf { it.score }
        val totalCount = entries.sumOf { it.count }
        val zeroScoreCount = ordered.count { it.score == 0.0 }
        val duplicateIdCount = entries.size - entries.map { it.batchId }.toSet().size

        val averageYield = entries.sumOf { it.yield } / entries.size
        val averageGrade = entries.sumOf { it.grade } / entries.size
        val yieldGrand = ordered.sumOf { it.yieldPart }
        val gradeGrand = ordered.sumOf { it.gradePart }

        // 成色计数按等级分档，与行内 tierLabel 同一套阈值，避免两处口径不一。
        val primeCount = entries.count { it.grade >= PRIME_GRADE }
        val passCount = entries.count { it.grade >= PASS_GRADE && it.grade < PRIME_GRADE }
        val reworkCount = entries.count { it.grade < PASS_GRADE }
        val scoreSpread = if (ordered.isNotEmpty()) ordered[0].score - ordered.last().score else 0.0
        val leaderGap = if (ordered.size >= 2) ordered[0].score - ordered[1].score else 0.0
        val yieldGrandShare = if (totalScore > 0.0) yieldGrand / totalScore * 100.0 else 0.0
        val gradeGrandShare = if (totalScore > 0.0) gradeGrand / totalScore * 100.0 else 0.0
        val weightNote = if (scheme.yieldWeight >= scheme.gradeWeight) "成品率主导" else "等级主导"
        val averageCount = if (entries.size > 0) totalCount.toDouble() / entries.size else 0.0
        val balancedContrib = abs(yieldGrandShare - gradeGrandShare) <= BALANCED_DELTA_MAX

        val limit = if (topK > ordered.size) ordered.size else topK
        val rows = ordered.take(limit).mapIndexed { index, item ->
            val totalShare = if (totalScore > 0.0) item.score / totalScore * 100.0 else 0.0
            val yieldShare = if (item.score > 0.0) item.yieldPart / item.score else 0.0
            val gradeShare = if (item.score > 0.0) item.gradePart / item.score else 0.0
            val countShare = if (totalCount > 0) item.count.toDouble() / totalCount * 100.0 else 0.0
            GlazeWeightRow(
                rank = index + 1,
                batchId = item.batchId,
                count = item.count,
                score = item.score,
                yieldPart = item.yieldPart,
                gradePart = item.gradePart,
                yieldShare = yieldShare,
                gradeShare = gradeShare,
                totalShare = totalShare,
                countShare = countShare,
                tierLabel = rowTier(item.grade).label
            )
        }

        val topShare = if (totalScore > 0.0 && rows.isNotEmpty()) {
            rows[0].score / totalScore * 100.0
        } else {
            0.0
        }
        val leaderUnique = ordered.size >= 2 && ordered[0].score > ordered[1].score
        val averageScore = if (entries.size > 0) totalScore / entries.size else 0.0

        return GlazeWeightStats(
            code = GlazeWeightCode.READY,
            schemeLabel = scheme.label,
            entryCount = entries.size,
            topK = topK,
            totalCount = totalCount,
            totalScore = totalScore,
            averageScore = averageScore,
            averageYield = averageYield,
            averageGrade = averageGrade,
            yieldGrandContrib = yieldGrand,
            gradeGrandContrib = gradeGrand,
            topSharePercent = topShare,
            concentrated = topShare >= CONCENTRATED_THRESHOLD,
            zeroScoreCount = zeroScoreCount,
            duplicateIdCount = duplicateIdCount,
            leaderUnique = leaderUnique,
            primeCount = primeCount,
            passCount = passCount,
            reworkCount = reworkCount,
            scoreSpread = scoreSpread,
            leaderGap = leaderGap,
            yieldGrandShare = yieldGrandShare,
            gradeGrandShare = gradeGrandShare,
            weightNote = weightNote,
            averageCount = averageCount,
            balancedContrib = balancedContrib,
            rows = rows
        )
    }

    /** 成色分级：按釉面等级三档，阈值写死在常量里。 */
    private fun rowTier(grade: Double): GlazeRowTier = when {
        grade >= PRIME_GRADE -> GlazeRowTier.PRIME
        grade >= PASS_GRADE -> GlazeRowTier.PASS
        else -> GlazeRowTier.REWORK
    }

    /** 中间打分件：只在 Host 内部流转，不外露给调用方。 */
    private data class Scored(
        val batchId: String,
        val count: Int,
        val yield: Double,
        val grade: Double,
        val yieldPart: Double,
        val gradePart: Double,
        val score: Double
    )
}
