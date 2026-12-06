package io.legado.app.core.importer

/**
 * 导入切章规则内核（纯规则，零平台依赖）。
 *
 * 为什么归 core：纯文本全书导入时「哪些行是章节标题、在哪一行切开」是纯字符串与
 * 拓扑判定，不碰文件 IO、不解 EPUB、不读时钟，可在纯 JVM 下单测；本件不 import
 * `android.*` / `androidx.*` / `io.legado.app.ui.*`（纯度闸 `check-core-purity.py`
 * 机械判红）。文件读取、编码探测、正文回写归接线层，本件只收全文本字符串，出章列表
 * sealed 结论；同输入两次调用结果一致，不依赖任何全局状态。
 *
 * 〔口径冻结〕
 * - 行号 0 起始、含端点；章正文行区间为标题行之后、下一标题行之前的行。
 * - 标题候选行：trim 后长度 ≤ [MAX_TITLE_LINE_LENGTH]，不以句末标点结尾，且不含逗号。
 * - 同一行命中多条规则时取优先级最高者；次要命中写进 notes 留痕，可回源核对。
 * - 空全文 / 超量 / 未识别章节全部落封闭 [SplitResult] 分支；禁 `null`、禁静默降级、
 *   禁空白态。
 */
object ChapterSplitRules {

    /**
     * 标题候选行长度上限（字符）。
     *
     * 依据：章节标题通常为「第N章 + 短副题」，30 字以上基本是正文整段；上限集中此处
     * 定义，不在分支里散落魔法数。
     */
    const val MAX_TITLE_LINE_LENGTH: Int = 30

    /**
     * 相邻两标题间正文字符数低于本阈值即标「疑似误切」。
     *
     * 依据：正常章正文远长于 50 字；两标题间距不足 50 字多为目录行、插话残留或标题
     * 被重复识别。阈值集中此处定义，便于按真实书籍分布校准。
     */
    const val SUSPECT_MIN_GAP_CHARS: Int = 50

    /**
     * 全书行数上限；超过即拒绝切章，防止异常膨胀输入拖垮规则扫描。
     *
     * 依据：单本小说一般数万行；20 万行以上多为解析失败 / 编码错乱拼出的伪文本，
     * 拒绝展开并在 [SplitResult.OverflowRejected] 里留痕，交接线层走人工分支。
     */
    const val MAX_TOTAL_LINES: Int = 200_000

    /** 句末标点集合：标题行不得以这些字符收尾（收尾即按正文行处置）。 */
    private val SENTENCE_END_CHARS = setOf(
        '。', '！', '？', '!', '?', '…', '；', ';',
        '》', '」', '』', '”', '’', '）', ')',
    )

    /** 逗号字符集合：标题行不含逗号（逗号是正文句内停顿标记）。 */
    private val COMMA_CHARS = setOf('，', ',')

    /** 中文 / 阿拉伯数字字符集：章节序号识别用。 */
    private const val NUMERAL = "0-9０-９一二三四五六七八九十百千零两〇"

    /** 行分隔正则：兼容 CRLF、LF、CR 三种换行口径。 */
    private val LINE_SPLIT_REGEX = Regex("\r\n|\r|\n")

    /** 编码异常占位符：全文出现即提示文件编码识别可能有误。 */
    private const val REPLACEMENT_CHAR = '�'

    /**
     * 章节标题规则类型；每条带优先级，命中多条时优先级数值大者胜出。
     */
    enum class HeadingRule(
        /** 优先级：数值越大越优先；编号章回卷 > 书名式关键词 > 纯数字标题。 */
        val priority: Int,
        /** 规则中文标签，直接进 notes / 目录核对展示。 */
        val label: String,
    ) {
        /** 第N章（N 支持阿拉伯数字与中文数字）。 */
        ChapterNumber(100, "第N章"),

        /** 第N回，评书 / 话本体小说常用。 */
        HuiNumber(95, "第N回"),

        /** 第N节，学术 / 章回体小节常用。 */
        SectionNumber(90, "第N节"),

        /** 卷N，上层骨架卷标题。 */
        VolumeNumber(85, "卷N"),

        /** 番外（可带编号，如「番外一」「番外 1」）。 */
        ExtraNumber(70, "番外+编号"),

        /** 序章 / 序言 / 序。 */
        Prologue(60, "序章/序言"),

        /** 楔子。 */
        Prelude(55, "楔子"),

        /** 尾声。 */
        Epilogue(50, "尾声"),

        /** 后记。 */
        Afterword(45, "后记"),

        /** 纯数字标题（整行仅数字）。 */
        PureNumeric(20, "纯数字标题"),
    }

    /** 规则条目：规则类型 + 匹配正则；规则集集中此一处定义，供扫描与回源核对共用。 */
    private data class RuleEntry(val rule: HeadingRule, val regex: Regex)

