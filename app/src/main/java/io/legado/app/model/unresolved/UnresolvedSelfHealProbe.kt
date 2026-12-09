package io.legado.app.model.unresolved

import io.legado.app.core.lexicon.unresolved.UnresolvedEntry

/**
 * 自愈探测端口：执行体只依赖本接口编排分桶与回执；真实网络探测由后续接线层实现。
 *
 * 红线：本轮骨架实现**不发起任何真实外部请求**；端口契约与五桶口径先落定，
 * 后续接入真实探测时，按 `data_scripts/retry-unresolved.py` 的直取 / 命中 / 异常分类口径对齐。
 */
interface UnresolvedSelfHealProbe {

    /** 探测单条台账条目；返回分桶结果、逐源明细与候选证据件名。 */
    suspend fun probe(entry: UnresolvedEntry): ProbeOutcome
}

/**
 * 骨架假实现：本轮不联网，只做本地可判定的收口。
 *
 * - nextSources 无任何 http(s) URL → [SelfHealBucket.NO_URL]（与脚本辅助桶同口径，纯本地判定）；
 * - 其余条目 → 分桶置 null，回执落 [SelfHealReceipt.SKELETON_SKIPPED_LABEL]，
 *   不伪造命中 / 失效 / 解析失败结论。
 *
 * 真实探测入口（待后续接入）：按 `nextSources` 三元组逐条直取，正文取回后做对象逐字命中判断，
 * 命中升 SOLVED-CANDIDATE；不可达 / 无此条 / 解析失败分别落对应桶；不绕过源站拦截手段。
 */
object DryRunSelfHealProbe : UnresolvedSelfHealProbe {

    override suspend fun probe(entry: UnresolvedEntry): ProbeOutcome {
        val sources = parseSources(entry.nextSources)
        val hasHttpUrl = sources.any { it.url.startsWith("http://", true) || it.url.startsWith("https://", true) }
        if (!hasHttpUrl) {
            return ProbeOutcome(
                bucket = SelfHealBucket.NO_URL,
                sources = sources,
                note = "nextSources 无可探测 URL（本地派生源），本轮不入探测",
            )
        }
        return ProbeOutcome(
            bucket = null,
            sources = sources,
            note = "骨架占位：本轮不联网探测；真实探测入口待后续接入",
        )
    }

    /**
     * 解析 `nextSources` 三元组（`源名|URL|结果`，`;` 分段）；与脚本 `parse_triples` 同格式，
     * 纯本地字符串切分，不产生网络动作。
     */
    private fun parseSources(raw: String): List<ProbeSource> =
        raw.split(';').map { it.trim() }.filter { it.isNotEmpty() }.map { part ->
            val pieces = if (part.contains('|')) part.split('|', limit = 3) else listOf(part)
            val name = pieces.getOrElse(0) { "" }.trim()
            val url = pieces.getOrElse(1) { "-" }.trim().ifEmpty { "-" }
            val priorResult = pieces.getOrElse(2) { "pending" }.trim()
            ProbeSource(name = name, url = url, priorResult = priorResult)
        }
}
