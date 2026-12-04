package io.legado.app.core.text.layout.quote

/** 开引号：直角括号与弯引号两套并存，底本转写不统一，两套都认。 */
private val OPEN_QUOTES = charArrayOf('「', '『', '“', '‘', '"', '\'')

/** 闭引号：与开引号成对；直引号 " ' 开闭同形，按出现次序配平。 */
private val CLOSE_QUOTES = charArrayOf('」', '』', '”', '’', '"', '\'')

/** 引出语后缀：行末以这些词收束、下一行起为引文；长后缀先判，避免「诗云」被「云」截短。 */
private val LEAD_SUFFIXES = listOf("诗云", "传曰", "诗曰", "云", "曰")

/** 句读停顿字符：缺句读短行判止时，含这些标点的行不算短行。 */
private val CLAUSE_PUNCT = charArrayOf('，', '。', '、', '；', '：', '！', '？')

/** 缺句读短行的实字上限：短到无句读即视为引文收束，不再向后吞正文。 */
private const val SHORT_LINE_MAX_CHARS = 6

/** 出处书名号：尾行出现《...》即拆作出处，挂块尾小字。 */
private val SOURCE_BOOK = Regex("《[^》]+》")

/**
 * 引文块扫描结果。
 *
 * @property blocks 判定成立的引文块，序与原文一致。
 * @property failed 形似引文起始、但证据不足未能成块的候选数；不强行成块，留待正文排版路径。
 */
data class QuoteScanResult(val blocks: List<QuoteBlock>, val failed: Int)

/**
 * 引文块识别器：从原始行判定成段引文的起讫、引出语、出处与嵌套层数。
 * 纯文本特征判定，不读资产、不联网、不依赖既有排版包；判不准一律返回 null。
 */
class QuoteDetect {

    /**
     * 扫描整段原始行：成块的收进 [QuoteScanResult.blocks]；形似引文却证据不足的计入
     * [QuoteScanResult.failed]。空输入直出空结果，不抛异常。
     */
    fun scan(rawLines: List<String>): QuoteScanResult {
        val lines = rawLines.map { it.trim() }.filter { it.isNotEmpty() }
        val blocks = mutableListOf<QuoteBlock>()
        var failed = 0
        var i = 0
        while (i < lines.size) {
            if (!looksLikeStart(lines[i])) {
                i += 1
                continue
            }
            val detection = detectInternal(lines.drop(i))
            if (detection == null) {
                failed += 1
                i += 1
            } else {
                blocks += detection.block
                i += detection.consumed
            }
        }
        return QuoteScanResult(blocks, failed)
    }

    /** 判定一段候选行是否成块；证据不足返回 null，不抛异常。纯函数，不改入参。 */
    fun detect(candidate: List<String>): QuoteBlock? = detectInternal(candidate)?.block

    /** 内部判定：连同实际吃掉的候选行数一并返回，供扫描器推进游标。 */
    private fun detectInternal(candidate: List<String>): Detection? {
        val lines = candidate.map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null

        var lead: String? = null
        var bodyStart = 0
        val first = lines.first()
        val openIdx = first.indexOfAny(OPEN_QUOTES)
        when {
            openIdx >= 0 -> {
                // 同行引出语：开引号之前的前缀（去冒号逗点）即引出语。
                val prefix = first.substring(0, openIdx).trim('：', ':', '，', ' ', '　')
                if (prefix.isNotEmpty()) lead = prefix
            }
            isLeadLine(first) -> {
                // 独立引出语行：引文自下一行起；引出语后无内容则证据不足。
                lead = first.trimEnd('：', ':', '，', ' ', '　')
                bodyStart = 1
                if (bodyStart >= lines.size) return null
            }
            else -> return null
        }

        // 收集正文直到闭合引号或缺句读短行；到候选末尾仍无收束即未闭合，不强行成块。
        val body = mutableListOf<String>()
        var closeIdx = -1
        for (k in bodyStart until lines.size) {
            body += lines[k]
            if (hasCloseQuote(lines[k]) || isShortNoPunct(lines[k])) {
                closeIdx = k
                break
            }
        }
        if (closeIdx < 0) return null

        // 出处：末行闭合引号之后的书名号注记，或独立出处尾行；拆出后正文不得为空。
        var source: String? = null
        val last = body.last()
        val tailSource = extractSource(last)
        when {
            tailSource.first != null -> {
                source = tailSource.first
                body[body.lastIndex] = tailSource.second
            }
            isSourceLine(last) -> {
                source = last
                body.removeAt(body.lastIndex)
                if (body.isEmpty()) return null
            }
        }

        val depth = nestingDepth(body)
        val block = QuoteBlock(lead, body, rawDepth = depth, source = source)
        val consumed = body.size + (if (lead != null && openIdx < 0) 1 else 0) + (if (source != null && isSourceLine(last)) 1 else 0)
        return Detection(block, consumed)
    }

    /** 行首是否像引文起始：含开引号，或以引出语后缀收束。 */
    private fun looksLikeStart(line: String): Boolean =
        line.any { it in OPEN_QUOTES } || isLeadLine(line)

    /** 行末是否为引出语后缀；先剥掉收尾冒号逗点再匹配，长后缀优先。 */
    private fun isLeadLine(line: String): Boolean {
        val stem = line.trimEnd('：', ':', '，', ' ', '　')
        return LEAD_SUFFIXES.any { stem.endsWith(it) }
    }

    /** 行内是否含闭引号。 */
    private fun hasCloseQuote(line: String): Boolean = line.any { it in CLOSE_QUOTES }

    /** 实字数（去标点与空白）；短行判止只认实字，避免句读干扰。 */
    private fun contentLength(line: String): Int =
        line.count { it !in CLAUSE_PUNCT && !it.isWhitespace() }

    /** 缺句读短行：实字 ≤ 上限且不含句读标点，视为引文自然收束。 */
    private fun isShortNoPunct(line: String): Boolean =
        contentLength(line) <= SHORT_LINE_MAX_CHARS && line.none { it in CLAUSE_PUNCT }

    /** 嵌套深度：按开闭引号配平取最大层数；无括号嵌套时为第一层。 */
    private fun nestingDepth(lines: List<String>): Int {
        var current = 0
        var max = 1
        for (line in lines) {
            for (ch in line) {
                if (ch in OPEN_QUOTES) {
                    current += 1
                    max = maxOf(max, current)
                } else if (ch in CLOSE_QUOTES) {
                    current = (current - 1).coerceAtLeast(0)
                }
            }
        }
        return max
    }

    /** 末行闭引号之后的书名号注记；返回（出处, 清理后正文行）。 */
    private fun extractSource(text: String): Pair<String?, String> {
        val closePos = lastCloseQuote(text) ?: return null to text
        val tail = text.substring(closePos + 1).trim(' ', '　', '，', '。')
        val book = SOURCE_BOOK.find(tail) ?: return null to text
        return book.value to text.substring(0, closePos + 1)
    }

    /** 最后一个闭引号下标；无则 null。 */
    private fun lastCloseQuote(text: String): Int? {
        var hit: Int? = null
        for (i in text.indices) if (text[i] in CLOSE_QUOTES) hit = i
        return hit
    }

    /** 独立出处行：以书名号或括号书名号起头。 */
    private fun isSourceLine(line: String): Boolean =
        line.startsWith("《") || line.startsWith("（《") || line.startsWith("(《")

    private data class Detection(val block: QuoteBlock, val consumed: Int)
}
