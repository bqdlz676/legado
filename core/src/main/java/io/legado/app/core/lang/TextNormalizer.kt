package io.legado.app.core.lang

/**
 * 站点正文「文本规范归一」纯 JVM 内核（纯规则、零平台依赖、确定性）。
 *
 * 为什么归 core/lang：书源抓来的正文常混全角半角、异体引号、行首尾残白、成堆空行、
 * 叠字标点、破折号省略号写法不一；归一规则不抓网、不渲染、不持全局状态，阅读引擎
 * 排版前与书源清洗两路可共用。本件不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔边界口径〕空串 / 全空白 / 超长 / 规则全关四类残缺输入一律落 sealed 互斥分支，
 * 禁 `null`、禁默认值兜底、禁静默降级；代码块（``` 围栏或四空格缩进）整段保护跳过，
 * 并留「跳过块」痕。每处改动留规则名、原下标、原文本、新文本，留痕超 [MAX_TRACE]
 * 后只计截断数，不丢结论本体。
 */
object TextNormalizer {

    /**
     * 归一规则枚举：六条各自可单独开关；枚举名即留痕 [Trace.rule] 回源键，
     * 别处不许另造规则别名。
     */
    enum class NormalizeRule {

        /** 全角数字 / 英文字母转半角（０-９、Ａ-Ｚ、ａ-ｚ）；其余全角符号不动。 */
        FULLWIDTH_DIGIT_LETTER,

        /** 异体引号（「」『』、直引号、全角弯引号）统一为一处口径定义的目标引号。 */
        QUOTE_UNIFY,

        /** 行首 / 行尾空白去除；行内空白原样保留。 */
        LINE_TRIM,

        /** 连续 ≥[BLANK_LINE_THRESHOLD] 个空行收敛为 1 个空行；单 / 双空行保留。 */
        BLANK_LINE_COLLAPSE,

        /** 连续重复标点收敛为单个；叠字句号、顿号、问号、感叹号等。 */
        PUNCTUATION_COLLAPSE,

        /** 破折号 `--` / `——` 统一为 `——`；省略号 `...` / `…` 统一为 `……`。 */
        DASH_ELLIPSIS_UNIFY,
    }

    /** 引号目标口径：全仓只此一处定义映射方向，别处不许另立引号表。 */
    enum class QuoteTarget {

        /** 全角弯引号：“ ” ‘ ’。 */
        FULLWIDTH,

        /** 直引号：" '。 */
        STRAIGHT,
    }

    // ---- 集中阈值：魔法数只在此处出现一次，调用方与测试都回源这里 ----

    /** 留痕条数上限：超出后不再追加明细，只累加截断计数，防大正文撑爆留痕表。 */
    const val MAX_TRACE: Int = 500

    /** 超长拒绝阈值：输入字符数超过此值不落归一，直接拒绝态。 */
    const val MAX_INPUT_LENGTH: Int = 2_000_000

    /** 空行收敛阈值：连续空行数达到此值才向 1 收敛。 */
    const val BLANK_LINE_THRESHOLD: Int = 3

    /** 代码块围栏前缀：行首三个反引号即围栏，围栏内整体保护。 */
    const val CODE_FENCE_PREFIX: String = "```"

    /** 代码块缩进前缀：行首四个空格起视为缩进保护块（制表符缩进同样保护）。 */
    const val CODE_INDENT_PREFIX: String = "    "

    /** 跳过块留痕的规则名：非六条规则之一，专标受保护块被原样跳过。 */
    const val BLOCK_SKIP_RULE: String = "跳过块"

    /** 默认引号目标：口径集中在此一处，调用方可显式覆盖。 */
    val DEFAULT_QUOTE_TARGET: QuoteTarget = QuoteTarget.FULLWIDTH

    /** 六条规则全开的默认集合；关闭哪条由调用方在入参里剔除。 */
    val ALL_RULES: Set<NormalizeRule> = NormalizeRule.values().toSet()

    /**
     * 一处改动留痕：规则名 + 原下标 + 原文本 + 新文本；保护块记 [BLOCK_SKIP_RULE]。
     *
     * 为什么留痕：归一要可解释——下游排版若发现字面色变，能按 [startIndex] 回原始
     * 输入逐段对照 [original] / [revised]，而不是猜规则干了什么。
     */
    data class Trace(

        /** 规则名（[NormalizeRule] 枚举名）；跳过块记 [BLOCK_SKIP_RULE]。 */
        val rule: String,

        /** 改动在原始输入中的字符下标（保护块为块内首字符下标）。 */
        val startIndex: Int,

        /** 改动前片段原文。 */
        val original: String,

        /** 改动后片段新文；跳过块与原文一致。 */
        val revised: String,

        /** 补充说明（如「跳过块」「连续空行收敛」）；无则 null。 */
        val detail: String?,
    )

