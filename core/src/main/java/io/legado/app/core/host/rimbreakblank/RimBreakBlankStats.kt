package io.legado.app.core.host.rimbreakblank

/**
 * 兜底批次汇总：统计各兜底分支命中数量与兜底占比。
 * 空批次给出零值确定对象，不抛异常。
 */
data class RimBreakBlankSummary(
    val total: Int,
    val normalCount: Int,
    val fallbackCount: Int,
    val kindCounts: Map<FallbackKind, Int>,
    val codeBreakdown: Map<Int, Int>,
    val allResolved: Boolean
)

object RimBreakBlankStats {

    // 按兜底分支归堆：枚举全量先置 0，报表里看不到漏统计的分支。
    private fun tally(results: List<RimBreakBlankResult>): Map<FallbackKind, Int> {
        val bucket = LinkedHashMap<FallbackKind, Int>()
        for (kind in FallbackKind.values()) {
            bucket[kind] = 0
        }
        for (r in results) {
            bucket[r.kind] = (bucket[r.kind] ?: 0) + 1
        }
        return bucket
    }

    /**
     * 汇总一批兜底结果。
     * allResolved 恒为 true：宿主契约保证每个结果都是非空确定对象；
     * 该字段留在汇总里是为了让上层一处断言整批无 null、无异常漏网。
     */
    fun summarize(results: List<RimBreakBlankResult>): RimBreakBlankSummary {
        val total = results.size
        val kindCounts = tally(results)
        val normalCount = kindCounts[FallbackKind.NORMAL] ?: 0
        val fallbackCount = total - normalCount
        // 错误码归堆：与 kind 双口径并存，kind 看人读、code 供机读分流。
        val codeBreakdown = LinkedHashMap<Int, Int>()
        for (r in results) {
            codeBreakdown[r.code] = (codeBreakdown[r.code] ?: 0) + 1
        }
        return RimBreakBlankSummary(
            total = total,
            normalCount = normalCount,
            fallbackCount = fallbackCount,
            kindCounts = kindCounts,
            codeBreakdown = codeBreakdown,
            allResolved = true
        )
    }

    // 兜底占比：非正常条数/总条数；空批次记 0，避免除零。
    fun fallbackRate(results: List<RimBreakBlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return summarize(results).fallbackCount.toDouble() / results.size
    }

    // 指定分支命中条数：供测试与报表单点核对。
    fun countOf(results: List<RimBreakBlankResult>, kind: FallbackKind): Int =
        results.count { it.kind == kind }

    // 出现过的错误码去重表：供排查本批都碰到哪几类兜底。
    fun distinctCodes(results: List<RimBreakBlankResult>): List<Int> =
        results.map { it.code }.distinct()

    // 主导兜底分支：计数最多的非 NORMAL 分支；平手按枚举顺序先出现者，保证结果幂等。
    fun primaryFallback(results: List<RimBreakBlankResult>): FallbackKind {
        val fallbacks = results.filter { it.kind != FallbackKind.NORMAL }
        if (fallbacks.isEmpty()) return FallbackKind.NORMAL
        return FallbackKind.values()
            .filter { it != FallbackKind.NORMAL }
            .maxByOrNull { k -> results.count { it.kind == k } }
            ?: FallbackKind.NORMAL
    }

    // 回填字段命中次数：按报告逐字段统计；输入与结果顺序一一对应，错位记 0。
    fun replacedFieldHits(
        results: List<RimBreakBlankResult>,
        inputs: List<RimBreakBlankInput>
    ): Map<String, Int> {
        val hits = LinkedHashMap<String, Int>()
        if (results.size != inputs.size) return hits
        for (input in inputs) {
            val report = RimBreakBlankHost.reportOf(input)
            for (field in report.replacedFields) {
                hits[field] = (hits[field] ?: 0) + 1
            }
        }
        return hits
    }
}