    /** 内置规则集：编号章回卷排前，关键词式居中，纯数字兜底；顺序不决定优先级。 */
    private val RULES: List<RuleEntry> = listOf(
        RuleEntry(HeadingRule.ChapterNumber, Regex("""^第[$NUMERAL]+章(?:\s+\S.*)?""")),
        RuleEntry(HeadingRule.HuiNumber, Regex("""^第[$NUMERAL]+回(?:\s+\S.*)?""")),
        RuleEntry(HeadingRule.SectionNumber, Regex("""^第[$NUMERAL]+节(?:\s+\S.*)?""")),
        RuleEntry(HeadingRule.VolumeNumber, Regex("""^卷[$NUMERAL]+(?:\s+\S.*)?""")),
        RuleEntry(HeadingRule.ExtraNumber, Regex("""^番外(?:\s*[$NUMERAL]+)?(?:\s+\S.*)?""")),
        RuleEntry(HeadingRule.Prologue, Regex("""^(?:序章|序言|序)(?:\s+\S.*)?""")),
        RuleEntry(HeadingRule.Prelude, Regex("""(?:^|\s)楔子(?:\s+\S.*)?""")),
        RuleEntry(HeadingRule.Epilogue, Regex("""(?:^|\s)尾声(?:\s+\S.*)?""")),
        RuleEntry(HeadingRule.Afterword, Regex("""(?:^|\s)后记(?:\s+\S.*)?""")),
        RuleEntry(HeadingRule.PureNumeric, Regex("""^\d{1,6}$""")),
    )

    /** 行区间（0 起始、含端点）；charCount 为区间内字符数（标题行不计入章正文）。 */
    data class LineRange(
        /** 区间首行号（0 起始）。 */
        val startLine: Int,
        /** 区间末行号（0 起始、含端点）。 */
        val endLine: Int,
        /** 区间内字符数（按各行 trim 后长度求和）。 */
        val charCount: Int,
    )

    /**
     * 识别出的单个章节。
     *
     * @param title 标题原文（trim 后）。
     * @param rule 命中的最高优先级规则。
     * @param priority 命中规则的优先级数值，便于回源核对取高依据。
     * @param startLine 标题行号（0 起始）。
     * @param endLine 章末正文行号（0 起始、含端点；无正文时等于 startLine）。
     * @param suspect 是否疑似误切（与下一标题间距小于 [SUSPECT_MIN_GAP_CHARS]）。
     * @param bodyCharCount 章内正文字符数（不含标题行）。
     */
    data class Chapter(
        val title: String,
        val rule: HeadingRule,
        val priority: Int,
        val startLine: Int,
        val endLine: Int,
        val suspect: Boolean,
        val bodyCharCount: Int,
    )

    /**
     * 切章封闭结果：正常切出 / 空全文 / 超量拒绝 / 未识别章节 四态互斥，禁 `null`。
     */
    sealed interface SplitResult {

        /**
         * 正常切出：章列表 + 卷首内容区间 + 留痕 notes。
         *
         * @param chapters 识别出的章节，按行序升序。
         * @param preamble 首个标题之前的正文区间；卷首无内容时为 `null`（由类型内分支表达，不抛空指针）。
         * @param notes 多命中取高、疑似误切等留痕条目，可直接展示核对。
         */
        data class Split(
            val chapters: List<Chapter>,
            val preamble: LineRange?,
            val notes: List<String>,
        ) : SplitResult

        /** 空全文：输入为空或 trim 后全为空白，无可切行。 */
        data object EmptyText : SplitResult

        /**
         * 超量拒绝：行数超过 [MAX_TOTAL_LINES]，扫描未展开。
         *
         * @param lineCount 实测行数。
         * @param reason 拒绝依据（含实测行数与上限）。
         */
        data class OverflowRejected(val lineCount: Int, val reason: String) : SplitResult

        /**
         * 未识别章节：全书 0 个标题。
         *
         * @param reason 未识别结论短句。
         * @param hints 可能原因列表（行过长 / 无匹配规则 / 编码异常），至少一条。
         */
        data class Unrecognized(val reason: String, val hints: List<String>) : SplitResult
    }

    /** 扫描期内部记录：一行命中的标题候选；不对外暴露。 */
    private data class TitleMatch(val line: Int, val title: String, val rule: HeadingRule)