    /**
     * 归一封闭结论：正常成品 / 空文本 / 全空白 / 超长拒绝 / 无规则启用，五态互斥，
     * 禁 `null` 兜底；残缺态不猜默认成品，只带原因。
     */
    sealed interface NormalizeResult {

        /** 正常归一完成：[text] 为成品，[traces] 为可回溯明细，[truncatedTraceCount] 为超限被截掉的留痕数。 */
        data class Normalized(
            val text: String,
            val traces: List<Trace>,
            val truncatedTraceCount: Int,
        ) : NormalizeResult

        /** 空文本态：输入为空串；不产出成品、不补默认值。 */
        data class EmptyInput(val reason: String) : NormalizeResult

        /** 全空白态：输入仅含空白字符；无正文可归一。 */
        data class BlankInput(val reason: String) : NormalizeResult

        /** 超长拒绝态：字符数超过 [MAX_INPUT_LENGTH]；不硬洗、不截断正文。 */
        data class OversizedInput(val length: Int, val reason: String) : NormalizeResult

        /** 无规则启用态：入参规则集合为空；原样不洗但显式落态，不静默返回原文。 */
        data class NoRuleEnabled(val reason: String) : NormalizeResult
    }

    /** 叠字标点集合：只收敛同字符重复，跨标点不合并；省略号 / 破折号由专条规则处理。 */
    private val COLLAPSIBLE_PUNCTUATION: Set<Char> = setOf(
        '。', '，', '、', '！', '？', '；', '：', '·', '～', '~',
        '.', ',', '!', '?', ';', ':',
    )

    /** 破折号写法：两个及以上半角连字符，或两个及以上全角破折号。 */
    private val DASH_REGEX: Regex = Regex("--+|——+")

    /** 省略号写法：三个及以上半角句点，或一个及以上全角省略号字符。 */
    private val ELLIPSIS_REGEX: Regex = Regex("\\.\\.\\.+|…+")

    /** 归一入口：纯函数，不读时钟 / 配置 / 平台 API；同输入两次调用结果逐字一致。 */
    fun normalize(
        raw: String,
        rules: Set<NormalizeRule> = ALL_RULES,
        quoteTarget: QuoteTarget = DEFAULT_QUOTE_TARGET,
    ): NormalizeResult {
        if (raw.isEmpty()) {
            return NormalizeResult.EmptyInput("输入为空串，无可归一文本")
        }
        if (raw.length > MAX_INPUT_LENGTH) {
            return NormalizeResult.OversizedInput(
                length = raw.length,
                reason = "输入 ${raw.length} 字符 > 阈值 $MAX_INPUT_LENGTH，拒绝归一",
            )
        }
        if (raw.isBlank()) {
            return NormalizeResult.BlankInput("输入仅含空白字符，无正文可归一")
        }
        if (rules.isEmpty()) {
            return NormalizeResult.NoRuleEnabled("六条规则全部关闭，按无规则启用态收口")
        }

        val sourceLines = raw.split("\n")
        val lineStart = lineStartOffsets(sourceLines)
        val traces = mutableListOf<Trace>()
        var truncatedTraceCount = 0
        var inFence = false

        val washedLines = ArrayList<String>(sourceLines.size)
        sourceLines.forEachIndexed { index, sourceLine ->
            val offset = lineStart[index]
            val isFenceLine = sourceLine.trimStart().startsWith(CODE_FENCE_PREFIX)
            val isIndentedBlock = sourceLine.startsWith(CODE_INDENT_PREFIX) || sourceLine.startsWith("\t")

            if (isFenceLine || inFence || isIndentedBlock) {
                // 保护块：整行跳过所有规则，原样保留并留「跳过块」痕；围栏行同时翻转围栏态。
                addTrace(traces, MAX_TRACE, { truncatedTraceCount++ }, BLOCK_SKIP_RULE, offset, sourceLine, sourceLine, "跳过块")
                if (isFenceLine) inFence = !inFence
                washedLines.add(sourceLine)
                return@forEachIndexed
            }

            val washed = washLine(sourceLine, offset, rules, quoteTarget, traces, MAX_TRACE) { truncatedTraceCount++ }
            washedLines.add(washed)
        }

        val collapsed = collapseBlankLines(washedLines, rules, lineStart, traces, MAX_TRACE) { truncatedTraceCount++ }
        val text = collapsed.joinToString("\n")
        return NormalizeResult.Normalized(text = text, traces = traces.toList(), truncatedTraceCount = truncatedTraceCount)
    }

