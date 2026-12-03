package io.legado.app.ui.dict

/**
 * 释义文本内查询词命中定位纯函数定位器（无状态、无平台依赖；同输入两次调用结论逐字段一致）。
 *
 * 为什么存在：把 [DictHitState] 三出口的裁决规则从展示层抽成可单测的纯规则：不联网、不读系统时钟、
 * 不就地改入参；定位结果幂等，区间左到右确定序，不依赖 hash 序。
 *
 * 〔定位管线，顺序固定便于回源〕
 * 1. 受理闸：查询词空白 → [HitRejectReason.BLANK_QUERY]；释义空白 → [HitRejectReason.EMPTY_DEFINITION]；
 *    释义长度超 [DictHitLimits.MAX_DEFINITION_LENGTH] → [HitRejectReason.DEFINITION_TOO_LONG]。
 * 2. 切词：释义按空白与标点切成词元，保留每个词元在原释义中的字符下标。
 * 3. 精确：词元小写后与查询词全等（大小写不敏感），回报整词元区间。
 * 4. 前缀：无精确命中时，词元小写后以查询词为词首前缀（不全等），回报词首前缀段区间。
 * 5. 同根：无精确、无前缀时，查询词长度 ≥ [DictHitLimits.ROOT_SHARED_CHARS]，词元与其共享前导字数，
 *    回报共享前导段；查询词过短不进入同根降级。
 * 6. 截断：命中总数超 [DictHitLimits.MAX_HIT_COUNT] 时保留前段区间，原始总数与 `capped` 一并回传，
 *    被裁区间不静默丢弃。
 *
 * 〔分工边界〕本件只做释义文本内的下标定位；查询输入归一层的控制字符 / 全半角 / 零宽处理归
 * [DictQueryNormalizer]，词条候选匹配归 [DictLookupState]，义项排序裁剪归 core 侧 `DictSenseRanker`。
 * 本件不做繁简 / 异体归并，不切词释义，不接视图着色。
 */
object DictHitLocator {

    /**
     * 定位主入口：纯函数，把「查询词 + 释义」裁决成 [DictHitState] 三态之一；不修改入参字符串。
     *
     * @param query 用户查询词，未归一
     * @param definition 待扫描的释义文本，未归一
     * @return [DictHitState.Hitted] / [DictHitState.NoHit] / [DictHitState.Rejected]
     */
    fun locate(query: String, definition: String): DictHitState {
        if (query.isBlank()) {
            return DictHitState.Rejected(
                query = query,
                reasonCode = HitRejectReason.BLANK_QUERY,
                reason = "查询词为空白，不发起释义定位；请先输入要查找的词",
            )
        }
        if (definition.isBlank()) {
            return DictHitState.Rejected(
                query = query,
                reasonCode = HitRejectReason.EMPTY_DEFINITION,
                reason = "释义为空，无可定位的文本",
            )
        }
        if (definition.length > DictHitLimits.MAX_DEFINITION_LENGTH) {
            return DictHitState.Rejected(
                query = query,
                reasonCode = HitRejectReason.DEFINITION_TOO_LONG,
                reason = "释义 ${definition.length} 字符，超上限 " +
                    "${DictHitLimits.MAX_DEFINITION_LENGTH}；整段拒绝扫描，不静默截断释义",
            )
        }

        val normalizedQuery = query.trim().lowercase()
        val tokens = tokenize(definition)

        val exact = exactRanges(definition, tokens, normalizedQuery)
        if (exact.isNotEmpty()) {
            return settle(query, HitTier.EXACT, exact)
        }

        val prefix = prefixRanges(definition, tokens, normalizedQuery)
        if (prefix.isNotEmpty()) {
            return settle(query, HitTier.PREFIX, prefix)
        }

        val root = rootRanges(definition, tokens, normalizedQuery)
        if (root.isNotEmpty()) {
            return settle(query, HitTier.ROOT, root)
        }

        return DictHitState.NoHit(
            query = query,
            reason = "精确 / 前缀 / 同根三级降级链均未在释义中定位到查询词",
        )
    }

