package io.legado.app.core.host.latticeweight

import kotlin.math.min

// 宿主件：校验候选、双段打分、排序截断与贡献分解都收敛在这里。
// 只输出 State 与 Action；纯 JVM，无平台依赖。

/**
 * 窗位排序宿主。
 * 宿主保留当前榜单状态；复位动作回到空态。打分本身为纯函数，同一批候选复算幂等。
 */
class LatticeWeightHost {

    // 当前状态，初始为空态
    private var state: LatticeWeightState = LatticeWeightState.Idle

    /** 读取当前状态快照（不可变）。 */
    fun state(): LatticeWeightState = state

    /**
     * 动作入口：Rank 触发排序，Reset 回空态。
     * 分支两条语句以上加花括号。
     */
    fun act(action: LatticeWeightAction): LatticeWeightState {
        return when (action) {
            is LatticeWeightAction.Rank -> {
                state = rank(action.candidates, action.scheme, action.topK)
                state
            }
            LatticeWeightAction.Reset -> {
                state = LatticeWeightState.Idle
                state
            }
        }
    }

    /**
     * 对外排序入口：空列表与全非法走 Failed，其余返回 Ranked 报告。
     * 任何边界都不抛异常，非法候选计入 invalidCount 而不是中断榜单。
     */
    fun rank(
        candidates: List<LatticeWeightCandidate>,
        scheme: LatticeWeightScheme,
        topK: Int
    ): LatticeWeightState {
        val report = buildReport(candidates, scheme, topK)
        return when (report.err) {
            LatticeWeightErr.OK -> LatticeWeightState.Ranked(report)
            else -> LatticeWeightState.Failed(report.err)
        }
    }

    /**
     * 构造排序报告：拆分合法/非法 → 合法候选打分 → 降序排序 → 截断 TopK。
     * 为什么先拆分再打分：非法候选不参与归一化与排序，避免脏值拉偏总分；
     * 非法数量保留在报告里，供界面提示被忽略的条目。
     */
    fun buildReport(
        candidates: List<LatticeWeightCandidate>,
        scheme: LatticeWeightScheme,
        topK: Int
    ): LatticeWeightReport {
        if (candidates.isEmpty()) {
            return LatticeWeightReport(
                entries = emptyList(),
                scheme = scheme,
                requestedTopK = topK,
                validCount = 0,
                invalidCount = 0,
                err = LatticeWeightErr.EMPTY_CANDIDATES
            )
        }
        val valid = candidates.filter { isValid(it) }
        val invalid = candidates.size - valid.size
        if (valid.isEmpty()) {
            return LatticeWeightReport(
                entries = emptyList(),
                scheme = scheme,
                requestedTopK = topK,
                validCount = 0,
                invalidCount = invalid,
                err = LatticeWeightErr.NO_VALID
            )
        }
        val scored = valid.map { it to score(it, scheme) }
        val ordered = scored.sortedWith(
            compareByDescending<Pair<LatticeWeightCandidate, LatticeWeightBreakdown>> { it.second.total }
                .thenBy { it.first.id }
        )
        val limit = clampTopK(topK, ordered.size)
        val entries = ordered.take(limit).mapIndexed { index, pair ->
            LatticeWeightEntry(
                candidateId = pair.first.id,
                rank = index + 1,
                total = pair.second.total,
                breakdown = pair.second,
                schemeLabel = scheme.label
            )
        }
        return LatticeWeightReport(
            entries = entries,
            scheme = scheme,
            requestedTopK = topK,
            validCount = valid.size,
            invalidCount = invalid,
            err = LatticeWeightErr.OK
        )
    }

    /**
     * 候选合法性校验：遮蔽比须在 [0,1] 且非脏值；用材等级须在 1..5。
     * 为什么等级先归一再校验：等级越界没有物理含义，直接判非法比折算更安全。
     */
    fun isValid(candidate: LatticeWeightCandidate): Boolean {
        if (candidate.occlusion.isNaN() || candidate.occlusion.isInfinite()) {
            return false
        }
        if (candidate.occlusion < LatticeWeightConstants.OCCLUSION_MIN ||
            candidate.occlusion > LatticeWeightConstants.OCCLUSION_MAX
        ) {
            return false
        }
        if (candidate.materialGrade < LatticeWeightConstants.GRADE_MIN ||
            candidate.materialGrade > LatticeWeightConstants.GRADE_MAX
        ) {
            return false
        }
        return true
    }

    /**
     * 双段打分与贡献分解。
     * 口径：
     * 1. 遮蔽原始分 = 遮蔽比本身；
     * 2. 用材原始分 = (等级 - 1) / (5 - 1)，归一到 0..1；
     * 3. 两段分别乘方案权重得加权贡献；
     * 4. 份额 = 加权段 / 总分；总分为 0 时两段各记 0.5，避免除零。
     */
    fun score(
        candidate: LatticeWeightCandidate,
        scheme: LatticeWeightScheme
    ): LatticeWeightBreakdown {
        val occlusionScore = candidate.occlusion.coerceIn(0.0, 1.0)
        val materialScore = materialScore(candidate.materialGrade)
        val weightedOcclusion = scheme.occlusionWeight * occlusionScore
        val weightedMaterial = scheme.materialWeight * materialScore
        val total = weightedOcclusion + weightedMaterial
        val occlusionShare = if (total > 0.0) weightedOcclusion / total else 0.5
        val materialShare = 1.0 - occlusionShare
        return LatticeWeightBreakdown(
            occlusionScore = occlusionScore,
            materialScore = materialScore,
            weightedOcclusion = weightedOcclusion,
            weightedMaterial = weightedMaterial,
            occlusionShare = occlusionShare,
            materialShare = materialShare,
            total = total
        )
    }

    /** 用材等级归一化：1 级得 0 分，5 级得满分，线性插值。 */
    fun materialScore(grade: Int): Double {
        val span = (LatticeWeightConstants.GRADE_MAX - LatticeWeightConstants.GRADE_MIN).toDouble()
        return (grade - LatticeWeightConstants.GRADE_MIN).toDouble() / span
    }

    /**
     * TopK 截断口径：请求值 ≤ 0 视为取全部；超过候选数按候选数截断。
     * 为什么不把 ≤0 判非法：界面“不限数量”常传 0，按全量返回更符合使用习惯。
     */
    fun clampTopK(requested: Int, size: Int): Int {
        if (requested <= 0) return size
        return min(requested, size)
    }

    /** 按方案名反查方案；找不到返回 null，不抛异常。 */
    fun schemeByLabel(label: String): LatticeWeightScheme? {
        return LatticeWeightScheme.values().firstOrNull { it.label == label }
    }

    /** 报告榜首条目；空报告返回 null。 */
    fun topEntry(report: LatticeWeightReport): LatticeWeightEntry? {
        return report.entries.firstOrNull()
    }

    /** 按标识在报告中查条目；找不到返回 null。 */
    fun entryById(report: LatticeWeightReport, id: String): LatticeWeightEntry? {
        return report.entries.firstOrNull { it.candidateId == id }
    }
}
