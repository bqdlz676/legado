package io.legado.app.help.artifact

/**
 * W25 名物条目「出处可回源校验」纯函数（A 段写码期纯新增；沿用 W19 [ArtifactAssetIndex]
 * 的注入快照口径，本层不内置真实书籍全文、不联网取库）。
 *
 * ## 职责边界
 *
 * 仓内当前没有可回读的古籍引文库；按写码期口径，库内容由调用方以只读快照
 * [ArtifactCitationLibrary] 注入，本层只做三元（书名 / 篇名 / 引文）的归一化比对与
 * 四态判定，不下载、不内置种子全文、不做版本异文考订。
 *
 * ## 判定流程（顺序即分支优先级，前置分支拦截后置）
 *
 * 1. 字段齐全性：书名 / 篇名 / 引文任一 trim 后为空 → [ArtifactCitationCheck.MissingField]；
 * 2. 引文库为空 → [ArtifactCitationCheck.Uncheckable]（无库可比，区别于「库有但查不到」）；
 * 3. 跨卷引用 / 引文格式非法（过短 / 过长 / 归一后为空）→ [ArtifactCitationCheck.Uncheckable]；
 * 4. 书名在库中无任何候选（含简写放宽后）→ [ArtifactCitationCheck.Mismatch]（书名差异）；
 * 5. 篇名在候选内全部不匹配 → [ArtifactCitationCheck.Mismatch]（篇名差异）；
 * 6. 篇名命中而引文归一后仍不可比 → [ArtifactCitationCheck.Mismatch]（引文差异位）；
 * 7. 书名 + 篇名 + 引文归一后命中 → [ArtifactCitationCheck.Verified]（带回库内命中位置）。
 *
 * 纯 JVM：不 import Android / Compose / ui 包，普通 JVM 单测可直接构造快照断言。
 */

/** 出处三元的三个字段；缺字段清单与差异位均按本枚举逐项标注，禁止用空串冒充字段齐全。 */
enum class CitationField(
    /** 中文展示名，缺字段清单以此为准。 */
    val wire: String,
) {
    /** 书名（古籍名，允许带《》包裹，比对前统一剥除）。 */
    BOOK_TITLE("书名"),

    /** 篇名 / 卷次（如「卷一百三十」「项羽本纪」）。 */
    CHAPTER("篇名"),

    /** 引文片段（待回库比对的原文短句）。 */
    QUOTE("引文"),
    ;

    companion object {
        /** 三元固定顺序；缺字段清单与差异遍历按此序，避免各分支顺序漂移。 */
        val ORDERED: List<CitationField> = entries.toList()
    }
}

/**
 * 待校验出处三元（条目上登记的来源标注）。
 *
 * @param bookTitle 书名；允许带《》，比对前统一剥除。
 * @param chapter   篇名 / 卷次；跨卷标记由 [ArtifactCitationCheck.Uncheckable] 分支识别。
 * @param quote     引文片段；省略号、全半角、空白、常见异体字在归一化阶段统一处理。
 */
data class ArtifactCitation(
    val bookTitle: String,
    val chapter: String,
    val quote: String,
)

/**
 * 引文库内单条已核条目（注入快照中的一行；同书多篇由同名多条并存，不取首条）。
 *
 * @param bookTitle 库内登记书名（完整名，简写放宽以此为基准）。
 * @param chapter   库内登记篇名 / 卷次。
 * @param quote     库内登记引文原文。
 * @param location  命中位置回读锚点（卷次 / 行号 / 条目号），Verified 分支原样带回。
 */
data class ArtifactCitationSource(
    val bookTitle: String,
    val chapter: String,
    val quote: String,
    val location: String,
)

/** 注入的只读引文库；空列表表达「本域未灌库」，走 Uncheckable，不冒充查无此书。 */
data class ArtifactCitationLibrary(
    val entries: List<ArtifactCitationSource>,
)

/**
 * 单处差异记录。
 *
 * @param field    差异字段。
 * @param expected 条目登记的原始值（未归一，便于接线层回读原标注）。
 * @param actual   库内比对值；整串未命中时为库内候选名的并列清单。
 * @param position 归一后串内首个差异字符下标；整串未命中记 -1（位置无意义，不伪造下标）。
 */
