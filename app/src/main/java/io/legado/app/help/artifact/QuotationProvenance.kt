package io.legado.app.help.artifact

/**
 * 引文出处层级判定纯函数（A 段写码期纯新增；候选出处由调用方以只读快照注入，本层不联网、
 * 不内置古籍全文、不引外部数据文件）。
 *
 * ## 与既有 [ArtifactCitationCheck] 的职责差异与不重叠边界
 *
 * - 既有 `ArtifactCitationCheck` 解决「三元（书名 / 篇名 / 引文）能不能在库内回源」的四态校验：
 *   字段齐全性、书名 / 篇名 / 引文逐字段差异位、单字排印容差；它不区分命中层级，也不做
 *   版本异文并列考订。
 * - 本层 `QuotationProvenance` 解决「一句引文在多个候选出处之间落在哪一层」：全文命中 ＞
 *   关键片段命中 ＞ 同书异版本异文命中；异文按字级逐字列出不同字与位置；多版本 / 多出处
 *   冲突全部并列进 [Ambiguous]，不静默择一。
 * - 不重叠边界：本层不重复实现字段缺省清单与字段级 `CitationDiff`；缺字段 / 无库等前置
 *   完整性问题仍归既有校验层。本层的「版本标识缺失」「候选全空」是出处判定自己的不可比
 *   边界，语义不同，不复用既有 `MissingField` / `Uncheckable` 类型。
 *
 * ## 判定流程（顺序即分支优先级，前置分支拦截后置）
 *
 * 1. 引文 trim 后为空 → [InsufficientData]（空串无法构成可比对引文）；
 * 2. 引文归一后不足 [MIN_QUOTE_LENGTH] 字 → [InsufficientData]（短串无法唯一定位）；
 * 3. 候选出处列表为空 → [InsufficientData]（无候选可比，区别于「候选在但查不到」）；
 * 4. 候选版本标识全缺 → [InsufficientData]（无版本标识的出处不可回指版本，不得作为结论）；
 * 5. 逐候选做层级归类：全文命中 → 片段命中 → 同书异版本异文命中；异文字级差异数超
 *    [MAX_VARIANT_CHAR_DIFFS] 阈值者降为未命中；
 * 6. 最高层级内恰好一个候选 → [Verified]（全文 / 片段）或 [Variant]（异文）；
 *    同层多个候选并列 → [Ambiguous]；全部未命中 → [NotFound]。
 *
 * 纯 JVM：不 import Android / Compose / ui 包，普通 JVM 单测可直接构造快照断言。
 */

/**
 * 待判定出处查询：引文 + 查询侧登记的书名 / 卷次 / 篇名。
 *
 * @param quote      待回源的引文短句；空 / 过短由前置分支拦截。
 * @param bookTitle  查询侧登记书名；允许带《》，比对前统一剥除。
 * @param volume     查询侧登记卷次（如「卷一百三十」）；留空表示不约束卷次。
 * @param chapter    查询侧登记篇名（如「项羽本纪」）；留空表示不约束篇名。
 */
data class ProvenanceQuery(
    val quote: String,
    val bookTitle: String,
    val volume: String,
    val chapter: String,
)

/**
 * 候选出处：快照中一条已登记来源，含版本标识与库内原文。
 *
 * @param bookTitle       库内登记书名（完整名）。
 * @param volume          库内登记卷次。
 * @param chapter         库内登记篇名。
 * @param edition         版本标识（如「中华书局点校本」「四库全书本」）；trim 后为空即缺失，
 *                        不允许用空串冒充版本齐全。
 * @param registeredText 库内该出处登记的原文句段；引文比对在归一化后的本串上进行。
 * @param location        命中位置回读锚点（卷次 / 行号 / 条目号），结论分支原样带回。
 */
data class ProvenanceSource(
    val bookTitle: String,
    val volume: String,
    val chapter: String,
    val edition: String,
    val registeredText: String,
    val location: String,
)