    /**
     * 精确命中：词元与查询词全等（大小写已折叠）；回报整词元区间，左到右确定序。
     */
    private fun exactRanges(
        definition: String,
        tokens: List<TokenRange>,
        queryLower: String,
    ): List<HitRange> {
        val hits = mutableListOf<HitRange>()
        tokens.forEach { token ->
            val text = definition.substring(token.start, token.end).lowercase()
            if (text == queryLower) {
                hits += HitRange(token.start, token.end)
            }
        }
        return hits
    }

    /**
     * 释义词元切分：空白与标点为词界，保留每个词元在原释义中的字符下标；切分左到右确定序。
     */
    private fun tokenize(definition: String): List<TokenRange> {
        val tokens = mutableListOf<TokenRange>()
        var start = -1
        definition.forEachIndexed { index, ch ->
            if (isDelimiter(ch)) {
                if (start >= 0) {
                    tokens += TokenRange(start, index)
                    start = -1
                }
            } else if (start < 0) {
                start = index
            }
        }
        if (start >= 0) {
            tokens += TokenRange(start, definition.length)
        }
        return tokens
    }

    /**
     * 前缀命中：词元小写后以查询词开头且不全等；回报词首前缀段，终点不越词元末尾。
     */
    private fun prefixRanges(
        definition: String,
        tokens: List<TokenRange>,
        queryLower: String,
    ): List<HitRange> {
        val hits = mutableListOf<HitRange>()
        tokens.forEach { token ->
            val text = definition.substring(token.start, token.end).lowercase()
            if (text.startsWith(queryLower) && text != queryLower) {
                val end = minOf(token.end, token.start + queryLower.length)
                hits += HitRange(token.start, end)
            }
        }
        return hits
    }

    /**
     * 同根命中：查询词长度不足 [DictHitLimits.ROOT_SHARED_CHARS] 时不进入；词元共享前导字数即命中，
     * 回报共享前导段。
     */
    private fun rootRanges(
        definition: String,
        tokens: List<TokenRange>,
        queryLower: String,
    ): List<HitRange> {
        if (queryLower.length < DictHitLimits.ROOT_SHARED_CHARS) {
            return emptyList()
        }
        val sharedKey = queryLower.take(DictHitLimits.ROOT_SHARED_CHARS)
        val hits = mutableListOf<HitRange>()
        tokens.forEach { token ->
            val text = definition.substring(token.start, token.end).lowercase()
            if (text.startsWith(sharedKey) && text != queryLower) {
                val end = minOf(token.end, token.start + DictHitLimits.ROOT_SHARED_CHARS)
                hits += HitRange(token.start, end)
            }
        }
        return hits
    }

    /**
     * 截断留痕：命中按位置升序（各扫描器已保序）；超上限保留前段，原始总数与 `capped` 回传。
     */
    private fun settle(query: String, tier: HitTier, matches: List<HitRange>): DictHitState.Hitted {
        val totalCount = matches.size
        val capped = totalCount > DictHitLimits.MAX_HIT_COUNT
        val kept = if (capped) matches.take(DictHitLimits.MAX_HIT_COUNT) else matches
        return DictHitState.Hitted(
            query = query,
            tier = tier,
            hits = kept,
            totalCount = totalCount,
            capped = capped,
        )
    }

    /** 词界判定：空白与中英文标点；词元内部字符原样保留，不做繁简 / 异体折叠。 */
    private fun isDelimiter(ch: Char): Boolean = when {
        ch.isWhitespace() -> true
        ch in PUNCTUATION -> true
        else -> false
    }

    /** 词界标点集合：ASCII 常见标点与 CJK 句读 / 括注符号。 */
    private val PUNCTUATION: Set<Char> = setOf(
        ',', '.', ';', ':', '!', '?', '(', ')', '[', ']', '{', '}',
        '<', '>', '/', '\\', '-', '_', '"', '\'', '·',
        '，', '。', '；', '：', '！', '？', '、', '（', '）',
        '「', '」', '『', '』', '“', '”', '‘', '’', '《', '》', '〈', '〉', '…', '—',
    )

    /** 词元下标区间（内部模型，不对外暴露）。 */
    private data class TokenRange(val start: Int, val end: Int)
}
