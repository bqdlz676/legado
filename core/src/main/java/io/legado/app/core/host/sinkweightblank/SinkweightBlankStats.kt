package io.legado.app.core.host.sinkweightblank

/**
 * 兜底统计快照：累计各类别命中次数与最近类别，供观察兜底分布。
 * 不可变 data class，Empty 供空态兜底；聚合器不手写 equals/hashCode。
 */
data class BlankStats(
    val resolvedCount: Int,
    val lastCase: BlankCase,
    /** 各类别命中次数，键为类别枚举。 */
    val caseCounts: Map<BlankCase, Int>
) {

    /** 快照自洽：不可变值直接返回自身。 */
    fun snapshot(): BlankStats = this

    companion object {
        /** 空态基线：计数全零，最近类别记正常，禁止返回 null。 */
        val Empty: BlankStats = BlankStats(0, BlankCase.NORMAL, emptyMap())
    }
}

/** 兜底聚合器：逐次记录兜底结果，累计类别分布与最近一次类别。 */
class BlankStatsAccumulator {

    private var resolvedCount: Int = 0
    private var lastCase: BlankCase = BlankCase.NORMAL
    private val caseCounts: MutableMap<BlankCase, Int> = mutableMapOf()

    /** 记录一次兜底结果；六类异常与正常都计入，便于看整体兜底比例。 */
    fun record(result: BlankResult) {
        lastCase = result.case
        caseCounts[result.case] = (caseCounts[result.case] ?: 0) + 1
        resolvedCount += 1
    }

    /** 取当前快照：计数复制为不可变 Map，防止外部改写内部状态。 */
    fun snapshot(): BlankStats = BlankStats(
        resolvedCount = resolvedCount,
        lastCase = lastCase,
        caseCounts = caseCounts.toMap()
    )

    /** 是否尚无兜底记录。 */
    fun isEmpty(): Boolean = resolvedCount == 0

    /** 指定类别命中次数：无记录返回零，等价于未命中。 */
    fun countOf(case: BlankCase): Int = caseCounts[case] ?: 0

    /** 异常兜底占比：正常类不计入异常分子，无记录时记零避免除零。 */
    fun fallbackRatio(): Double {
        if (resolvedCount == 0) return 0.0
        val abnormal = resolvedCount - (caseCounts[BlankCase.NORMAL] ?: 0)
        return abnormal.toDouble() / resolvedCount
    }

    /** 正常通过条数：与异常条数互补。 */
    fun normalCount(): Int = caseCounts[BlankCase.NORMAL] ?: 0

    /** 异常兜底条数：触发六类分支的总次数。为什么：与正常条数互补，供异常占比取分子。 */
    fun abnormalCount(): Int = resolvedCount - normalCount()

    /** 最近一次是否被兜底：供调用方判断上一条输入是否需要返修。 */
    fun lastIsFallback(): Boolean = lastCase != BlankCase.NORMAL

    /** 兜底类别明细：按枚举顺序展开为“类别=次数”串，供工艺注记留档。 */
    fun caseBreakdown(): String = BlankCase.values().joinToString(" ") { case ->
        "${case.label}=${countOf(case)}"
    }

    /** 是否覆盖全部六类异常：用于验收兜底矩阵是否走全。 */
    fun coversAllFallbackCases(): Boolean {
        val fallbacks = BlankCase.values().filter { it != BlankCase.NORMAL }
        return fallbacks.all { (caseCounts[it] ?: 0) > 0 }
    }

    /** 正常通过率：正常条数除以总数，空记录记零。 */
    fun normalRatio(): Double =
        if (resolvedCount > 0) normalCount().toDouble() / resolvedCount else 0.0

    /** 高频兜底类别：无记录返回 null；并列取枚举靠前，结果稳定。 */
    fun topFallbackCase(): BlankCase? {
        if (abnormalCount() == 0) return null
        return caseCounts.entries
            .filter { it.key != BlankCase.NORMAL }
            .maxByOrNull { it.value }?.key
    }

    /** 兜底类别数：出现过的异常类别个数，供矩阵覆盖度核对。 */
    fun activeFallbackKinds(): Int =
        BlankCase.values().count { it != BlankCase.NORMAL && (caseCounts[it] ?: 0) > 0 }

    /** 兜底压力档：异常占比六成以上为高压，三成以上为中压，其余为低压。为什么：按兜底密度分级，供质检决定是否加派人手复检。 */
    fun pressureBand(): String {
        val ratio = fallbackRatio()
        return when {
            ratio >= 0.6 -> "高压"
            ratio >= 0.3 -> "中压"
            else -> "低压"
        }
    }

    /** 审计摘要：总数、异常数、最近类别，单行留档。 */
    fun auditLine(): String =
        "总数=$resolvedCount 异常=${abnormalCount()} 最近=${lastCase.label}"

    /** 高风险条数：全 NaN、极巨、极微三类合计。为什么：与中风险分组对齐，供风险分布卡片按档计数。 */
    fun highRiskCount(): Int = countOf(BlankCase.ALL_NAN) +
        countOf(BlankCase.OVERSIZE) +
        countOf(BlankCase.UNDERSIZE)

    /** 中风险条数：零网高、负网目两类合计。为什么：与高风险分组对齐，供风险分布卡片按档计数。 */
    fun midRiskCount(): Int =
        countOf(BlankCase.ZERO_HEIGHT) + countOf(BlankCase.NEGATIVE_MESH)

    /** 风险档分布文字：高、中、低三段计数拼接，供质检卡片展示。 */
    fun riskBreakdown(): String =
        "高=${highRiskCount()} 中=${midRiskCount()} 低=${normalCount()}"

    /** 最近一次是否原样放行：与 lastIsFallback 互为正反判定。 */
    fun lastPassed(): Boolean = lastCase == BlankCase.NORMAL

    /** 兜底类别清单：出现过的异常类别名按枚举顺序拼接。 */
    fun activeCaseText(): String = BlankCase.values()
        .filter { it != BlankCase.NORMAL && (caseCounts[it] ?: 0) > 0 }
        .joinToString("、") { it.label }

    /** 兜底矩阵是否走满：六类异常全部命中才记 true，供验收矩阵核对。 */
    fun matrixComplete(): Boolean = coversAllFallbackCases()

    /** 异常占比文字：百分比取一位小数，供质检卡片展示。 */
    fun fallbackRatioText(): String =
        "${"%.1f".format(fallbackRatio() * 100.0)}%"

    /** 记录是否为空：与 isEmpty 同义，供空态双入口判定。 */
    fun hasNoRecord(): Boolean = resolvedCount == 0

    /** 最近类别是否异常：与 lastPassed 互为正反判定。 */
    fun lastFellBack(): Boolean = lastIsFallback()

    /** 兜底健康度：异常占比低于三成为健康，否则记需关注。为什么：给流水线一个可机读的健康信号，超线即触发复检提示。 */
    fun healthLabel(): String =
        if (fallbackRatio() < 0.3) "健康" else "需关注"
}
