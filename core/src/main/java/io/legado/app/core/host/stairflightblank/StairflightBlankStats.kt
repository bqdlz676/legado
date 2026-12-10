package io.legado.app.core.host.stairflightblank

/**
 * 空态批次汇总：统计六类场景的兜底覆盖与结论码分布，纯函数无副作用。
 * 适用条件：空批次返回全零汇总；覆盖判定以场景是否出现为准，不校验参数本身。
 */
data class BlankStats(
    val sourceCount: Int,
    val resolvedCount: Int,
    val fallbackCount: Int,
    val guardCount: Int,
    val fallbackRatio: Double,
    val guardRatio: Double,
    val resolvedRatio: Double,
    val meanCleanSpacing: Double,
    val minCleanSpacing: Double,
    val maxCleanSpacing: Double,
    val minCleanBays: Int,
    val maxCleanBays: Int,
    val unresolvedCount: Int,
    val missingRatio: Double,
    val allCovered: Boolean,
    val coverage: List<BlankCaseCoverage>,
    val codeCounts: List<BlankCodeCount>,
    val missingCases: List<BlankCase>
)

class StairflightBlankStats {

    /** 汇总入口：输入为场景与兜底对象的配对列表 */
    fun summarize(pairs: List<Pair<BlankCase, BlankFallback>>): BlankStats {
        val fallbacks = pairs.map { it.second }
        // 结论码分流：正常复原、默认回退、边界夹持三类分别计数
        val resolved = fallbacks.count { it.code == BlankCode.RESOLVED }
        val fallback = fallbacks.count { it.code == BlankCode.FALLBACK }
        val guard = fallbacks.count { it.code == BlankCode.GUARD_CLAMP }
        // 覆盖判定：六类场景逐一核对是否出现兜底对象，未出现记未覆盖
        val present = pairs.map { it.first }.toSet()
        val coverage = BlankCase.values().map { case ->
            BlankCaseCoverage(case, case in present)
        }
        val missing = BlankCase.values().filter { it !in present }
        // 清洗后柱距均值：仅统计已复原条目，空批记零
        val cleanSpacings = fallbacks.filter { it.resolved }.map { it.spacing }
        val meanSpacing = averageOf(cleanSpacings)
        val minSpacing = cleanSpacings.minOrNull() ?: 0.0
        val maxSpacing = cleanSpacings.maxOrNull() ?: 0.0
        val cleanBays = fallbacks.filter { it.resolved }.map { it.bays }
        val minBays = cleanBays.minOrNull() ?: 0
        val maxBays = cleanBays.maxOrNull() ?: 0
        val unresolved = fallbacks.count { !it.resolved }
        // 结论码分布：三类逐档计数，未出现的码不列条
        val codeCounts = BlankCode.values().filter { code ->
            fallbacks.any { it.code == code }
        }.map { code ->
            BlankCodeCount(code, fallbacks.count { it.code == code })
        }
        return BlankStats(
            sourceCount = pairs.size,
            resolvedCount = resolved,
            fallbackCount = fallback,
            guardCount = guard,
            fallbackRatio = ratioOf(fallback, pairs.size),
            guardRatio = ratioOf(guard, pairs.size),
            resolvedRatio = ratioOf(resolved, pairs.size),
            meanCleanSpacing = meanSpacing,
            minCleanSpacing = minSpacing,
            maxCleanSpacing = maxSpacing,
            minCleanBays = minBays,
            maxCleanBays = maxBays,
            unresolvedCount = unresolved,
            missingRatio = ratioOf(missing.size, BlankCase.values().size),
            allCovered = coverage.all { it.covered },
            coverage = coverage,
            codeCounts = codeCounts,
            missingCases = missing
        )
    }

    /** 均值兜底：空列表返回 0.0，避免除零 */
    private fun averageOf(values: List<Double>): Double =
        if (values.isEmpty()) 0.0 else values.sum() / values.size

    /** 占比兜底：总数为零时返回 0.0，避免除零 */
    private fun ratioOf(part: Int, total: Int): Double =
        if (total == 0) 0.0 else part.toDouble() / total
}