/**
 * 命中区间（归一化后原文串内的半开区间）。
 *
 * @param start         起点下标（含）。
 * @param endExclusive  终点下标（不含）；不变式：`0 <= start < endExclusive <= registeredText 归一后长度`。
 */
data class MatchedSpan(
    val start: Int,
    val endExclusive: Int,
)

/**
 * 单字级异文记录：对齐到归一后串内同一位置，引文侧或出处侧缺失（增 / 删字）时对应字段记 null。
 *
 * @param position    归一后串内位置下标；不伪造「整串差异」的 -1，位置无意义时不生成本条。
 * @param quoteChar   引文侧字；引文侧缺字记 null。
 * @param sourceChar  出处侧字；出处侧缺字记 null。
 */
data class VariantCharDiff(
    val position: Int,
    val quoteChar: Char?,
    val sourceChar: Char?,
)

/**
 * 出处判定结果；五态各占一个分支，不返回 null、不静默降级、不用近似命中冒充 Verified。
 */
sealed interface QuotationProvenance {

    /**
     * 命中：归一后引文与库内原文全文相等，或为其关键片段子串。
     * 层级区分：[matchedSpan] 覆盖整条归一原文即全文命中；为子区间即片段命中。
     */
    data class Verified(
        val source: ProvenanceSource,
        val matchedSpan: MatchedSpan,
    ) : QuotationProvenance

    /** 同书异版本异文命中：同书名（卷次 / 篇名按查询约束对齐），字级差异在阈值内；[diffs] 逐条列不同字与位置。 */
    data class Variant(
        val source: ProvenanceSource,
        val diffs: List<VariantCharDiff>,
        val matchedSpan: MatchedSpan,
    ) : QuotationProvenance

    /** 歧义：同层多个候选均可命中（多版本冲突 / 多出处并存），全部并列保留，不取首条近似。 */
    data class Ambiguous(
        val candidates: List<ProvenanceSource>,
    ) : QuotationProvenance

    /** 未命中：候选均不可比或异文超阈值；[quote] 保留原始引文便于上层回查。 */
    data class NotFound(
        val quote: String,
    ) : QuotationProvenance

    /** 数据不足，无法进入出处比对；[reason] 说明原因，[quote] 与 [candidates] 原样带回便于补录。 */
    data class InsufficientData(
        val reason: String,
        val quote: String,
        val candidates: List<ProvenanceSource>,
    ) : QuotationProvenance
}

/**
 * 出处判定纯函数入口；无状态、无 IO，全部判定基于注入快照。
 *
 * 容差与归一规则集中在本对象常量区，阈值不散落调用点；改口径只改这里并回读 KDoc 依据。
 */
object ProvenanceChecker {

    /**
     * 引文归一后最短字数。
     * 为什么是 4 字：四字以下短串在古籍句段中反复出现概率高，无法唯一定位；短于本长度按
     * 数据不足处理，不进入模糊匹配。注意与既有 `ArtifactCitationCheck.QUOTE_MIN_LENGTH=2`
     * 的口径差异：本层做层级与异文考订，定位要求更严。
     */
    const val MIN_QUOTE_LENGTH: Int = 4

    /**
     * 同书异版本异文允许的最大字级差异数。
     * 为什么是 2 字：只容版本排印 / 通假残留的个别出入；超过本阈值即判未命中（NotFound），
     * 避免把错引、跨段引文当成同源异文放过。
     */
    const val MAX_VARIANT_CHAR_DIFFS: Int = 2

    /** 引文 / 原文比对时剥除的排印标点与空白；标点为后人所加，不参与原文定位。 */
    private val QUOTE_PUNCTUATION = setOf(
        '，', '。', '、', '；', '：', '「', '」', '『', '』', '“', '”', '‘', '’',
        '（', '）', '《', '》', '〈', '〉', '·', '…', '—', '－', '!', '?', ',', '.', ';', ':',
        '(', ')', '[', ']', ' ', '\t', '\n',
    )

