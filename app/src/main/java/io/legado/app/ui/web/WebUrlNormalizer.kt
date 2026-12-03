package io.legado.app.ui.web

/**
 * 网页书源分页链接归一化纯函数内核：吃 `(基址, 相对引用)`，出 [WebUrlState] 密封结论
 * （纯 JVM，零平台 / 视图 / 网络 / 时钟依赖）。
 *
 * 为什么存在：把「相对路径补全、重复查询参数去重、锚点剥离、非白名单协议拒绝」这套封闭
 * 规则抽成无状态纯函数：同一对输入两次调用结论逐字段一致；不联网、不读 Prefs、不持有
 * 可变状态，可在单测里逐分支推演。校验未过显式拒绝（带原因码），不抛异常、不静默出空。
 *
 * 〔裁决次序，固定〕① 空基址 → ② 空引用 → ③ 含空白字符 → ④ 基址协议 / 形态校验 →
 * ⑤ 引用协议提取与白名单比对 → ⑥ 锚点剥离与仅锚点同页判定 → ⑦ 相对 / 根 / 协议相对
 * 路径拼址 → ⑧ 路径段 `.` / `..` 归一（越根拒绝）→ ⑨ 查询参数去重（同名异值拒绝）。
 *
 * 〔分工〕本件只做链接归一判定；分页抓取、目标打开与跳转动作归后置接线层。
 */
object WebUrlNormalizer {

    /**
     * 归一入口：以基址为上下文补全并归一相对引用。
     *
     * @param base 上下文基址（网页书源当前页地址）；空串 / 纯空白落空基址拒绝。
     * @param reference 待归一引用（相对路径 / 根路径 / 协议相对 / 绝对 / 仅锚点）。
     * @return 密封结论：[WebUrlState.Normalized] 或 [WebUrlState.Rejected]；不出 `null`。
     */
    fun normalize(base: String?, reference: String): WebUrlState {
        val baseRaw = base.orEmpty().trim()
        if (baseRaw.isEmpty()) {
            return reject(
                reason = WebUrlRejectReason.EMPTY_BASE,
                message = "基址为空串或纯空白，无可补全上下文地址",
                base = base.orEmpty(),
                reference = reference,
            )
        }
        val refRaw = reference.trim()
        if (refRaw.isEmpty()) {
            return reject(
                reason = WebUrlRejectReason.EMPTY_REFERENCE,
                message = "相对引用为空串或纯空白，无可归一目标",
                base = baseRaw,
                reference = reference,
            )
        }
        if (baseRaw.any { it.isWhitespace() } || refRaw.any { it.isWhitespace() }) {
            return reject(
                reason = WebUrlRejectReason.CONTAINS_WHITESPACE,
                message = "基址或相对引用含空白字符，判畸形拒绝",
                base = baseRaw,
                reference = refRaw,
            )
        }
        val baseParsed = parseAbsolute(baseRaw)
            ?: return reject(
                reason = WebUrlRejectReason.INVALID_BASE,
                message = "基址非 http/https 合法地址，缺主机段或协议越面",
                base = baseRaw,
                reference = refRaw,
            )
        return resolve(baseParsed, baseRaw, refRaw)
    }

    // ---- 内部实现 ----

    /** 解析后的绝对地址：协议 / 主机 / 路径段 / 查询对，不可变。 */
    private data class ParsedUrl(
        val scheme: String,
        val authority: String,
        val pathSegments: List<String>,
        val query: List<WebUrlQueryPair>,
        val trailingSlash: Boolean,
    )

