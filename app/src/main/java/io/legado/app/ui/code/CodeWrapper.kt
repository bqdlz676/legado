package io.legado.app.ui.code

/**
 * 纯函数代码块折行器：按等宽列软折行、保留续行缩进、制表符按档展开、行号位宽随行数变化。
 *
 * 为什么存在：与平台文本引擎解耦的离线折行口径，供编辑器壳 / 预览层复用；本件不接
 * Compose 度量、不引平台控件，输入原文、输出 [CodeWrapState] sealed 结果。边界（空文本、
 * 纯空白行、无断点超宽片段、位宽溢出、配置非法）全部进显式分支，禁止 `null` 兜底。
 *
 * 口径固定：半角字符记 1 列，全角 / CJK 字符记 2 列；行尾空白裁除；空行与纯空白行保留；
 * 续行沿用原行前导缩进；制表符展开到下一个档位空格列。
 */
object CodeWrapper {

    /** 词 / 空白断点切分：连续非空白成词，连续空白成断点空格串，顺序保留。 */
    private val TOKEN_SPLITTER = Regex("\\S+|\\s+")

    /**
     * 对原文执行折行，产出 sealed 状态。
     *
     * @param source 待折行原文；空串落 [CodeWrapState.NotWrapped]。
     * @param config 阈值配置，缺省取 [WrapConfig.default]。
     * @return 未折行 / 已折行 / 超宽拒绝 / 失败四态之一，各分支携带原因。
     */
    fun wrap(source: String, config: WrapConfig = WrapConfig.default): CodeWrapState {
        if (!isValidConfig(config)) {
            return CodeWrapState.Failed(
                reason = WrapFailureReason.INVALID_CONFIG,
                detail = "阈值配置必须全部为正整数：maxColumns=${config.maxColumns}, " +
                    "tabStops=${config.tabStops}, indentColumns=${config.indentColumns}, " +
                    "maxGutterDigits=${config.maxGutterDigits}",
            )
        }
        if (source.isEmpty()) {
            return CodeWrapState.NotWrapped(source, "空文本：无字符可折行，原样保留")
        }

        // 行尾换行只作末行终止符：末段空串不另算一行；行内空行仍原样保留。
        val rawLines = source.split('\n').let { segments ->
            if (source.endsWith('\n') && segments.last().isEmpty()) segments.dropLast(1) else segments
        }
        val lines = mutableListOf<WrappedLine>()

        for ((index, raw) in rawLines.withIndex()) {
            val outcome = wrapOneLine(raw.removeSuffix("\r"), config, index + 1, lines)
            when (outcome) {
                is LineOutcome.Wrapped -> lines.addAll(outcome.lines)
                is LineOutcome.Rejected -> return outcome.state
                is LineOutcome.Failed -> return outcome.state
            }
        }

        if (lines.isEmpty()) {
            return CodeWrapState.Failed(
                reason = WrapFailureReason.INTERNAL_INCONSISTENCY,
                detail = "非空输入折行后可视行为空：输入长度 ${source.length}",
            )
        }

        val gutterDigits = lines.size.toString().length
        if (gutterDigits > config.maxGutterDigits) {
            return CodeWrapState.Failed(
                reason = WrapFailureReason.GUTTER_OVERFLOW,
                detail = "可视行数 ${lines.size} 的位宽 $gutterDigits 超过配置上限 ${config.maxGutterDigits}",
            )
        }

        return CodeWrapState.Wrapped(
            lines = lines,
            visualLineCount = lines.size,
            gutterDigits = gutterDigits,
            config = config,
        )
    }

    /**
     * 计算文本的等宽显示列数：半角记 1，全角 / CJK 记 2。
     *
     * @param text 待量文本。
     * @return 显示列数；纯空白文本按空格长度计列。
     */
    fun displayWidth(text: String): Int = text.sumOf { charWidth(it) }

    /** 单行折行结果：已折出可视行 / 超宽拒绝 / 配置或内部失败。 */
    private sealed interface LineOutcome {

        /** 本行折出的可视行（尚未挂进全局行序列）。 */
        data class Wrapped(val lines: List<WrappedLine>) : LineOutcome

        /** 无断点超宽片段，整段拒绝。 */
        data class Rejected(val state: CodeWrapState.RejectedTooWide) : LineOutcome

        /** 配置非法或内部对账失败。 */
        data class Failed(val state: CodeWrapState.Failed) : LineOutcome
    }

