package io.legado.app.core.host.hiltsocketblank

/**
 * 兜底响应汇总统计。
 * 用途：一批脏数据被兜底后，看哪一类场景最多，反推录入环节的薄弱点。
 */
data class FallbackStats(
    val totalCount: Int,
    val countsByKind: Map<FallbackKind, Int>,
    val sanitizedTotalArea: Double,
    val fallbackRatio: Double,
    val finiteFieldCount: Int
)

/** 汇总器：分场景计数、安全面积合计、兜底占比、字段有限性核对。 */
class SwordFallbackStats {

    /** 空批兜底：计数为零、占比为零、映射为空。 */
    fun summarize(responses: List<FallbackResponse>): FallbackStats {
        if (responses.isEmpty()) {
            return FallbackStats(
                totalCount = 0,
                countsByKind = emptyMap(),
                sanitizedTotalArea = 0.0,
                fallbackRatio = 0.0,
                finiteFieldCount = 0
            )
        }

        // 六种场景全部列出，零计数也保留，台账能看出哪类脏数据没出现。
        val counts = mutableMapOf<FallbackKind, Int>()
        enumValues<FallbackKind>().forEach { counts[it] = 0 }
        responses.forEach { counts[it.kind] = (counts[it.kind] ?: 0) + 1 }

        val totalArea = responses.sumOf { it.safeAreaSqMm }
        val ratio = responses.size.toDouble() / responses.size

        // 有限字段核对：每条响应三个尺寸加面积都必须有限，坏一条记一条。
        val finiteCount = responses.count { isAllFinite(it) }

        return FallbackStats(
            totalCount = responses.size,
            countsByKind = counts.toMap(),
            sanitizedTotalArea = totalArea,
            fallbackRatio = ratio,
            finiteFieldCount = finiteCount
        )
    }

    /** 单类场景计数：查表缺省返回零。 */
    fun countOf(kind: FallbackKind, responses: List<FallbackResponse>): Int =
        responses.count { it.kind == kind }

    /** 最常见兜底场景：返回计数最多的一类；空批返回 null。 */
    fun dominantKind(responses: List<FallbackResponse>): FallbackKind? =
        responses.groupBy { it.kind }
            .maxByOrNull { it.value.size }
            ?.key

    /** 字段有限性：三项尺寸与面积均有限才算通过；这是兜底不产 NaN 的硬核对。 */
    private fun isAllFinite(response: FallbackResponse): Boolean =
        response.canonicalLengthMm.isFinite() &&
            response.canonicalWidthMm.isFinite() &&
            response.canonicalThicknessMm.isFinite() &&
            response.safeAreaSqMm.isFinite()

    /** 清洗后平均面积：空批记零，避免除零。 */
    fun averageSafeArea(responses: List<FallbackResponse>): Double {
        if (responses.isEmpty()) return 0.0
        return responses.sumOf { it.safeAreaSqMm } / responses.size
    }

    /** 异常清单：返回任一尺寸仍不在合法区间的响应下标，供复核。 */
    fun outOfBoundsIndices(responses: List<FallbackResponse>): List<Int> =
        responses.mapIndexedNotNull { index, r ->
            val inBounds = r.canonicalLengthMm in FallbackBounds.MIN_LENGTH_MM..FallbackBounds.MAX_LENGTH_MM &&
                r.canonicalWidthMm in FallbackBounds.MIN_WIDTH_MM..FallbackBounds.MAX_WIDTH_MM &&
                r.canonicalThicknessMm in FallbackBounds.MIN_THICKNESS_MM..FallbackBounds.MAX_THICKNESS_MM
            if (inBounds) null else index
        }

    /** 单类场景占比：该类计数除以总数；空批记零，避免除零。 */
    fun ratioOf(kind: FallbackKind, responses: List<FallbackResponse>): Double {
        if (responses.isEmpty()) return 0.0
        return countOf(kind, responses).toDouble() / responses.size
    }

    /** 清洗后刃长合计：用于估算整批兜底件的下料长度。 */
    fun totalCanonicalLength(responses: List<FallbackResponse>): Double =
        responses.sumOf { it.canonicalLengthMm }

    /** 有限字段通过率：全部有限的响应占比；空批记零。 */
    fun finiteRatio(responses: List<FallbackResponse>): Double {
        if (responses.isEmpty()) return 0.0
        return responses.count { isAllFinite(it) }.toDouble() / responses.size
    }

    /** 场景码集合：返回本批出现过的码，便于台账去重登记。 */
    fun presentCodes(responses: List<FallbackResponse>): Set<Int> =
        responses.map { it.code }.toSet()
}
