package io.legado.app.core.host.hucksterblank

/**
 * 空态兜底批量汇总：统计各类兜底命中条数与兜底占比。
 *
 * 兜底占比高说明上游喂数质量差，展示层应优先提示补录；
 * 本汇总只做计数，不修正原始报告。
 */
data class BlankBatchSummary(
    /** 报告总条数。 */
    val count: Int,
    /** 常规输入条数。 */
    val normalCount: Int,
    /** 命中兜底类的条数。 */
    val fallbackCount: Int,
    /** 各归类命中条数，键为 [BlankKind]。 */
    val kindCounts: Map<BlankKind, Int>,
    /** 兜底条数占总条数比例（0–1），空批为 0。 */
    val fallbackRatio: Double,
    /** 本批实际出现过的兜底类（按枚举顺序排列）。 */
    val kindsHit: List<BlankKind>
)

/** 汇总计算器：纯函数。 */
object HucksterblankStats {

    /** 空批占位。 */
    val EMPTY = BlankBatchSummary(
        count = 0,
        normalCount = 0,
        fallbackCount = 0,
        kindCounts = emptyMap(),
        fallbackRatio = 0.0,
        kindsHit = emptyList()
    )

    /** 遍历报告累计归类；兜底类 = 除 NORMAL 外的全部 kind。 */
    fun summarize(reports: List<BlankReport>): BlankBatchSummary {
        if (reports.isEmpty()) {
            return EMPTY
        }
        val counts = HashMap<BlankKind, Int>()
        var normal = 0
        for (report in reports) {
            counts[report.kind] = (counts[report.kind] ?: 0) + 1
            if (report.kind == BlankKind.NORMAL) {
                normal += 1
            }
        }
        val fallback = reports.size - normal
        val kindsHit = BlankKind.entries.filter { counts[it] != null && it != BlankKind.NORMAL }
        return BlankBatchSummary(
            count = reports.size,
            normalCount = normal,
            fallbackCount = fallback,
            kindCounts = counts,
            fallbackRatio = fallback.toDouble() / reports.size,
            kindsHit = kindsHit
        )
    }

    /** 单类条数查询：未出现返回 0，不返回 null。 */
    fun countOf(summary: BlankBatchSummary, kind: BlankKind): Int =
        summary.kindCounts[kind] ?: 0

    /** 是否存在任一兜底类：供展示层决定是否弹出补录提示。 */
    fun hasFallback(summary: BlankBatchSummary): Boolean =
        summary.fallbackCount > 0

    /** 兜底结构是否单一：只命中一种兜底类时，问题定位方向更集中。 */
    fun fallbackKinds(summary: BlankBatchSummary): List<BlankKind> =
        summary.kindsHit

    /** 逐字段异常率：宽/进深/档位各自异常条数占总诊断数的比例（0–1）。 */
    data class FieldAnomalyRate(
        val width: Double,
        val depth: Double,
        val stalls: Double
    )

    /**
     * 逐字段异常率统计：字段异常类型不为 [FieldIssue.OK] 即计入。
     * 按字段分开看能判断是采集环节普遍漏宽，还是档位录入环节系统性出错。
     */
    fun anomalyRates(diagnoses: List<BlankDiagnosis>): FieldAnomalyRate {
        if (diagnoses.isEmpty()) {
            return FieldAnomalyRate(0.0, 0.0, 0.0)
        }
        var widthBad = 0
        var depthBad = 0
        var stallsBad = 0
        for (diagnosis in diagnoses) {
            if (diagnosis.width.issue != FieldIssue.OK) widthBad += 1
            if (diagnosis.depth.issue != FieldIssue.OK) depthBad += 1
            if (diagnosis.stalls.issue != FieldIssue.OK) stallsBad += 1
        }
        val total = diagnoses.size.toDouble()
        return FieldAnomalyRate(
            width = widthBad / total,
            depth = depthBad / total,
            stalls = stallsBad / total
        )
    }

    /**
     * 兜底类按命中条数降序排列：排在前面的类是这批数据的主要问题方向。
     * 并列时按枚举顺序排，保证同批次重复调用顺序稳定。
     */
    fun severityRanked(reports: List<BlankReport>): List<BlankKind> {
        val counts = HashMap<BlankKind, Int>()
        for (report in reports) {
            if (report.kind != BlankKind.NORMAL) {
                counts[report.kind] = (counts[report.kind] ?: 0) + 1
            }
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<BlankKind, Int>> { it.value }
                .thenBy { it.key.ordinal })
            .map { it.key }
    }

    /** 本批命中兜底类对应的修复提示清单：去重后按枚举顺序返回，常规输入不出提示。 */
    fun repairHints(summary: BlankBatchSummary): List<String> {
        return summary.kindsHit.mapNotNull { kind ->
            val hint = HucksterblankHost.repairHint(kind)
            if (hint.isEmpty()) null else hint
        }
    }

    /** 常规输入占比：正常条数 / 总条数；空批返回 0。 */
    fun normalRatio(summary: BlankBatchSummary): Double =
        if (summary.count == 0) 0.0 else summary.normalCount.toDouble() / summary.count

    /**
     * 命中最多的兜底类；并列时取枚举序靠前的，空批返回 null。
     * 供补录环节优先处理最集中的问题类型。
     */
    fun mostFrequentKind(summary: BlankBatchSummary): BlankKind? {
        var best: BlankKind? = null
        var bestCount = 0
        for (kind in BlankKind.entries) {
            if (kind == BlankKind.NORMAL) continue
            val count = summary.kindCounts[kind] ?: 0
            if (count > bestCount) {
                bestCount = count
                best = kind
            }
        }
        return best
    }
}