data class CitationDiff(
    val field: CitationField,
    val expected: String,
    val actual: String,
    val position: Int,
)

/**
 * 出处校验结果；四类边界各占一个分支，不返回 null、不静默降级、不用「近似命中」冒充 Verified。
 */
sealed interface ArtifactCitationCheck {

    /** 三元全部命中：[hit] 为库内条目，[location] 回读其命中位置；[matchNote] 记命中口径。 */
    data class Verified(
        val hit: ArtifactCitationSource,
        val matchNote: String,
    ) : ArtifactCitationCheck

    /** 可比对但存在差异：[differences] 逐条列字段 + 差异位；多条并存时全部保留，不取首条近似。 */
    data class Mismatch(
        val citation: ArtifactCitation,
        val differences: List<CitationDiff>,
    ) : ArtifactCitationCheck

    /** 字段残缺：[missing] 指明缺哪个字段（固定顺序）；[raw] 保留原始三元便于接线层补录。 */
    data class MissingField(
        val missing: List<CitationField>,
        val raw: ArtifactCitation,
    ) : ArtifactCitationCheck

    /** 无法校验：[reason] 说明原因（无库 / 跨卷 / 格式非法 / 超长等），不降级为 Mismatch。 */
    data class Uncheckable(
        val reason: String,
        val raw: ArtifactCitation,
    ) : ArtifactCitationCheck
}

/**
 * 出处校验纯函数入口；无状态、无 IO，全部判定基于注入快照。
 *
 * 容差与归一规则集中在本对象常量区，阈值不散落调用点；改口径只改这里并回读 KDoc 依据。
 */
object ArtifactCitationChecker {

    /**
     * 书名简写允许的最小字数。
     * 为什么是 2 字：单字简称（如「史」「书」）在古籍里歧义过大，前缀放宽必误命中；
     * 两字及以上的常见简称（如「史记」「庄子」）才允许对库内全名做前缀匹配。
     */
    const val MIN_ABBREV_TITLE_LENGTH: Int = 2

    /**
     * 引文归一后最短字数。
     * 为什么是 2 字：一字短语在库内可能反复出现，无法唯一定位；短于本长度按格式非法处理。
     */
    const val QUOTE_MIN_LENGTH: Int = 2

    /**
     * 引文归一后最大字数。
     * 为什么是 120 字：分页注引常见为数十字短摘；超长串做模糊匹配容易跨段误命中，
     * 超出上界不做放宽，交 Uncheckable 由接线层截断或回库核对。
     */
    const val MAX_QUOTE_LENGTH: Int = 120

    /**
     * 归一后引文允许的最大编辑距离。
     * 为什么是 1：只容标点排印 / 异体残留的单字差异；两字及以上出入即判 Mismatch，
     * 避免把异文、错引当成同源放过。
     */
    const val MAX_QUOTE_EDIT_DISTANCE: Int = 1

    /**
     * 常见异体 / 通假字归一表。
     * 为什么只收这几对：只登记古籍排印中最高频、字形关系明确的异体字；不在表内的
     * 异体字不猜，保留原字符交 Mismatch 分支，避免把未核实的字当作同义放过。
     */
    val COMMON_VARIANT_CHARS: Map<Char, Char> = mapOf(
        '羣' to '群',
        '爲' to '为',
        '裏' to '里',
        '迴' to '回',
        '徧' to '遍',
        '跡' to '迹',
    )

    /** 省略号异体（含单 / 双省略号、英文三点、圆圈点）；归一阶段整段剥除，只留前后实义段。 */
    private val ELLIPSIS_REGEX = Regex("(……|\\.\\.\\.|。。。|・・・|…)+")

    /** 引文比对时剥除的排印标点；标点为后人所加，不参与原文定位。 */
    private val QUOTE_PUNCTUATION = setOf(
        '，', '。', '、', '；', '：', '「', '」', '『', '』', '“', '”', '‘', '’',
        '（', '）', '《', '》', '·', '…', '—', '－', '!', '?', ',', '.', ';', ':',
        '(', ')', '[', ']', ' ',
    )

    /** 跨卷引用标记：两个「卷」字之间用 / 、 ， - 分隔，或显式标注「跨卷」。 */
    private val CROSS_VOLUME_REGEX = Regex("卷[一二三四五六七八九十百千0-9]+\\s*[/、,，-]\\s*卷")