    /**
     * 对纯文本全书出切章结论。
     *
     * 校验顺序：空全文闸 → 超量闸 → 逐行候选判定（行度 / 标点 / 逗号闸 → 规则匹配 →
     * 优先级取高）→ 0 标题落未识别态 → 有标题则按行序拼章并标疑误。
     * 本函数纯：不读时钟、不抛运行时异常、不就地改动入参。
     */
    fun split(text: String): SplitResult {
        if (text.isBlank()) {
            return SplitResult.EmptyText
        }
        val lines = LINE_SPLIT_REGEX.split(text)
        if (lines.size > MAX_TOTAL_LINES) {
            return SplitResult.OverflowRejected(
                lineCount = lines.size,
                reason = "全书 ${lines.size} 行超过上限 $MAX_TOTAL_LINES，拒绝展开切章",
            )
        }

        val matches = mutableListOf<TitleMatch>()
        val notes = mutableListOf<String>()
        lines.forEachIndexed { index, raw ->
            val candidate = raw.trim()
            if (!isTitleCandidate(candidate)) return@forEachIndexed
            val hits = RULES.filter { it.regex.containsMatchIn(candidate) }
            if (hits.isEmpty()) return@forEachIndexed
            val winner = hits.maxBy { it.rule.priority }
            if (hits.size > 1) {
                val secondary = hits.filter { it !== winner }
                    .joinToString("、") { it.rule.label }
                notes.add("行 $index「$candidate」同时命中 $secondary，按优先级取 ${winner.rule.label}")
            }
            matches.add(TitleMatch(index, candidate, winner.rule))
        }

        if (matches.isEmpty()) {
            return SplitResult.Unrecognized(
                reason = "全书未识别到任何章节标题",
                hints = collectUnrecognizedHints(lines),
            )
        }

        return buildSplit(lines, matches, notes)
    }

    /**
     * 标题候选闸：非空、长度不超上限、不以句末标点收尾、不含逗号；任一不过即按正文行
     * 处置，避免把整段叙述误判成标题。
     */
    private fun isTitleCandidate(line: String): Boolean {
        if (line.isEmpty() || line.length > MAX_TITLE_LINE_LENGTH) return false
        if (line.last() in SENTENCE_END_CHARS) return false
        if (line.any { it in COMMA_CHARS }) return false
        return true
    }

    /** 拼章：按标题行序切正文区间，章正文不足阈值标疑误，并保留卷首内容区间。 */
    private fun buildSplit(
        lines: List<String>,
        matches: List<TitleMatch>,
        notes: MutableList<String>,
    ): SplitResult {
        val chapters = matches.mapIndexed { index, match ->
            val bodyEnd = if (index + 1 < matches.size) {
                matches[index + 1].line - 1
            } else {
                lines.lastIndex
            }
            val bodyRange = if (bodyEnd >= match.line + 1) {
                (match.line + 1)..bodyEnd
            } else {
                IntRange.EMPTY
            }
            val bodyChars = bodyRange.sumOf { lines[it].trim().length }
            val suspect = index + 1 < matches.size && bodyChars < SUSPECT_MIN_GAP_CHARS
            if (suspect) {
                notes.add("行 ${match.line}「${match.title}」与下一标题间距仅 $bodyChars 字，疑似误切")
            }
            Chapter(
                title = match.title,
                rule = match.rule,
                priority = match.rule.priority,
                startLine = match.line,
                endLine = bodyEnd.coerceAtLeast(match.line),
                suspect = suspect,
                bodyCharCount = bodyChars,
            )
        }
        val preamble = preambleRange(lines, matches.first().line)
        return SplitResult.Split(chapters = chapters, preamble = preamble, notes = notes.toList())
    }

    /** 卷首内容：首个标题之前的行整体保留；全空白则不给区间，不丢任何一行。 */
    private fun preambleRange(lines: List<String>, firstTitleLine: Int): LineRange? {
        if (firstTitleLine == 0) return null
        val chars = (0 until firstTitleLine).sumOf { lines[it].trim().length }
        if (chars == 0) return null
        return LineRange(startLine = 0, endLine = firstTitleLine - 1, charCount = chars)
    }

    /** 未识别原因归类：行过长为主 / 编码异常 / 兜底无匹配；至少给一条可核对的提示。 */
    private fun collectUnrecognizedHints(lines: List<String>): List<String> {
        val hints = mutableListOf<String>()
        val nonBlank = lines.filter { it.isNotBlank() }
        if (nonBlank.isNotEmpty()) {
            val overLong = nonBlank.count { it.trim().length > MAX_TITLE_LINE_LENGTH }
            if (overLong * 2 >= nonBlank.size) {
                hints.add("候选行多超过标题上限 $MAX_TITLE_LINE_LENGTH 字，可能全书无短标题行")
            }
        }
        if (lines.any { REPLACEMENT_CHAR in it }) {
            hints.add("存在编码替换字符，可能文件编码识别异常")
        }
        if (hints.isEmpty()) {
            hints.add("无行命中内置规则集（第N章 / 第N回 / 第N节 / 卷N / 序 / 楔子 / 尾声 / 后记 / 番外 / 纯数字标题）")
        }
        return hints
    }
}
