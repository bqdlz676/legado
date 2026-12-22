package io.legado.app.core.lexicon.unresolved

import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.timeline.topic.JsonMini
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * 未解台账只读条目：统一 11 列 schema，与流水线 `collect-unresolved.py` 视图逐列对齐。
 *
 * 字段口径（回源 `_unresolved/_index.json` 所列域台账）：
 * - [id] 条目标识；[domain] 所属域；[subject] 待考词 / 指称原文。
 * - [missingFields] 缺口描述；[triedSources] 已试过的源（`|` 分段留痕）；[nextSources] 候选源。
 * - [retryPolicy] 重试策略；[attempts] 已尝试轮次；[lastAttemptUtc] 最近尝试时间（UTC）。
 * - [status] 现行状态；[note] 候选 / 备注（书证出处、子类型、留痕说明）。
 *
 * 本层只读取数，不回写台账、不猜义、不补典；所有字段原样带出，上层按终态决定标注 / 悬赏 / 重试。
 */
data class UnresolvedEntry(
    val id: String,
    val domain: String,
    val subject: String,
    val missingFields: String,
    val triedSources: String,
    val nextSources: String,
    val retryPolicy: String,
    val attempts: Int,
    val lastAttemptUtc: String,
    val status: String,
    val note: String,
)

/**
 * 五档终态（对齐《未解产品化方案》§1.3 终态定性账口径）。
 *
 * - [RESOLVED] 已解 / 候选待复核：产物已落主表留痕，或证据落 `_evidence/` 待复核；不进悬赏池与自愈队列。
 * - [UNREACHABLE] 外部稳定源已登记、当前离线 / 不可达；断点自愈主候选池。
 * - [EXHAUSTED] 硬缺口：本地底表与外部快照均无幸存锚点；不排队自动重试，可转开放考据。
 * - [EXEMPT] 设计豁免红线：非人称谓 / 官署机构、版权与正文红线、学界争议、法务放行前禁填；不标注、不悬赏、不重试。
 * - [NOISE] 登记噪声：非专名 / 泛称偶合 / 句首字非训释等；规则层销账，不分配回填源。
 */
enum class TerminalState {
    RESOLVED,
    UNREACHABLE,
    EXHAUSTED,
    EXEMPT,
    NOISE,
}

/**
 * 未解台账只读读取器：按 subject / domain / status 查询在池条目，并给单条定性终态。
 *
 * 装配口径（对齐 `RefCoverage` 缺件降级纪律）：
 * - 台账索引缺件 / 解析失败：[from] 返 null，不抛异常穿透；上层见 null 走自己的降级出口。
 * - 索引在场但个别分片缺件：该分片跳过并留空，已读出条目照常带出，整链不因单分片漂移崩断。
 * - `_retired/` 退役留痕与 `aux` 派生视图不进在池：本件只定位索引 `domains` 段登记的分片。
 *
 * 终态口径：台账 `status` 未逐条目标注五档（五档定性账为分组级只读产物），本件按台账字段
 * 显式信号收口映射；无终态信号的在池条目 [terminalState] 返 null，不替上层猜测分档。
 */