    /**
     * 判定入口：按 [QuotationProvenance] 五态返回结论。
     *
     * @param query     待判定查询（引文 + 查询侧书名 / 卷次 / 篇名）。
     * @param candidates 注入只读候选出处列表；仓内无真实库时由接线层折形传入。
     */
    fun check(query: ProvenanceQuery, candidates: List<ProvenanceSource>): QuotationProvenance {
        // 1. 引文为空：空串无法构成可比对引文，前置拦截，不进入候选遍历。
        if (query.quote.isBlank()) {
            return QuotationProvenance.InsufficientData(
                reason = "引文为空，无法进入出处比对",
                quote = query.quote,
                candidates = candidates,
            )
        }

        val normalizedQuote = normalizeText(query.quote)
        // 2. 引文过短：归一后不足门槛，短串无法唯一定位。
        if (normalizedQuote.length < MIN_QUOTE_LENGTH) {
            return QuotationProvenance.InsufficientData(
                reason = "引文归一后 ${normalizedQuote.length} 字，不足 $MIN_QUOTE_LENGTH 字，无法唯一定位",
                quote = query.quote,
                candidates = candidates,
            )
        }

        // 3. 候选全空：属于快照未灌，不能判「查无此书」，与 NotFound 区分。
        if (candidates.isEmpty()) {
            return QuotationProvenance.InsufficientData(
                reason = "候选出处列表为空，无可比对来源",
                quote = query.quote,
                candidates = candidates,
            )
        }

        // 4. 版本标识缺失：版本为空的出处不可回指版本，先整批剔除；剔完仍无候选即显式分支。
        val retained = candidates.filter { it.edition.isNotBlank() }
        if (retained.isEmpty()) {
            return QuotationProvenance.InsufficientData(
                reason = "候选出处版本标识全缺，无法回指版本",
                quote = query.quote,
                candidates = candidates,
            )
        }

        // 稳定排序：候选顺序不影响结论，Ambiguous 并列清单按固定键输出，保证两次校验确定性相等。
        // stableKey 为多段 List<String>，逐段字典序比较（书名 → 卷次 → 篇名 → 版本 → 锚点）。
        val ordered = retained.sortedWith { a, b ->
            val keyA = stableKey(a)
            val keyB = stableKey(b)
            for (index in keyA.indices) {
                val cmp = keyA[index].compareTo(keyB[index])
                if (cmp != 0) return@sortedWith cmp
            }
            0
        }

        val exacts = mutableListOf<ProvenanceSource>()
        val fragments = mutableListOf<ProvenanceSource>()
        val variants = mutableListOf<ProvenanceSource>()

        ordered.forEach { source ->
            if (!eligibilityMatches(query, source)) return@forEach
            val normalizedSource = normalizeText(source.registeredText)
            val diffs = charDiffs(normalizedQuote, normalizedSource)
            when {
                normalizedQuote == normalizedSource -> exacts.add(source)
                normalizedSource.contains(normalizedQuote) -> fragments.add(source)
                diffs.size <= MAX_VARIANT_CHAR_DIFFS -> variants.add(source)
                // 异文超阈值：降为未命中，不进 variants，交 NotFound 兜底。
            }
        }

        // 层级优先：全文 ＞ 片段 ＞ 异文；同层恰好一条出结论，多条并列 Ambiguous。
        return when {
            exacts.size == 1 -> QuotationProvenance.Verified(
                exacts.first(),
                fullSpan(normalizeText(exacts.first().registeredText)),
            )
            exacts.size > 1 -> QuotationProvenance.Ambiguous(exacts)
            fragments.size == 1 -> {
                val src = fragments.first()
                QuotationProvenance.Verified(
                    src,
                    fragmentSpan(normalizeText(src.registeredText), normalizedQuote),
                )
            }
            fragments.size > 1 -> QuotationProvenance.Ambiguous(fragments)
            variants.size == 1 -> {
                val src = variants.first()
                QuotationProvenance.Variant(
                    source = src,
                    diffs = charDiffs(normalizedQuote, normalizeText(src.registeredText)),
                    matchedSpan = alignedSpan(normalizedQuote, normalizeText(src.registeredText)),
                )
            }
            variants.size > 1 -> QuotationProvenance.Ambiguous(variants)
            else -> QuotationProvenance.NotFound(query.quote)
        }
    }

