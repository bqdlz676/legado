package io.legado.app.core.search

/**
 * 检索词规整纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：搜索框拿到的是用户手敲的原始串——混着全半角、繁简、大小写、多余空白，
 * 还可能带引号短语或结尾通配；若把这份脏串直接送进匹配层，同一句检索会因写法不同而
 * 漏召回。本件把原始串规整为一份可匹配的检索项序列（精确短语 / 普通词项 / 前缀通配词项），
 * 并把所有边界钉进 sealed 结论，供召回层直接消费。
 *
 * 〔分工边界〕
 * - 本件只做**检索词表层规整**：字符归并、语法识别、条目切分；不做分词、不读索引、不做
 *   排名融合、不抓召回 id。
 * - 异体检索键（形近 / 部件容错）由 `core.compute.GlyphSearchKey` 负责；本件不重复实现、
 *   不引用其任何符号，两条链路在召回层再汇合。
 *
 * 〔规整口径，按序执行〕
 * 1. 全角 ASCII / 全角空格 → 半角；
 * 2. 繁体高频字 → 简体（内置高频映射表，未收录 CJK 字保留原样并记入 [QueryNormalizeResult.Normalized.unmappedChars] 留痕）；
 * 3. 大小写折叠（Unicode 简单小写映射，不走区域性大小写规则，保证结果确定）；
 * 4. 引号外连续空白压成一个、首尾空白裁掉；引号内部空白不压缩，原样保留。
 *
 * 〔语法〕
 * - 英文双引号 `"…"` 或中文角括号 `「…」` 包裹的内容 → 精确短语 [QueryEntry.Phrase]，内部空白不压；
 * - 词项以 `*` 结尾 → 前缀通配 [QueryEntry.Term.prefixWildcard]，`*` 本身不计入词面；
 * - 其余按空白切分为普通词项。
 *
 * 〔边界〕sealed 四态，禁 `null` / 静默降级 / 空白态：全空白 → [QueryNormalizeResult.Empty]；
 * 引号未闭合 → [QueryNormalizeResult.SyntaxError]（给原始串与出错位置，不猜意图）；
 * 词项数超 [MAX_ENTRIES] 或原始串超 [MAX_RAW_LENGTH] → [QueryNormalizeResult.Overflow]
 * （不做静默截断）；规整成功 → [QueryNormalizeResult.Normalized]。
 *
 * 纯函数、确定性：同一输入两次调用结论逐字段一致；不联网、不读时钟、不依赖分词库或第三方库；
 * 对象内不持有可变状态，可并发调用。
 */
object QueryNormalizer {

    /** 单次检索允许的最大条目数（短语与词项各计一条）；超出落 [OverflowKind.TERM_COUNT]，不静默截断。 */
    const val MAX_ENTRIES: Int = 16

    /** 原始检索串允许的最大字符数；超出落 [OverflowKind.RAW_LENGTH]，不做截断兜底。 */
    const val MAX_RAW_LENGTH: Int = 256

    /**
     * 繁简高频映射表：只收检索场景最常见的繁体字；未收录字按「保留原样 + 留痕」处理，
     * 不靠残缺映射猜简体。全量字表另单扩充，改口径只改本表并回读本 KDoc 依据。
     */
    private val TRADITIONAL_TO_SIMPLIFIED: Map<Char, Char> = mapOf(
        '臺' to '台', '灣' to '湾', '國' to '国', '學' to '学', '書' to '书',
        '說' to '说', '話' to '话', '讀' to '读', '見' to '见', '視' to '视',
        '聞' to '闻', '風' to '风', '雲' to '云', '龍' to '龙', '門' to '门',
        '問' to '问', '時' to '时', '間' to '间', '為' to '为', '於' to '于',
        '從' to '从', '對' to '对', '個' to '个', '們' to '们', '來' to '来',
        '過' to '过', '還' to '还', '這' to '这', '著' to '着', '與' to '与',
        '萬' to '万', '億' to '亿', '後' to '后', '裡' to '里', '體' to '体',
        '軍' to '军', '將' to '将', '戰' to '战', '場' to '场', '畫' to '画',
        '筆' to '笔', '紙' to '纸', '網' to '网', '頁' to '页', '題' to '题',
        '點' to '点', '線' to '线', '電' to '电', '腦' to '脑', '機' to '机',
        '構' to '构', '種' to '种', '類' to '类', '務' to '务', '製' to '制',
        '複' to '复', '雜' to '杂', '難' to '难', '觀' to '观', '論' to '论',
        '語' to '语', '認' to '认', '識' to '识', '變' to '变', '遷' to '迁',
        '選' to '选', '舉' to '举', '舊' to '旧', '譯' to '译', '辭' to '辞',
        '藝' to '艺', '節' to '节', '範' to '范', '圍' to '围', '圖' to '图',
    )

