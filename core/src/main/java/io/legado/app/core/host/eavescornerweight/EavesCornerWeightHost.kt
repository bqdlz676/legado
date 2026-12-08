package io.legado.app.core.host.eavescornerweight

import kotlin.math.min

/** 排序结果密封类：Ok 携带方案、TopK 与全量分解；Err 携带错误码。两态均为确定对象。 */
sealed class WeightResult {
    /** 排序成功：topK 为截断后的榜单，all 为含非法条目的全量分解。 */
    data class Ok(
        val scheme: WeightScheme,
        val topK: List<WeightEntry>,
        val all: List<WeightEntry>
    ) : WeightResult()

    /** 排序失败：携带错误码与中文说明。 */
    data class Err(val code: WeightErrorCode, val message: String) : WeightResult()
}

/**
 * 双权重排序宿主：按开间段与雕饰段加权求和，输出 TopK 与逐条贡献分解。
 * 两套方案可切：BALANCED 两段各半，DECOR_FIRST 加重雕饰段。
 * 非法条目保留在 all 中并标记 isValid=false，不进 TopK；方法体内不抛异常。
 */
class EavesCornerWeightHost {

    /**
     * 排序主入口：先逐条折算并标记合法性，合法条目才参与降序排序；非法条目留在 all 供上层回看原因，不进榜单。
     * @param rawList 原始牌坊条目列表
     * @param scheme 权重方案（均衡 / 雕饰优先）
     * @param topK 期望返回条数；小于等于 0 返回空榜单，大于合法条数返回全部合法条目
     */
    fun rank(
        rawList: List<WeightRaw>,
        scheme: WeightScheme,
        topK: Int
    ): WeightResult {
        // 逐条折算：先判合法性，再算两段得分与贡献占比。
        val all = rawList.map { raw -> buildEntry(raw, scheme) }

        // 合法条目才参与排序；非法条目留在 all 中供上层查看原因。
        val valid = all.filter { it.isValid }

        // 排序：总分降序；并列时按 id 字典序升序，保证同输入两次排序结果一致。
        val sorted = valid.sortedWith(
            compareByDescending<WeightEntry> { it.totalScore }
                .thenBy { it.id }
        )

        // TopK 截断：K 非正返回空；K 过大时截到合法条目数为止。
        val limit = if (topK <= 0) 0 else min(topK, sorted.size)
        val top = if (limit == 0) emptyList() else sorted.subList(0, limit)

        return WeightResult.Ok(scheme = scheme, topK = top, all = all)
    }

    /**
     * 纯折算单条分解：供上层在不排序的情况下查看两段加权结构。
     * 入参合法性由调用方保证；本函数只做归一与加权。
     */
    fun breakdown(raw: WeightRaw, scheme: WeightScheme): WeightBreakdown {
        val grade = DecorGrade.fromLevel(raw.gradeLevel)
        // 开间段归一：间数除以九间上限，落到 0..1。
        val bayScore = raw.bays / BAY_MAX.toDouble()
        // 雕饰段归一：等级除以五级上限，落到 0..1。
        val decorScore = grade.level / DecorGrade.REGAL.level.toDouble()
        return composeBreakdown(scheme, bayScore, decorScore)
    }

    /**
     * 双方案对照：返回同一条目在均衡与雕饰优先两套方案下的总分。
     * 用于展示方案切换对排序的影响；两项都为确定数值，不抛异常。
     */
    fun compareSchemes(raw: WeightRaw): Pair<Double, Double> {
        val balanced = breakdown(raw, WeightScheme.BALANCED).totalScore
        val decorFirst = breakdown(raw, WeightScheme.DECOR_FIRST).totalScore
        return balanced to decorFirst
    }

    /** 方案描述文案：方案名加两段权重；文案收口在此，注记层不按枚举字段现场拼权重串。 */
    fun schemeDescription(scheme: WeightScheme): String =
        "${scheme.label}（开间 ${scheme.bayWeight} / 雕饰 ${scheme.decorWeight}）"

    /** 方案权重是否配平：两段权重之和应等于 1.0，容差内视为配平。 */
    fun isSchemeBalanced(scheme: WeightScheme): Boolean =
        kotlin.math.abs(scheme.weightSum - 1.0) <= 1e-9

    /** 折算单条：合法性判定 → 归一得分 → 加权总分 → 两段占比，并记录非法原因。 */
    private fun buildEntry(raw: WeightRaw, scheme: WeightScheme): WeightEntry {
        val reasonCode = resolveReason(raw)
        val isValid = reasonCode == null
        val grade = DecorGrade.fromLevel(raw.gradeLevel)

        if (!isValid) {
            // 非法条目得分与占比取确定零值与均分，不参与排序也不产出怪分数。
            val zeroBreakdown = WeightBreakdown(
                bayScore = 0.0,
                decorScore = 0.0,
                baySegment = 0.0,
                decorSegment = 0.0,
                totalScore = 0.0,
                bayShare = 0.5,
                decorShare = 0.5
            )
            return WeightEntry(
                id = raw.id,
                bays = raw.bays,
                grade = grade,
                breakdown = zeroBreakdown,
                isValid = false,
                reason = reasonCode?.name ?: ""
            )
        }

        val breakdown = breakdown(raw, scheme)
        return WeightEntry(
            id = raw.id,
            bays = raw.bays,
            grade = grade,
            breakdown = breakdown,
            isValid = true,
            reason = ""
        )
    }

    /**
     * 非法原因判定：优先级 空 id → 开间数 → 雕饰等级；
     * 返回首个不合法项的错误码，全部合法返回 null。
     */
    private fun resolveReason(raw: WeightRaw): WeightErrorCode? {
        if (raw.id.isBlank()) return WeightErrorCode.INVALID_ID
        if (raw.bays !in BAY_MIN..BAY_MAX) return WeightErrorCode.INVALID_BAYS
        if (raw.gradeLevel !in DecorGrade.PLAIN.level..DecorGrade.REGAL.level) return WeightErrorCode.INVALID_GRADE
        return null
    }

    /** 归一得分 → 加权分段 → 总分 → 两段占比；总分趋近零时两段各取 0.5，避免除零。 */
    private fun composeBreakdown(
        scheme: WeightScheme,
        bayScore: Double,
        decorScore: Double
    ): WeightBreakdown {
        val baySegment = scheme.bayWeight * bayScore
        val decorSegment = scheme.decorWeight * decorScore
        val totalScore = baySegment + decorSegment

        val bayShare: Double
        val decorShare: Double
        if (totalScore > 0.0) {
            bayShare = baySegment / totalScore
            decorShare = decorSegment / totalScore
        } else {
            bayShare = 0.5
            decorShare = 0.5
        }

        return WeightBreakdown(
            bayScore = bayScore,
            decorScore = decorScore,
            baySegment = baySegment,
            decorSegment = decorSegment,
            totalScore = totalScore,
            bayShare = bayShare,
            decorShare = decorShare
        )
    }
}