    /**
     * 校验入口：按 [ArtifactCitationCheck] 四态返回结论。
     *
     * @param library 注入只读引文库；仓内无真实库时由接线层折形传入。
     * @param citation 待校验三元。
     */
    fun check(
        library: ArtifactCitationLibrary,
        citation: ArtifactCitation,
    ): ArtifactCitationCheck {
        // 1. 字段齐全性：任一为空先列缺字段，不进入比对（空串无法构成可回源标注）。
        val missing = CitationField.ORDERED.filter { valueOf(citation, it).isBlank() }
        if (missing.isNotEmpty()) {
            return ArtifactCitationCheck.MissingField(missing, citation)
        }

        // 2. 无引文库：属于数据未灌，不能判「查无此书」，交 Uncheckable 由上层补库。
        if (library.entries.isEmpty()) {
            return ArtifactCitationCheck.Uncheckable("引文库为空（未灌库），无可比对的出处条目", citation)
        }

        // 3. 跨卷引用：单卷条目无法回源定位，显式标注原因，不拆成两条分别校验。
        if (isCrossVolume(citation.chapter)) {
            return ArtifactCitationCheck.Uncheckable(
                "篇名「${citation.chapter}」属跨卷引用，单卷条目无法回源定位",
                citation,
            )
        }

        val normalizedQuote = normalizeQuote(citation.quote)
        // 3b. 引文过短：归一后不足门槛，格式非法，无法在库内唯一定位。
        if (normalizedQuote.length < QUOTE_MIN_LENGTH) {
            return ArtifactCitationCheck.Uncheckable(
                "引文归一后不足 $QUOTE_MIN_LENGTH 字，格式非法，无法定位",
                citation,
            )
        }
        // 3c. 引文超长：超出上界不做模糊匹配，避免长串跨段误命中。
        if (normalizedQuote.length > MAX_QUOTE_LENGTH) {
            return ArtifactCitationCheck.Uncheckable(
                "引文归一后 ${normalizedQuote.length} 字，超出 $MAX_QUOTE_LENGTH 字上界，不做模糊匹配",
                citation,
            )
        }

        // 4. 书名候选：逐字命中优先，未命中再走简写前缀放宽。
        val title = normalizeTitle(citation.bookTitle)
        val candidates = library.entries.filter { titleMatches(title, normalizeTitle(it.bookTitle)) }
        if (candidates.isEmpty()) {
            val known = library.entries.joinToString("、") { it.bookTitle }
            return ArtifactCitationCheck.Mismatch(
                citation = citation,
                differences = listOf(
                    CitationDiff(CitationField.BOOK_TITLE, citation.bookTitle, known, -1),
                ),
            )
        }

        // 5. 篇名比对：归一后逐字相等；篇号不一致直接列差异，不按篇章序号邻近放宽。
        val chapterNorm = normalizeChapter(citation.chapter)
        val chapterHits = candidates.filter { normalizeChapter(it.chapter) == chapterNorm }
        if (chapterHits.isEmpty()) {
            val actual = candidates.joinToString("、") { it.chapter }
            return ArtifactCitationCheck.Mismatch(
                citation = citation,
                differences = listOf(
                    CitationDiff(CitationField.CHAPTER, citation.chapter, actual, -1),
                ),
            )
        }

        // 6. 引文比对：候选内任一条命中即 Verified；全不命中取首候选报引文差异位。
        chapterHits.forEach { source ->
            if (quoteMatches(normalizedQuote, normalizeQuote(source.quote))) {
                return ArtifactCitationCheck.Verified(
                    hit = source,
                    matchNote = "书名 / 篇名 / 引文归一后命中",
                )
            }
        }

        val nearest = chapterHits.first()
        val pos = firstDiffPosition(normalizedQuote, normalizeQuote(nearest.quote))
        return ArtifactCitationCheck.Mismatch(
            citation = citation,
            differences = listOf(
                CitationDiff(CitationField.QUOTE, citation.quote, nearest.quote, pos),
            ),
        )
    }