    /** 逐行清洗：行内五条字符 / 行规则按固定顺序执行，行级规则先于字符级规则。 */
    private fun washLine(
        sourceLine: String,
        lineStart: Int,
        rules: Set<NormalizeRule>,
        quoteTarget: QuoteTarget,
        traces: MutableList<Trace>,
        maxTrace: Int,
        onTruncated: () -> Unit,
    ): String {
        var line = sourceLine

        if (NormalizeRule.LINE_TRIM in rules) {
            val trimmed = line.trim()
            if (trimmed != line) {
                addTrace(traces, maxTrace, onTruncated, NormalizeRule.LINE_TRIM.name, lineStart, line, trimmed, null)
            }
            line = trimmed
        }

        if (NormalizeRule.FULLWIDTH_DIGIT_LETTER in rules) {
            val (half, changed) = halfWidthDigitsLetters(line)
            changed.forEach { trace ->
                addTrace(traces, maxTrace, onTruncated, trace.rule, lineStart + trace.position, trace.original, trace.revised, null)
            }
            line = half
        }

        if (NormalizeRule.QUOTE_UNIFY in rules) {
            val (unified, changed) = unifyQuotes(line, quoteTarget)
            changed.forEach { trace ->
                addTrace(traces, maxTrace, onTruncated, trace.rule, lineStart + trace.position, trace.original, trace.revised, null)
            }
            line = unified
        }

        if (NormalizeRule.DASH_ELLIPSIS_UNIFY in rules) {
            line = unifyDashAndEllipsis(line, lineStart, traces, maxTrace, onTruncated)
        }

        if (NormalizeRule.PUNCTUATION_COLLAPSE in rules) {
            val (collapsed, changed) = collapseRepeatedPunctuation(line)
            changed.forEach { trace ->
                addTrace(traces, maxTrace, onTruncated, trace.rule, lineStart + trace.position, trace.original, trace.revised, null)
            }
            line = collapsed
        }

        return line
    }

    /** 全角数字 / 字母转半角：只动 BMP 全角字符，不拆代理对。 */
    private fun halfWidthDigitsLetters(line: String): Pair<String, List<CharTrace>> {
        val out = StringBuilder(line.length)
        val changed = mutableListOf<CharTrace>()
        line.forEachIndexed { index, ch ->
            val half = halfWidthChar(ch)
            if (half != null) {
                out.append(half)
                changed.add(CharTrace(NormalizeRule.FULLWIDTH_DIGIT_LETTER.name, index, ch.toString(), half.toString()))
            } else {
                out.append(ch)
            }
        }
        return out.toString() to changed
    }

    /** 全角字符到半角的映射：数字 ０-９、大写 Ａ-Ｚ、小写 ａ-ｚ 各减固定偏移（全角 ASCII 区段统一偏移 0xFEE0）。 */
    private fun halfWidthChar(ch: Char): Char? {
        val code = ch.toInt()
        val target = when (code) {
            in 0xFF10..0xFF19, in 0xFF21..0xFF3A, in 0xFF41..0xFF5A -> code - 0xFEE0
            else -> return null
        }
        return Char(target)
    }

    /** 异体引号统一：按 [QuoteTarget] 单向映射；直引号无开闭方向，按目标侧开口归并。 */
    private fun unifyQuotes(line: String, target: QuoteTarget): Pair<String, List<CharTrace>> {
        val out = StringBuilder(line.length)
        val changed = mutableListOf<CharTrace>()
        line.forEachIndexed { index, ch ->
            val mapped = mapQuote(ch, target)
            if (mapped != null) {
                out.append(mapped)
                changed.add(CharTrace(NormalizeRule.QUOTE_UNIFY.name, index, ch.toString(), mapped.toString()))
            } else {
                out.append(ch)
            }
        }
        return out.toString() to changed
    }

    /** 单字引号映射表；不在表内的字符返回 null，原样保留。 */
    private fun mapQuote(ch: Char, target: QuoteTarget): Char? = when (target) {
        QuoteTarget.FULLWIDTH -> when (ch) {
            '「' -> '“'
            '」' -> '”'
            '『' -> '‘'
            '』' -> '’'
            '"' -> '“'
            '\'' -> '‘'
            else -> null
        }
        QuoteTarget.STRAIGHT -> when (ch) {
            '“', '「', '『' -> '"'
            '”', '』', '」' -> '"'
            '‘', '’' -> '\''
            else -> null
        }
    }