class UnresolvedLedgerReader private constructor(
    private val entries: List<UnresolvedEntry>,
    val ledgerPresent: Boolean,
) {
    /** subject → 条目序列（按首现序保留）。 */
    private val bySubject: Map<String, List<UnresolvedEntry>> =
        entries.groupBy { it.subject }

    /** domain → 条目序列（按首现序保留）。 */
    private val byDomain: Map<String, List<UnresolvedEntry>> =
        entries.groupBy { it.domain }

    /** status → 条目序列（按首现序保留）。 */
    private val byStatus: Map<String, List<UnresolvedEntry>> =
        entries.groupBy { it.status }

    /** 按待考词 / 指称原文查台账；未入账返空表。 */
    fun bySubject(subject: String): List<UnresolvedEntry> =
        bySubject[subject].orEmpty()

    /** 按域查台账；未入账返空表。 */
    fun byDomain(domain: String): List<UnresolvedEntry> =
        byDomain[domain].orEmpty()

    /** 按现行状态（精确匹配）查台账；未入账返空表。 */
    fun byStatus(status: String): List<UnresolvedEntry> =
        byStatus[status].orEmpty()

    /**
     * 按 subject 取首现条目的定性终态；条目不在池 / 无终态信号返 null。
     * 同形多条目时按首现序取第一条，归并裁决交上层，本层不择一。
     */
    fun terminalState(subject: String): TerminalState? =
        bySubject[subject]?.firstOrNull()?.let { terminalStateOf(it) }

    /**
     * 在池条目只读快照（按首现序保留）；供悬赏 / 标注等上层遍历在池项。
     * 本层不做准入过滤，豁免 / 噪声 / 候选等裁决口径交上层按终态收口；返回副本，
     * 上层持有引用不会回写内部序列。
     */
    fun snapshot(): List<UnresolvedEntry> = entries.toList()

    companion object {
        /** 台账分片索引：域清单 / rows / bytes / sha256 / 分片定位的唯一来源。 */
        const val INDEX_PATH: String = "_unresolved/_index.json"

        /** 域扁平台账 relPath 模板：`_unresolved/<domain>.tsv`。 */
        private fun flatPath(domain: String): String = "_unresolved/$domain.tsv"

        /** 域分片台账 relPath 模板：`_unresolved/<domain>/<part>`。 */
        private fun shardPath(domain: String, part: String): String =
            "_unresolved/$domain/$part"

        /**
         * 装配入口：读索引定位在池分片，逐片解析 11 列视图。
         * 索引缺件 / 根节点非对象 / `domains` 段为空 / 解析失败统一返 null，不抛穿透。
         */
        fun from(source: AssetSource): UnresolvedLedgerReader? {
            val indexText = runCatching {
                source.open(INDEX_PATH)?.use {
                    it.readBytes().toString(StandardCharsets.UTF_8)
                }
            }.getOrNull() ?: return null

            val root = JsonMini.obj(JsonMini.parse(indexText))
            if (root.isEmpty()) return null
            val domains = JsonMini.obj(root["domains"])
            if (domains.isEmpty()) return null

            val entries = ArrayList<UnresolvedEntry>()
            domains.forEach { (domain, raw) ->
                val meta = JsonMini.obj(raw)
                val form = JsonMini.str(meta["form"])
                val parts = JsonMini.arr(meta["shards"])
                    .mapNotNull { JsonMini.str(JsonMini.obj(it)["part"]) }
                val paths = when {
                    form == "sharded" && parts.isNotEmpty() ->
                        parts.map { shardPath(domain, it) }
                    else -> listOf(flatPath(domain))
                }
                paths.forEach { path -> readRows(source, path, domain, entries) }
            }
            return UnresolvedLedgerReader(entries, ledgerPresent = true)
        }

        /** 逐行读一片台账；流缺件 / 中途异常收尾不抛，已读出条目照常带出。 */
        private fun readRows(
            source: AssetSource,
            path: String,
            fallbackDomain: String,
            out: ArrayList<UnresolvedEntry>,
        ) {
            val stream = runCatching { source.open(path) }.getOrNull() ?: return
            runCatching {
                stream.use { s ->
                    BufferedReader(InputStreamReader(s, StandardCharsets.UTF_8)).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            parseLine(line, fallbackDomain)?.let { out += it }
                        }
                    }
                }
            }.getOrNull()
        }

        /** 单行解析：跳过 `#` 注释 / 表头 / 空白 / 首列空行；列不足按空串兜底，轮次解析失败记 0。 */
        private fun parseLine(raw: String, fallbackDomain: String): UnresolvedEntry? {
            val line = raw.trimEnd('\r')
            if (line.isBlank() || line.startsWith("#")) return null
            val fields = line.split('\t')
            if (fields.firstOrNull() == "id") return null
            if (fields.firstOrNull().isNullOrBlank()) return null

            fun col(index: Int): String = fields.getOrElse(index) { "" }
            val domain = col(1).ifBlank { fallbackDomain }
            return UnresolvedEntry(
                id = col(0),
                domain = domain,
                subject = col(2),
                missingFields = col(3),
                triedSources = col(4),
                nextSources = col(5),
                retryPolicy = col(6),
                attempts = col(7).trim().toIntOrNull() ?: 0,
                lastAttemptUtc = col(8),
                status = col(9),
                note = col(10),
            )
        }

        /**
         * 终态映射：先按 `status` 显式信号收口，再按缺口 / 候选源 / 备注留痕补判噪声与不可达；
         * 仍无信号返 null（在池待考，未定终态）。
         */
        private fun terminalStateOf(entry: UnresolvedEntry): TerminalState? {
            val status = entry.status.trim().uppercase()
            when (status) {
                "RESOLVED-MERGED", "RESOLVED-CENTER", "SOLVED-CANDIDATE" ->
                    return TerminalState.RESOLVED
                "NOT-PERSON", "MANUAL" ->
                    return TerminalState.EXEMPT
                "STILL-MISSING" ->
                    return TerminalState.EXHAUSTED
                "NOISE" ->
                    return TerminalState.NOISE
                "SOURCE-DEAD", "UNREACHABLE", "PAGE-NOT-FOUND", "PARSE-FAIL", "NO-URL" ->
                    return TerminalState.UNREACHABLE
            }

            val haystack = "${entry.missingFields}\u0000${entry.nextSources}\u0000${entry.note}"
            if (haystack.contains("非专名") || haystack.contains("泛称") ||
                haystack.contains("偶合") || haystack.contains("句首字")
            ) {
                return TerminalState.NOISE
            }
            if (status.contains("UNREACHABLE") ||
                haystack.contains("blocked-by-cloudflare") ||
                haystack.contains("unreachable-") ||
                haystack.contains("超时")
            ) {
                return TerminalState.UNREACHABLE
            }
            return null
        }
    }
}