    /** 按字段取三元原始值；抽出便于缺字段遍历与差异回读。 */
    private fun valueOf(citation: ArtifactCitation, field: CitationField): String = when (field) {
        CitationField.BOOK_TITLE -> citation.bookTitle
        CitationField.CHAPTER -> citation.chapter
        CitationField.QUOTE -> citation.quote
    }

    /** 书名归一：剥书名号、去空白、全角转半角；不做繁简 / 拼音归一（归后续消歧片）。 */
    internal fun normalizeTitle(raw: String): String {
        val stripped = raw.trim()
            .removeSurrounding("《", "》")
            .removeSurrounding("〈", "〉")
        return normalizeWidth(stripped).filterNot { it.isWhitespace() }
    }

    /** 篇名归一：去空白、全角转半角；卷次号保留原样逐字比，不做数字中文 ↔ 阿拉伯互转。 */
    internal fun normalizeChapter(raw: String): String =
        normalizeWidth(raw.trim()).filterNot { it.isWhitespace() }

    /**
     * 引文归一：全角转半角 → 剥省略号异体 → 异体字归一 → 剥排印标点与空白。
     * 为什么标点整段剥除：引文比对定位的是原文实义字，标点为后人所加，保留会让
     * 全半角标点差异把同源引文误判成 Mismatch。
     */
    internal fun normalizeQuote(raw: String): String {
        var s = normalizeWidth(raw.trim())
        s = ELLIPSIS_REGEX.replace(s, "")
        COMMON_VARIANT_CHARS.forEach { (from, to) -> s = s.replace(from, to) }
        return s.filter { it !in QUOTE_PUNCTUATION }
    }

    /**
     * 书名匹配：逐字相等，或条目简称为库内全名前缀且长度达 [MIN_ABBREV_TITLE_LENGTH]。
     * 反向不放宽（库名是条目前缀不视作简写），避免库内短名被条目长串误命中。
     */
    internal fun titleMatches(citationTitle: String, libTitle: String): Boolean {
        if (citationTitle.isEmpty() || libTitle.isEmpty()) return false
        if (citationTitle == libTitle) return true
        return citationTitle.length >= MIN_ABBREV_TITLE_LENGTH &&
            libTitle.startsWith(citationTitle)
    }

    /**
     * 引文匹配：归一后相等 / 互相包含，或编辑距离在 [MAX_QUOTE_EDIT_DISTANCE] 以内。
     * 包含关系覆盖「条目引文为库内引文片段」的摘引场景；编辑距离只容单字排印残留。
     */
    internal fun quoteMatches(candidate: String, source: String): Boolean {
        if (candidate.isEmpty() || source.isEmpty()) return false
        if (candidate == source) return true
        if (source.contains(candidate) || candidate.contains(source)) return true
        return editDistance(candidate, source) <= MAX_QUOTE_EDIT_DISTANCE
    }

    /** 是否跨卷引用；抽出为内部纯函数便于单测直接打中 Uncheckable 分支。 */
    internal fun isCrossVolume(chapter: String): Boolean =
        chapter.contains("跨卷") || CROSS_VOLUME_REGEX.containsMatchIn(chapter)

    /** 全角 ASCII（U+FF01–U+FF5E）转半角；全角空格转普通空格；其余字符原样保留。 */
    internal fun normalizeWidth(raw: String): String = buildString(raw.length) {
        raw.forEach { ch ->
            val code = ch.code
            when {
                code in 0xFF01..0xFF5E -> append((code - 0xFEE0).toChar())
                code == 0x3000 -> append(' ')
                else -> append(ch)
            }
        }
    }

    /** 归一后两串首个差异下标；等长且全等返回 -1，长度不等时差异位取较短串长度。 */
    internal fun firstDiffPosition(a: String, b: String): Int {
        val n = minOf(a.length, b.length)
        for (i in 0 until n) {
            if (a[i] != b[i]) return i
        }
        return if (a.length == b.length) -1 else n
    }

    /**
     * Levenshtein 编辑距离（滚动两行 DP）。
     * 为什么限量：长度差已超容差时直接返回超界值，不再跑完整 DP；引文比对为纯函数热路径。
     */
    internal fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (kotlin.math.abs(a.length - b.length) > MAX_QUOTE_EDIT_DISTANCE) {
            return MAX_QUOTE_EDIT_DISTANCE + 1
        }
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            prev = cur
        }
        return prev[b.length]
    }
}