    /** 破折号 / 省略号统一：正则按段替换，逐段留痕原始段与成品段。 */
    private fun unifyDashAndEllipsis(
        line: String,
        lineStart: Int,
        traces: MutableList<Trace>,
        maxTrace: Int,
        onTruncated: () -> Unit,
    ): String {
        var working = line
        working = DASH_REGEX.replace(working) { match ->
            addTrace(
                traces, maxTrace, onTruncated,
                NormalizeRule.DASH_ELLIPSIS_UNIFY.name,
                lineStart + match.range.first, match.value, "——", null,
            )
            "——"
        }
        working = ELLIPSIS_REGEX.replace(working) { match ->
            addTrace(
                traces, maxTrace, onTruncated,
                NormalizeRule.DASH_ELLIPSIS_UNIFY.name,
                lineStart + match.range.first, match.value, "……", null,
            )
            "……"
        }
        return working
    }

    /** 连续重复标点收敛：同字符叠字留一段痕（跨整段叠字），幸存者单字回写；不同标点相邻不合并。 */
    private fun collapseRepeatedPunctuation(line: String): Pair<String, List<CharTrace>> {
        val out = StringBuilder(line.length)
        val changed = mutableListOf<CharTrace>()
        var index = 0
        while (index < line.length) {
            val ch = line[index]
            if (ch !in COLLAPSIBLE_PUNCTUATION) {
                out.append(ch)
                index++
                continue
            }
            var end = index
            while (end < line.length && line[end] == ch) end++
            if (end - index >= 2) {
                changed.add(CharTrace(NormalizeRule.PUNCTUATION_COLLAPSE.name, index, line.substring(index, end), ch.toString()))
                out.append(ch)
                index = end
            } else {
                out.append(ch)
                index++
            }
        }
        return out.toString() to changed
    }

    /** 空行收敛：先划分极大连续空行段，段长 <[BLANK_LINE_THRESHOLD] 原样保留，≥阈值只留 1 行，多余行逐行留痕。 */
    private fun collapseBlankLines(
        lines: List<String>,
        rules: Set<NormalizeRule>,
        lineStart: IntArray,
        traces: MutableList<Trace>,
        maxTrace: Int,
        onTruncated: () -> Unit,
    ): List<String> {
        if (NormalizeRule.BLANK_LINE_COLLAPSE !in rules) return lines
        val result = ArrayList<String>(lines.size)
        var index = 0
        while (index < lines.size) {
            if (lines[index].isNotEmpty()) {
                result.add(lines[index])
                index++
                continue
            }
            var end = index
            while (end < lines.size && lines[end].isEmpty()) end++
            val runLength = end - index
            if (runLength < BLANK_LINE_THRESHOLD) {
                repeat(runLength) { result.add("") }
            } else {
                result.add("")
                for (dropped in index + 1 until end) {
                    addTrace(
                        traces, maxTrace, onTruncated,
                        NormalizeRule.BLANK_LINE_COLLAPSE.name,
                        lineStart.getOrElse(dropped) { lineStart.last() }, "", "",
                        "连续 $runLength 个空行收敛为 1 行",
                    )
                }
            }
            index = end
        }
        return result
    }

    /** 行首下标表：第 i 行首字符在原始串中的位置，含换行符占位。 */
    private fun lineStartOffsets(lines: List<String>): IntArray {
        val offsets = IntArray(lines.size)
        var cursor = 0
        lines.forEachIndexed { index, line ->
            offsets[index] = cursor
            cursor += line.length + 1
        }
        return offsets
    }

    /** 留痕追加：达上限后不再入表，只累加截断计数，保证结论本体不被留痕拖垮。 */
    private fun addTrace(
        traces: MutableList<Trace>,
        maxTrace: Int,
        onTruncated: () -> Unit,
        rule: String,
        startIndex: Int,
        original: String,
        revised: String,
        detail: String?,
    ) {
        if (traces.size >= maxTrace) {
            onTruncated()
            return
        }
        traces.add(Trace(rule = rule, startIndex = startIndex, original = original, revised = revised, detail = detail))
    }

    /** 行内字符级留痕中间结构：位置相对行首，入表时再叠加行首下标。 */
    private data class CharTrace(val rule: String, val position: Int, val original: String, val revised: String)
}