    /** 英文双引号定界符；与中文角括号 [CORNER_OPEN] / [CORNER_CLOSE] 同属短语包裹符。 */
    private const val DOUBLE_QUOTE: Char = '"'

    /** 中文角括号开符；成对出现才构成短语，未闭合落语法错误态。 */
    private const val CORNER_OPEN: Char = '「'

    /** 中文角括号闭符；与 [CORNER_OPEN] 配对。 */
    private const val CORNER_CLOSE: Char = '」'

    /** 前缀通配符；只在词项末尾出现时识别为通配，出现在词面中部按普通字符保留。 */
    private const val WILDCARD: Char = '*'

    /** 扫描器所处的短语包裹状态；未包裹时在词项缓冲区累积字符。 */
    private sealed interface QuoteState {
        /** 未处于任何引号内。 */
        data object Outside : QuoteState

        /** 处于英文双引号内；记录开引号在折叠串中的下标。 */
        data class InsideDouble(val openingIndex: Int) : QuoteState

        /** 处于中文角括号内；记录开角括号在折叠串中的下标。 */
        data class InsideCorner(val openingIndex: Int) : QuoteState
    }

    /**
     * 规整入口：把用户原始检索串转为 sealed 结论。
     *
     * @param raw 原始检索串；`null` 按空查询态处理（结论里不出现 `null` 字段）
     * @return 四态之一：[QueryNormalizeResult.Normalized] / [QueryNormalizeResult.Empty] /
     *         [QueryNormalizeResult.SyntaxError] / [QueryNormalizeResult.Overflow]
     */
    fun normalize(raw: String?): QueryNormalizeResult {
        if (raw == null) {
            return QueryNormalizeResult.Empty(raw = "", reason = "输入为 null，按空查询处理")
        }
        if (raw.length > MAX_RAW_LENGTH) {
            return QueryNormalizeResult.Overflow(
                raw = raw,
                kind = OverflowKind.RAW_LENGTH,
                detail = "原始串 ${raw.length} 字符，超过上限 $MAX_RAW_LENGTH",
            )
        }

        val folded = StringBuilder(raw.length)
        val unmapped = LinkedHashSet<Char>()
        for (ch in raw) {
            val foldedChar = foldChar(ch)
            folded.append(foldedChar)
            if (isCjk(ch) && !TRADITIONAL_TO_SIMPLIFIED.containsKey(ch)) {
                unmapped.add(ch)
            }
        }

        val trimmed = folded.toString().trim()
        if (trimmed.isEmpty()) {
            return QueryNormalizeResult.Empty(raw = raw, reason = "折叠裁剪后整串为空白")
        }

        return when (val parse = parseTokens(trimmed)) {
            is ParseOutcome.Error -> QueryNormalizeResult.SyntaxError(
                raw = raw,
                openingIndex = parse.openingIndex,
                message = parse.message,
            )
            is ParseOutcome.Tokens -> {
                when {
                    parse.entries.size > MAX_ENTRIES -> QueryNormalizeResult.Overflow(
                        raw = raw,
                        kind = OverflowKind.TERM_COUNT,
                        detail = "条目数 ${parse.entries.size}，超过上限 $MAX_ENTRIES",
                    )
                    parse.entries.isEmpty() -> QueryNormalizeResult.Empty(
                        raw = raw,
                        reason = "未解析出任何检索条目",
                    )
                    else -> QueryNormalizeResult.Normalized(
                        entries = parse.entries,
                        policy = MatchPolicy.AnyOf,
                        unmappedChars = unmapped.toList(),
                    )
                }
            }
        }
    }

    /** 解析结果内部形态：要么语法错误（带回溯位置），要么已切好的条目列表。 */
    private sealed interface ParseOutcome {
        data class Error(val openingIndex: Int, val message: String) : ParseOutcome
        data class Tokens(val entries: List<QueryEntry>) : ParseOutcome
    }

