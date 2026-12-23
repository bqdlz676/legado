package io.legado.app.core.annotfold.summary

/**
 * 摘要提炼产出：成品摘要 + 统计留痕。
 *
 * @param summary 折叠处摘要成品
 * @param report 处置统计与留痕
 */
data class SummaryOutcome(
    val summary: FoldSummary,
    val report: SummaryReport,
)

/**
 * 折叠摘要提炼纯规则内核（纯 JVM，零平台依赖）。
 *
 * 为什么归 core：折叠处预览摘要「取自带摘要、空则回落首句、超长截断、皆空兜底」是
 * 给定文本后的纯规则计算；不读时钟、不读全局状态、不持视图。生成时刻由入参 nowMs
 * 灌入，本层禁读系统钟。
 *
 * 〔口径冻结〕
 * - 自带摘要 trim 后非空 → 走 [SummarySource.RAW]；为空 → 取正文首句。
 * - 首句切分：命中首个句读标点即截到该标点（含）；无标点则取整段 trim 文本。
 * - 正文与自带摘要皆空 → [SummarySource.EMPTY_FALLBACK]，文本空串，不抛异常。
 * - 超长截断：截到上限内、去尾空白后补省略号；上限 <1 回落缺省上限。
 */
object SummaryDistiller {

    /**
     * 提炼入口：回落选源 → 超长截断 → 成品与统计一次成型。
     *
     * @param sourceText 折叠处对应正文（供首句回落；可为空串）
     * @param rawSummary 批注自带摘要（可为空白；空白即回落首句）
     * @param nowMs 提炼时刻（毫秒，入参化；本层禁读系统钟）
     * @param policy 提炼口径策略；缺省走 [SummaryPolicy.defaultPolicy]
     */
    fun distill(
        sourceText: String,
        rawSummary: String,
        nowMs: Long,
        policy: SummaryPolicy = SummaryPolicy.defaultPolicy(),
    ): SummaryOutcome {
        val traces = mutableListOf<DistillTrace>()

        // 选源：自带摘要优先；trim 后仍空才回落首句；首句也空则空兜底。
        val raw = rawSummary.trim()
        val source: SummarySource
        val base: String
        if (raw.isNotEmpty()) {
            source = SummarySource.RAW
            base = raw
            traces += DistillTrace("采用自带摘要", "")
        } else {
            val sentence = firstSentence(sourceText, policy.sentenceDelimiters)
            if (sentence.isNotEmpty()) {
                source = SummarySource.FIRST_SENTENCE
                base = sentence
                traces += DistillTrace("自带摘要为空，回落正文首句", "")
            } else {
                source = SummarySource.EMPTY_FALLBACK
                base = ""
                traces += DistillTrace("正文与自带摘要皆空，回落空串", "")
            }
        }

        // 截断：上限非法回落缺省；截到上限内、去尾空白后补省略号，避免半截词 / 半截标点悬空。
        val maxChars = if (policy.maxChars < 1) SummaryPolicy.DEFAULT_MAX_CHARS else policy.maxChars
        var truncated = false
        var text = base
        if (base.length > maxChars) {
            truncated = true
            val ellipsis = policy.ellipsis
            var cut = maxChars - ellipsis.length
            if (cut < 1) cut = 1
            var head = base.substring(0, cut).trimEnd()
            // 去尾空白后若空（整段开头即空白），保底取首字，不交出空头加省略号。
            if (head.isEmpty()) head = base.substring(0, 1)
            text = head + ellipsis
            traces += DistillTrace("超长截断", "原长 ${base.length}，上限 $maxChars")
        }

        val summary = FoldSummary(
            text = text,
            source = source,
            truncated = truncated,
            generatedAtMs = nowMs,
        )
        val report = SummaryReport(
            rawUsed = if (source == SummarySource.RAW) 1 else 0,
            fallbackSentence = if (source == SummarySource.FIRST_SENTENCE) 1 else 0,
            truncatedCount = if (truncated) 1 else 0,
            emptyFallback = if (source == SummarySource.EMPTY_FALLBACK) 1 else 0,
            traces = traces,
        )
        return SummaryOutcome(summary, report)
    }

    /**
     * 取正文首句：命中首个句读标点截到该标点（含）；无标点返回整段 trim 文本；空文本返空串。
     */
    private fun firstSentence(sourceText: String, delimiters: Set<Char>): String {
        val trimmed = sourceText.trim()
        if (trimmed.isEmpty()) return ""
        val idx = trimmed.indexOfFirst { it in delimiters }
        return if (idx >= 0) trimmed.substring(0, idx + 1).trim() else trimmed
    }
}