    /**
     * 候选资格对齐：书名归一后必须相等；查询侧卷次 / 篇名非空时，候选对应字段必须相等。
     * 卷次 / 篇名不符直接判未命中，不按邻近序号放宽。
     */
    private fun eligibilityMatches(query: ProvenanceQuery, source: ProvenanceSource): Boolean {
        if (normalizeTitle(query.bookTitle) != normalizeTitle(source.bookTitle)) return false
        if (query.volume.isNotBlank() && normalizeField(query.volume) != normalizeField(source.volume)) return false
        if (query.chapter.isNotBlank() && normalizeField(query.chapter) != normalizeField(source.chapter)) return false
        return true
    }

    /** 全文命中区间：起点 0，终点为归一后原文全长；不变式由调用方原文长度保证不越界。 */
    private fun fullSpan(normalizedSource: String): MatchedSpan =
        MatchedSpan(start = 0, endExclusive = normalizedSource.length)

    /** 片段命中区间：引文在归一原文内的子串位置；未找到子串时退回整段区间（资格分支已保证 contains）。 */
    private fun fragmentSpan(normalizedSource: String, normalizedQuote: String): MatchedSpan {
        val start = normalizedSource.indexOf(normalizedQuote)
        if (start < 0) return fullSpan(normalizedSource)
        return MatchedSpan(start = start, endExclusive = start + normalizedQuote.length)
    }

    /** 异文对齐区间：两侧归一串较短长度；增删字不拉长区间，避免越界。 */
    private fun alignedSpan(normalizedQuote: String, normalizedSource: String): MatchedSpan {
        val end = minOf(normalizedQuote.length, normalizedSource.length)
        return MatchedSpan(start = 0, endExclusive = end)
    }

    /**
     * 字级异文对齐：等长位置逐字比；多出的尾部字符按缺侧 null 逐条列出。
     * 抽为 internal 纯函数便于单测直接打中 diffs 内容。
     */
    internal fun charDiffs(a: String, b: String): List<VariantCharDiff> {
        val out = mutableListOf<VariantCharDiff>()
        val n = minOf(a.length, b.length)
        for (i in 0 until n) {
            if (a[i] != b[i]) out.add(VariantCharDiff(position = i, quoteChar = a[i], sourceChar = b[i]))
        }
        for (i in n until a.length) out.add(VariantCharDiff(position = i, quoteChar = a[i], sourceChar = null))
        for (i in n until b.length) out.add(VariantCharDiff(position = i, quoteChar = null, sourceChar = b[i]))
        return out
    }

    /** 书名归一：剥书名号、去空白；不做繁简 / 拼音归一（归后续消歧片）。 */
    internal fun normalizeTitle(raw: String): String {
        val stripped = raw.trim()
            .removeSurrounding("《", "》")
            .removeSurrounding("〈", "〉")
        return stripped.filterNot { it.isWhitespace() }
    }

    /** 卷次 / 篇名归一：去空白；卷次号保留原样逐字比，不做中文数字 ↔ 阿拉伯数字互转。 */
    internal fun normalizeField(raw: String): String = raw.trim().filterNot { it.isWhitespace() }

    /** 引文 / 原文归一：剥排印标点与空白；标点为后人所加，保留会让标点差异把同源引文误判成异文。 */
    internal fun normalizeText(raw: String): String =
        raw.trim().filter { it !in QUOTE_PUNCTUATION }

    /** 并列候选的稳定排序键：书名 → 卷次 → 篇名 → 版本 → 锚点；保证清单顺序与入参顺序无关。 */
    private fun stableKey(source: ProvenanceSource): List<String> = listOf(
        normalizeTitle(source.bookTitle),
        normalizeField(source.volume),
        normalizeField(source.chapter),
        source.edition.trim(),
        source.location,
    )
}