    /** 逐字符扫描折叠串，切出短语 / 词项；引号未闭合时显式报错，不猜用户意图。 */
    private fun parseTokens(text: String): ParseOutcome {
        val entries = mutableListOf<QueryEntry>()
        var plain = StringBuilder()
        var plainStart = -1
        var phrase = StringBuilder()
        var state: QuoteState = QuoteState.Outside
        var parseError: ParseOutcome.Error? = null

        fun flushPlain() {
            val token = plain.toString().trimEnd()
            plain = StringBuilder()
            val start = plainStart
            plainStart = -1
            if (token.isEmpty()) return
            if (token == WILDCARD.toString()) {
                parseError = ParseOutcome.Error(
                    openingIndex = start,
                    message = "前缀通配词项为空：单独的 * 不构成检索词",
                )
                return
            }
            entries += tokenToEntry(token)
        }

        for (index in text.indices) {
            val ch = text[index]
            when (state) {
                is QuoteState.Outside -> when {
                    ch.isWhitespace() -> flushPlain()
                    ch == DOUBLE_QUOTE -> {
                        flushPlain()
                        phrase = StringBuilder()
                        state = QuoteState.InsideDouble(index)
                    }
                    ch == CORNER_OPEN -> {
                        flushPlain()
                        phrase = StringBuilder()
                        state = QuoteState.InsideCorner(index)
                    }
                    else -> {
                        if (plain.isEmpty()) plainStart = index
                        plain.append(ch)
                    }
                }

                is QuoteState.InsideDouble -> when {
                    ch == DOUBLE_QUOTE -> {
                        when (val closed = closePhrase(phrase.toString(), start = state.openingIndex + 1, end = index)) {
                            is PhraseOutcome.Error -> return ParseOutcome.Error(closed.openingIndex, closed.message)
                            is PhraseOutcome.Phrase -> entries += closed.entry
                        }
                        state = QuoteState.Outside
                    }
                    else -> phrase.append(ch)
                }

                is QuoteState.InsideCorner -> when {
                    ch == CORNER_CLOSE -> {
                        when (val closed = closePhrase(phrase.toString(), start = state.openingIndex + 1, end = index)) {
                            is PhraseOutcome.Error -> return ParseOutcome.Error(closed.openingIndex, closed.message)
                            is PhraseOutcome.Phrase -> entries += closed.entry
                        }
                        state = QuoteState.Outside
                    }
                    else -> phrase.append(ch)
                }
            }
        }

        parseError?.let { return it }
        return when (state) {
            is QuoteState.Outside -> {
                flushPlain()
                parseError ?: ParseOutcome.Tokens(entries)
            }
            is QuoteState.InsideDouble -> ParseOutcome.Error(
                openingIndex = state.openingIndex,
                message = "英文双引号未闭合",
            )
            is QuoteState.InsideCorner -> ParseOutcome.Error(
                openingIndex = state.openingIndex,
                message = "中文角括号「」未闭合",
            )
        }
    }

    /** 短语关闭结果内部形态：成功给条目，失败给位置与说明；不抛异常、不丢原始内容。 */
    private sealed interface PhraseOutcome {
        data class Phrase(val entry: QueryEntry.Phrase) : PhraseOutcome
        data class Error(val openingIndex: Int, val message: String) : PhraseOutcome
    }

    /**
     * 关闭一段短语：空短语显式报错；否则落成 [QueryEntry.Phrase]，并把短语内部按空白
     * 切出的片段记入 `internalTerms`，显式标注「短语与其内部切词互为备选」。
     */
    private fun closePhrase(
        body: String,
        start: Int,
        end: Int,
    ): PhraseOutcome {
        if (body.trim().isEmpty()) {
            return PhraseOutcome.Error(
                openingIndex = start - 1,
                message = "空短语：包裹内容为空或全为空白",
            )
        }
        val internalTerms = body.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return PhraseOutcome.Phrase(
            QueryEntry.Phrase(
                text = body,
                sourceStart = start,
                sourceEnd = end,
                internalTerms = internalTerms,
            )
        )
    }

