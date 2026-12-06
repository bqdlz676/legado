package io.legado.app.core.text.sentence

/**
 * 古汉语句读切分内核：给上层「句级锚点」提供半开区间句列（纯 Kotlin 标准库，零平台依赖）。
 *
 * 切分规则：
 * - 断句标点见 [SentenceProfile.isBreakChar]；
 * - 引号 / 书名号 / 括号内不断（配对表见 [SentenceBrackets]），嵌套按栈顶匹配；
 * - 连续断句标点不产生空句：标点串整体跳过，下一句从串后起算；
 * - 结尾无标点也算一句，末句上界取片段长度。
 *
 * 〔与既有件划界〕段落边界归 `core.compute.ParagraphSegmenter`；句读层级、对仗、韵脚
 * 归 `core.compute.ProsodySentenceSplitter`。本件只在已切好的片段内出扁平句列，
 * 不判层级、不补推断断点、不出韵律标注。
 *
 * 纯函数单趟扫描：不读文件 / 网络 / 时钟，不持全局状态；同一输入产出唯一句列。
 */
class SentenceSplitter(private val profile: SentenceProfile = SentenceProfile.Default) {

    /**
     * 切分入口：返回有序句列，偏移口径与 [Sentence] 一致。空片段返回空表，不抛异常、
     * 不出占位句；句列顺序与原文逐字对齐。
     */
    fun split(source: String): List<Sentence> {
        if (source.isEmpty()) return emptyList()

        val starts = mutableListOf<Int>()
        val ends = mutableListOf<Int>()
        scanSentenceRanges(source, profile) { start, end ->
            starts += start
            ends += end
        }

        // 极短句合并：短句与下一句并成跨区间句；末句无后继则原样保留。
        val sentences = mutableListOf<Sentence>()
        var k = 0
        while (k < starts.size) {
            val s = starts[k]
            val e = ends[k]
            val mergeNext = profile.shortMergeThreshold > 0 &&
                (e - s) < profile.shortMergeThreshold && k + 1 < starts.size
            if (mergeNext) {
                val nextEnd = ends[k + 1]
                sentences += Sentence(source.substring(s, nextEnd), s, nextEnd, sentences.size)
                k += 2
            } else {
                sentences += Sentence(source.substring(s, e), s, e, sentences.size)
                k += 1
            }
        }
        return sentences
    }
}

/**
 * 配对括号 / 引号表：开字符 → 闭字符；扫描时按栈顶匹配，嵌套深套不断句。
 * 书名号开符单独标记，便于按 [SentenceProfile.protectBookTitle] 开关决定是否入保护栈。
 */
internal object SentenceBrackets {

    private val OPEN_TO_CLOSE: Map<Char, Char> = mapOf(
        '「' to '」',
        '『' to '』',
        '“' to '”',
        '‘' to '’',
        '《' to '》',
        '〈' to '〉',
        '（' to '）',
        '(' to ')',
    )

    /** 书名号开符集合：保护开关关闭时不入栈，内部标点照常断。 */
    private val BOOK_TITLE_OPENERS: Set<Char> = setOf('《', '〈')

    /** 引号闭字符集合：闭合即收束引语句段；书名号 / 括号闭字符不在内。 */
    internal val QUOTE_CLOSERS: Set<Char> = setOf('」', '』', '”', '’')

    /** 开字符对应的闭字符；非开字符返回 null。 */
    fun closerOf(opener: Char): Char? = OPEN_TO_CLOSE[opener]

    /** 是否为表内闭字符；畸形闭合（栈空或不配对）忽略，不影响外侧扫描。 */
    fun isCloser(c: Char): Boolean = c in OPEN_TO_CLOSE.values

    /** 是否为书名号开符。 */
    fun isBookTitleOpener(c: Char): Boolean = c in BOOK_TITLE_OPENERS
}

/**
 * 单趟区间扫描：分类判定只委托给 [SentenceProfile] 与 [SentenceBrackets]，保证切分器
 * 与统计件同一套断句口径；回调逐段给出半开区间 `[start, end)`，不在此分配句对象。
 *
 * 为什么抽出共享扫描：[SentenceStats] 大文本单趟统计不能建句对象数组，两处若各写一份
 * 循环，断句口径会随迭代漂移；循环形状只留这一份，分类规则集中在 profile / 括号表。
 */
internal inline fun scanSentenceRanges(
    source: String,
    profile: SentenceProfile,
    onRange: (start: Int, end: Int) -> Unit,
) {
    val stack = ArrayDeque<Char>()
    var start = 0
    var i = 0
    val n = source.length

    while (i < n) {
        val c = source[i]
        val openerCloser = SentenceBrackets.closerOf(c)
        when {
            openerCloser != null -> {
                // 书名号受保护开关控制；其余引号 / 括号恒入栈保护。
                if (!SentenceBrackets.isBookTitleOpener(c) || profile.protectBookTitle) {
                    stack.addLast(openerCloser)
                }
                i++
            }

            SentenceBrackets.isCloser(c) -> {
                if (stack.isNotEmpty() && stack.last() == c) {
                    stack.removeLast()
                    // 引号闭合即收句：引语作为独立句段；书名号 / 括号闭合不收句。
                    if (c in SentenceBrackets.QUOTE_CLOSERS && i > start) {
                        onRange(start, i + 1)
                        start = i + 1
                    }
                }
                i++
            }

            profile.isBreakChar(c) && stack.isEmpty() -> {
                // 有正文才落句；标点紧贴句首（连续标点）不产空句。
                if (i > start) onRange(start, i)
                // 跳过整段连续标点串，下一句从串后起算。
                while (i < n && profile.isBreakChar(source[i])) i++
                start = i
            }

            else -> i++
        }
    }
    if (start < n) onRange(start, n)
}