    /** 按裁决次序把引用解析到基址上下文，出归一结论。 */
    private fun resolve(base: ParsedUrl, baseRaw: String, refRaw: String): WebUrlState {
        val anchorIndex = refRaw.indexOf(WebUrlBudget.ANCHOR_PREFIX)
        val withoutAnchor = if (anchorIndex >= 0) refRaw.substring(0, anchorIndex) else refRaw
        val fragmentOnly = anchorIndex == 0

        val scheme = extractScheme(withoutAnchor)
        if (scheme != null) {
            if (scheme !in WebUrlBudget.ALLOWED_SCHEMES) {
                return reject(
                    reason = WebUrlRejectReason.SCHEME_NOT_ALLOWED,
                    message = "协议「$scheme」不在封闭白名单内，不予归一",
                    base = baseRaw,
                    reference = refRaw,
                )
            }
            val target = parseAbsolute(refRaw)
                ?: return reject(
                    reason = WebUrlRejectReason.MALFORMED_TARGET,
                    message = "绝对引用形态畸形，缺主机段或无法拆出路径",
                    base = baseRaw,
                    reference = refRaw,
                )
            return WebUrlState.Normalized(reassemble(target), samePage = false)
        }

        // 仅锚点变化：视为同页，地址沿用基址（基址锚点在解析时已剥离）。
        if (fragmentOnly) {
            return WebUrlState.Normalized(reassemble(base), samePage = true)
        }

        var authority = base.authority
        var pathPart: String
        var queryPart: String?
        if (withoutAnchor.startsWith(WebUrlBudget.PROTOCOL_RELATIVE_PREFIX)) {
            val afterProto = withoutAnchor.removePrefix(WebUrlBudget.PROTOCOL_RELATIVE_PREFIX)
            val authorityEnd = afterProto.indexOfAny(charArrayOf('/', '?', '#'))
            val authorityRaw = if (authorityEnd == -1) afterProto else afterProto.substring(0, authorityEnd)
            if (authorityRaw.isEmpty()) {
                return reject(
                    reason = WebUrlRejectReason.MALFORMED_TARGET,
                    message = "协议相对引用缺主机段",
                    base = baseRaw,
                    reference = refRaw,
                )
            }
            authority = authorityRaw.lowercase()
            val afterAuthority = if (authorityEnd == -1) "" else afterProto.substring(authorityEnd)
            val split = splitPathQuery(afterAuthority)
            pathPart = split.first
            queryPart = split.second
        } else {
            val split = splitPathQuery(withoutAnchor)
            pathPart = split.first
            queryPart = split.second
        }

        val baseDir = if (base.trailingSlash) base.pathSegments else base.pathSegments.dropLast(1)
        val mergedSegments = when {
            pathPart.startsWith(WebUrlBudget.PATH_SEPARATOR) -> splitPathSegments(pathPart)
            pathPart.isEmpty() -> base.pathSegments
            else -> baseDir + splitPathSegments(pathPart)
        }
        val normalizedSegments = normalizeSegments(mergedSegments)
            ?: return reject(
                reason = WebUrlRejectReason.ESCAPES_ROOT,
                message = "相对路径以父目录段越出站点根，拒绝拼址",
                base = baseRaw,
                reference = refRaw,
            )

        val mergedQuery = if (queryPart != null) parseQuery(queryPart) else base.query
        val dedupedQuery = dedupeQuery(mergedQuery)
            ?: return reject(
                reason = WebUrlRejectReason.CONFLICTING_QUERY_PARAM,
                message = "同名查询参数取值不同，分页目标歧义",
                base = baseRaw,
                reference = refRaw,
            )

        val target = ParsedUrl(base.scheme, authority, normalizedSegments, dedupedQuery, trailingSlash = false)
        return WebUrlState.Normalized(reassemble(target), samePage = false)
    }

    /** 解析绝对地址；协议越面、缺主机段或形态畸形返回 `null`。 */
    private fun parseAbsolute(raw: String): ParsedUrl? {
        val scheme = extractScheme(raw) ?: return null
        if (scheme !in WebUrlBudget.ALLOWED_SCHEMES) return null
        val separator = WebUrlBudget.SCHEME_SEPARATOR
        val separatorIndex = raw.indexOf(separator)
        if (separatorIndex <= 0) return null
        val rest = raw.substring(separatorIndex + separator.length)
        val authorityEnd = rest.indexOfAny(charArrayOf('/', '?', '#'))
        val authorityRaw = if (authorityEnd == -1) rest else rest.substring(0, authorityEnd)
        if (authorityRaw.isEmpty()) return null
        val authority = authorityRaw.lowercase()
        val afterAuthority = if (authorityEnd == -1) "" else rest.substring(authorityEnd)
        val split = splitPathQuery(afterAuthority)
        val pathSegments = splitPathSegments(split.first)
        val queryPart = split.second
        val query = if (queryPart == null) emptyList() else parseQuery(queryPart)
        val trailingSlash = split.first.endsWith(WebUrlBudget.PATH_SEPARATOR)
        return ParsedUrl(scheme, authority, pathSegments, query, trailingSlash)
    }

    /** 提取协议段：冒号出现在首个 `/`、`?`、`#` 之前才算协议；提取后小写归一。 */
    private fun extractScheme(raw: String): String? {
        val colon = raw.indexOf(':')
        if (colon <= 0) return null
        val slash = raw.indexOf('/')
        val query = raw.indexOf('?')
        val anchor = raw.indexOf('#')
        if (slash != -1 && colon > slash) return null
        if (query != -1 && colon > query) return null
        if (anchor != -1 && colon > anchor) return null
        val candidate = raw.substring(0, colon).lowercase()
        if (candidate.isEmpty() || candidate.any { !it.isSchemeChar() }) return null
        return candidate
    }