    /** 普通词项转条目：结尾 `*` 识别为前缀通配；`*` 本身不计入词面。 */
    private fun tokenToEntry(token: String): QueryEntry.Term {
        return if (token.endsWith(WILDCARD)) {
            QueryEntry.Term(text = token.dropLast(1), prefixWildcard = true)
        } else {
            QueryEntry.Term(text = token, prefixWildcard = false)
        }
    }

    /** 单字符规整：全角 → 半角；繁体高频字 → 简体；统一小写折叠；其余原样保留。 */
    private fun foldChar(ch: Char): Char {
        val half = when {
            ch.code in 0xFF01..0xFF5E -> Char(ch.code - 0xFEE0)
            ch == '　' -> ' '
            else -> ch
        }
        val simplified = TRADITIONAL_TO_SIMPLIFIED[half] ?: half
        return simplified.lowercaseChar()
    }

    /** 判断是否 CJK 统一表意文字（含常用扩展 A）；仅用于未收录字留痕，不做字形容错。 */
    private fun isCjk(ch: Char): Boolean {
        val code = ch.code
        return code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF
    }
}

/**
 * 检索规整结论（sealed 四态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 */
sealed interface QueryNormalizeResult {

    /**
     * 空查询态：输入全空白（或规整后无任何条目）。带原始串与原因，供上层提示用户，
     * 不返回空 list 让匹配层自行猜。
     */
    data class Empty(
        val raw: String,
        val reason: String,
    ) : QueryNormalizeResult

    /**
     * 语法错误态：引号 / 角括号未闭合（或空短语）。给出原始串、出错位置下标与说明；
     * 不补全引号、不猜测用户意图，交上层提示修正。
     */
    data class SyntaxError(
        val raw: String,
        val openingIndex: Int,
        val message: String,
    ) : QueryNormalizeResult

    /**
     * 超限态：原始串超长或条目数超限；不做静默截断，保留原始串与超限明细供上层拒绝或提示。
     */
    data class Overflow(
        val raw: String,
        val kind: OverflowKind,
        val detail: String,
    ) : QueryNormalizeResult

    /**
     * 规整成功态：可匹配条目序列 + 命中关系 + 未收录字留痕。
     *
     * @param entries 短语与词项组成的有序序列；顺序保持用户输入顺序
     * @param policy 条目间命中关系：[MatchPolicy.AnyOf] 表示命中任一条目即算命中
     * @param unmappedChars 繁简表未收录、原样保留的 CJK 字（按首次出现顺序去重）
     */
    data class Normalized(
        val entries: List<QueryEntry>,
        val policy: MatchPolicy,
        val unmappedChars: List<Char>,
    ) : QueryNormalizeResult
}

/** 超限类别：原始串超长，或解析出的条目数超上限。 */
enum class OverflowKind {
    /** 原始检索串字符数超过 [QueryNormalizer.MAX_RAW_LENGTH]。 */
    RAW_LENGTH,

    /** 规整后条目数超过 [QueryNormalizer.MAX_ENTRIES]。 */
    TERM_COUNT,
}

/** 条目间命中关系口径；短语与其内部切词按备选关系并列，任一命中即算命中。 */
enum class MatchPolicy {
    /** 或关系：命中序列中任一条目即算本次检索命中（短语与词项互为备选）。 */
    AnyOf,
}

/**
 * 单个可匹配检索条目（sealed：精确短语 / 普通词项两种形态，互不混用）。
 */
sealed interface QueryEntry {

    /** 规整后可参与匹配的可见文本；短语保留内部空白，词项已完成大小写 / 全半角 / 繁简折叠。 */
    val text: String

    /**
     * 精确短语：引号 / 角括号包裹的整段内容，内部空白不压缩；命中要求整段连续出现。
     *
     * @param sourceStart 短语正文在折叠串中的起始下标（半开区间起点）
     * @param sourceEnd 短语闭界定界符在折叠串中的下标（半开区间终点）
     * @param internalTerms 短语内部按空白切出的片段；与短语互为备选，显式标注并存关系
     */
    data class Phrase(
        override val text: String,
        val sourceStart: Int,
        val sourceEnd: Int,
        val internalTerms: List<String>,
    ) : QueryEntry

    /**
     * 普通词项（含前缀通配）。
     *
     * @param prefixWildcard `true` 表示原文以 `*` 结尾，按前缀匹配；`false` 为整词匹配
     */
    data class Term(
        override val text: String,
        val prefixWildcard: Boolean,
    ) : QueryEntry
}