    /** 折一行：展开制表符 → 裁尾白 → 量缩进 → 贪心软折；结果挂进 sink 或直接退回。 */
    private fun wrapOneLine(
        raw: String,
        config: WrapConfig,
        lineIndex: Int,
        sink: MutableList<WrappedLine>,
    ): LineOutcome {
        val expanded = expandTabs(raw, config.tabStops)
        val leadingIndent = countLeadingSpaces(expanded)
        val trimmed = expanded.trimEnd()
        // 纯空白行裁尾后为空，不能再按缩进下标截串；空身分支在下边保留前导空白。
        val body = if (trimmed.isEmpty()) "" else trimmed.substring(leadingIndent)

        // 空行 / 纯空白行保留：保留展开后的前导空白，不计续行。
        if (body.isEmpty()) {
            val preserved = expanded.substring(0, leadingIndent)
            sink.add(WrappedLine(sink.size + 1, preserved, leadingIndent, isContinuation = false))
            return LineOutcome.Wrapped(emptyList())
        }

        if (leadingIndent > config.maxColumns) {
            return LineOutcome.Rejected(
                CodeWrapState.RejectedTooWide(
                    lineIndex = lineIndex,
                    width = leadingIndent,
                    limit = config.maxColumns,
                    reason = "第 $lineIndex 行前导缩进 $leadingIndent 列超过每行列上限 " +
                        "${config.maxColumns}，续行缩进无处安放",
                ),
            )
        }

        val indentPrefix = " ".repeat(leadingIndent)
        val tokens = TOKEN_SPLITTER.findAll(body).map { it.value }.toList()
        val produced = mutableListOf<WrappedLine>()

        var current = indentPrefix
        var currentWidth = leadingIndent
        var continuation = false

        fun flushCurrent() {
            val text = current.trimEnd()
            produced.add(
                WrappedLine(
                    lineNumber = sink.size + produced.size + 1,
                    text = text,
                    leadingIndent = leadingIndent,
                    isContinuation = continuation,
                ),
            )
            current = indentPrefix
            currentWidth = leadingIndent
            continuation = true
        }

        for (token in tokens) {
            val tokenWidth = displayWidth(token)
            val startsWithSpace = token[0] == ' '

            if (currentWidth + tokenWidth <= config.maxColumns) {
                current += token
                currentWidth += tokenWidth
                continue
            }

            // 当前行放不下：先落已攒内容，再决定续行携带内容。
            flushCurrent()

            if (startsWithSpace) {
                // 断点空格不携带到续行行首，丢弃。
                continue
            }

            if (tokenWidth > config.maxColumns) {
                val preview = token.take(12)
                return LineOutcome.Rejected(
                    CodeWrapState.RejectedTooWide(
                        lineIndex = lineIndex,
                        width = tokenWidth,
                        limit = config.maxColumns,
                        reason = "第 $lineIndex 行存在无断点超宽片段（$preview…），显示 $tokenWidth 列" +
                            "超过上限 ${config.maxColumns}",
                    ),
                )
            }

            current = indentPrefix + token
            currentWidth = leadingIndent + tokenWidth
        }

        // 落最后一行；首行兜底保证非空正文至少出一行。
        if (current.trimEnd().isNotEmpty() || produced.isEmpty()) {
            flushCurrent()
        }
        return LineOutcome.Wrapped(produced)
    }

    /** 校验阈值配置：列宽、档位、缩进列数、位宽上限必须为正整数。 */
    private fun isValidConfig(config: WrapConfig): Boolean =
        config.maxColumns > 0 &&
            config.tabStops > 0 &&
            config.indentColumns > 0 &&
            config.maxGutterDigits > 0

    /** 制表符按档展开：`\t` 推进到下一个档位空格列；其余字符按显示宽度进列。 */
    private fun expandTabs(line: String, tabStops: Int): String {
        if ('\t' !in line) return line
        val sb = StringBuilder(line.length)
        var column = 0
        for (c in line) {
            if (c == '\t') {
                val pad = tabStops - (column % tabStops)
                repeat(pad) { sb.append(' ') }
                column += pad
            } else {
                sb.append(c)
                column += charWidth(c)
            }
        }
        return sb.toString()
    }

    /** 统计行首连续空格数；制表符已先行展开，此处只数空格。 */
    private fun countLeadingSpaces(text: String): Int {
        var i = 0
        while (i < text.length && text[i] == ' ') i += 1
        return i
    }

    /** 单字符显示宽度：全角 / CJK 记 2，其余记 1。 */
    private fun charWidth(c: Char): Int = if (isWideChar(c)) 2 else 1

    /** 全角 / CJK 宽字符区间判定：谚文、CJK 部首与表意、兼容表意、兼容标点、全角形式。 */
    private fun isWideChar(c: Char): Boolean = when (c.code) {
        in 0x1100..0x115F,
        in 0x2E80..0xA4CF,
        in 0x3000..0x303F,
        in 0xAC00..0xD7A3,
        in 0xF900..0xFAFF,
        in 0xFE30..0xFE4F,
        in 0xFF00..0xFF60,
        in 0xFFE0..0xFFE6,
        -> true

        else -> false
    }
}