    /** 拆出路径与查询串；锚点不进入查询。 */
    private fun splitPathQuery(part: String): Pair<String, String?> {
        val queryIndex = part.indexOf('?')
        return when {
            queryIndex >= 0 -> part.substring(0, queryIndex) to
                part.substring(queryIndex + 1).substringBefore(WebUrlBudget.ANCHOR_PREFIX)
            else -> part to null
        }
    }

    /** 路径串按 `/` 切段；空段与根斜杠不产生空段。 */
    private fun splitPathSegments(pathPart: String): List<String> {
        if (pathPart.isEmpty() || pathPart == WebUrlBudget.PATH_SEPARATOR) return emptyList()
        return pathPart.split(WebUrlBudget.PATH_SEPARATOR)
            .filter { segment -> segment.isNotEmpty() }
    }

    /** 路径段归一：`.` 丢弃，`..` 弹父段；弹出根之上返回 `null`（越根拒绝）。 */
    private fun normalizeSegments(segments: List<String>): List<String>? {
        val out = mutableListOf<String>()
        for (segment in segments) {
            when {
                segment == WebUrlBudget.CURRENT_SEGMENT -> continue
                segment == WebUrlBudget.PARENT_SEGMENT -> {
                    if (out.isEmpty()) return null
                    out.removeAt(out.size - 1)
                }
                else -> out.add(segment)
            }
        }
        return out
    }

    /** 解析查询串为参数对；`=` 只按首个等号切分，无值记为空串。 */
    private fun parseQuery(query: String): List<WebUrlQueryPair> {
        if (query.isEmpty()) return emptyList()
        val pairs = mutableListOf<WebUrlQueryPair>()
        for (entry in query.split(WebUrlBudget.QUERY_PAIR_SEPARATOR)) {
            if (entry.isEmpty()) continue
            val valueIndex = entry.indexOf(WebUrlBudget.QUERY_VALUE_SEPARATOR)
            val name = if (valueIndex == -1) entry else entry.substring(0, valueIndex)
            val value = if (valueIndex == -1) "" else entry.substring(valueIndex + 1)
            pairs.add(WebUrlQueryPair(name, value))
        }
        return pairs
    }

    /**
     * 查询参数去重：同名同值保留首现；同名异值返回 `null`（歧义拒绝）。
     * 顺序按首现次序固定，不依赖 hash 序。
     */
    private fun dedupeQuery(pairs: List<WebUrlQueryPair>): List<WebUrlQueryPair>? {
        val seenValue = mutableMapOf<String, String>()
        val out = mutableListOf<WebUrlQueryPair>()
        for (pair in pairs) {
            val existing = seenValue[pair.name]
            if (existing == null) {
                seenValue[pair.name] = pair.value
                out.add(pair)
            } else if (existing != pair.value) {
                return null
            }
        }
        return out
    }

    /** 重组绝对地址：路径根斜杠兜底，查询前补 `?`，锚点不带出。 */
    private fun reassemble(url: ParsedUrl): String {
        val path = if (url.pathSegments.isEmpty()) {
            WebUrlBudget.PATH_SEPARATOR
        } else {
            url.pathSegments.joinToString(
                separator = WebUrlBudget.PATH_SEPARATOR,
                prefix = WebUrlBudget.PATH_SEPARATOR,
            )
        }
        val query = url.query.joinToString(separator = WebUrlBudget.QUERY_PAIR_SEPARATOR) { pair ->
            pair.name + WebUrlBudget.QUERY_VALUE_SEPARATOR + pair.value
        }
        val querySuffix = if (query.isEmpty()) "" else WebUrlBudget.QUERY_PREFIX + query
        return url.scheme + WebUrlBudget.SCHEME_SEPARATOR + url.authority + path + querySuffix
    }

    /** 协议字符判定：字母 / 数字 / `+` / `.` / `-`（RFC 3986 scheme 字符集宽松口径）。 */
    private fun Char.isSchemeChar(): Boolean =
        isLetterOrDigit() || this == '+' || this == '.' || this == '-'

    /** 构造拒绝态：原因码、人读说明与两侧原文留痕，不出 `null` 兜底。 */
    private fun reject(
        reason: WebUrlRejectReason,
        message: String,
        base: String,
        reference: String,
    ): WebUrlState.Rejected = WebUrlState.Rejected(
        reason = reason,
        message = message,
        base = base,
        reference = reference,
    )
}
