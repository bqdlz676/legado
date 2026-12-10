package io.legado.app.ui.code

/**
 * 纯函数代码分词 / 分段器：按语言标识把代码文本切成带种类与偏移的段序列。
 *
 * 为什么存在：编辑器接线层（高亮着色、选中释义、补全归类）需要一份与平台控件无关的
 * 离线分段结果；本件不接 UI、不引编辑器引擎，只输出 [SegmentResult]，边界状态全部进
 * sealed 分支。
 *
 * 判定优先级（固定，从高到低）：注释 > 字符串 > 数字 > 关键字 > 运算符 > 普通；
 * 同一位置先命中高优先级类别，不再回退。未闭合字符串 / 未闭合块注释显式落
 * [SegmentFailureReason] 分支，禁止吞到行尾或文末。
 */
object CodeSegmenter {

    /**
     * 分段输入长度上限。
     *
     * 口径锚点：`app/src/main/java/io/legado/app/ui/widget/code/EditSafety.kt:9`
     * `MAX_INLINE_TEXT_LENGTH = 12_000`（编辑器内联文本长度上限）。本件为纯函数、
     * 不跨包 import 既有常量，故同值复刻；若锚点调整，本常量须同步一处。
     */
    const val MAX_INPUT_CHARS = 12_000

    /** 支持的语言标识归一化名；未知标识走 [SegmentResult.UnknownLanguage] 回落。 */
    private val SUPPORTED_LANGUAGES: Map<String, Set<String>> = buildLanguageTables()

    /** 运算符 / 分隔符字符集；逐字符成段，不在本件做多字符运算符归并。 */
    private val OPERATOR_CHARS: Set<Char> = setOf(
        '+', '-', '*', '/', '%', '=', '<', '>', '!', '&', '|', '^', '~',
        '?', ':', '.', ',', ';', '(', ')', '{', '}', '[', ']',
    )

    /**
     * 按语言标识对输入文本分段。
     *
     * @param language 语言标识（大小写不敏感，支持别名 kotlin/kt、js/javascript 等）；
     * 为 null 或空串时走未知语言回落。
     * @param input 待分段原文；空串返回空段序列的完成结果。
     * @return sealed 分段结果：完成 / 未知语言回落 / 超长拒绝 / 失败，各分支带原因。
     */
    fun segment(language: String?, input: String): SegmentResult {
        val normalized = normalizeLanguage(language)
        if (normalized == null) {
            val fallback = if (input.isEmpty()) {
                emptyList()
            } else {
                listOf(CodeSegment(CodeSegmentKind.NORMAL, 0, input.length, input))
            }
            return SegmentResult.UnknownLanguage(
                language = language,
                segments = fallback,
                reason = "语言标识「$language」不在支持集（kotlin / java / js / javascript / json），整段按普通文本回落",
            )
        }

        if (input.length > MAX_INPUT_CHARS) {
            return SegmentResult.RejectedTooLong(
                length = input.length,
                limit = MAX_INPUT_CHARS,
                reason = "输入长度 ${input.length} 超过分段上限 $MAX_INPUT_CHARS（沿用编辑器内联文本口径），未做分段",
            )
        }

        if (input.isEmpty()) {
            return SegmentResult.Completed(normalized, emptyList())
        }

        return scan(normalized, input)
    }

    /** 语言标识归一化：去空白、转小写、别名映射；不认识的标识返回 null。 */
    private fun normalizeLanguage(language: String?): String? {
        val id = language?.trim()?.lowercase().orEmpty()
        return when (id) {
            "kotlin", "kt" -> "kotlin"
            "java" -> "java"
            "js", "javascript", "node" -> "js"
            "json" -> "json"
            else -> null
        }
    }

    /** 主扫描循环：逐位置按优先级判定类别，按词法令牌成段。 */
    private fun scan(language: String, input: String): SegmentResult {
        val keywords = SUPPORTED_LANGUAGES[language].orEmpty()
        val segments = mutableListOf<CodeSegment>()
        var i = 0
        val n = input.length

        while (i < n) {
            when {
                input.startsWith("//", i) -> {
                    val end = lineEnd(input, i)
                    push(segments, CodeSegmentKind.COMMENT, i, end, input)
                    i = end
                }

                input.startsWith("/*", i) -> {
                    val close = input.indexOf("*/", i + 2)
                    if (close < 0) {
                        return SegmentResult.Failed(
                            reason = SegmentFailureReason.UNCLOSED_BLOCK_COMMENT,
                            detail = "未闭合块注释始于偏移 $i，扫描到文末未找到 */",
                        )
                    }
                    val end = close + 2
                    push(segments, CodeSegmentKind.COMMENT, i, end, input)
                    i = end
                }

                input[i] == '"' || input[i] == '\'' -> {
                    val close = scanString(input, i)
                    if (close < 0) {
                        return SegmentResult.Failed(
                            reason = SegmentFailureReason.UNCLOSED_STRING,
                            detail = "未闭合${input[i]}字符串始于偏移 $i，扫描到文末未找到配对引号",
                        )
                    }
                    push(segments, CodeSegmentKind.STRING, i, close, input)
                    i = close
                }

                input[i].isDigit() -> {
                    val end = numberEnd(input, i)
                    push(segments, CodeSegmentKind.NUMBER, i, end, input)
                    i = end
                }

                isIdentStart(input[i]) -> {
                    val end = identEnd(input, i)
                    val word = input.substring(i, end)
                    val kind = if (word in keywords) {
                        CodeSegmentKind.KEYWORD
                    } else {
                        CodeSegmentKind.NORMAL
                    }
                    push(segments, kind, i, end, input)
                    i = end
                }

                input[i] in OPERATOR_CHARS -> {
                    push(segments, CodeSegmentKind.OPERATOR, i, i + 1, input)
                    i += 1
                }

                else -> {
                    push(segments, CodeSegmentKind.NORMAL, i, i + 1, input)
                    i += 1
                }
            }
        }

        return finalize(normalized = language, segments = segments, input = input)
    }

    /** 字符串扫描：处理反斜杠转义，返回收尾偏移（不含配对引号）；未闭合返回 -1。 */
    private fun scanString(input: String, start: Int): Int {
        val quote = input[start]
        var i = start + 1
        while (i < input.length) {
            val c = input[i]
            if (c == '\\') {
                i += 2
                continue
            }
            if (c == quote) return i + 1
            i += 1
        }
        return -1
    }

    /** 行注释结束偏移：下一个换行符位置或文末。 */
    private fun lineEnd(input: String, from: Int): Int {
        val nl = input.indexOf('\n', from)
        return if (nl < 0) input.length else nl
    }

    /** 数字结束偏移：十进制整数；点号后必须紧跟数字才并入小数。 */
    private fun numberEnd(input: String, start: Int): Int {
        var i = start
        while (i < input.length && input[i].isDigit()) i += 1
        if (i + 1 < input.length && input[i] == '.' && input[i + 1].isDigit()) {
            i += 1
            while (i < input.length && input[i].isDigit()) i += 1
        }
        return i
    }

    /** 标识符首字符：字母、下划线或美元符。 */
    private fun isIdentStart(c: Char): Boolean = c.isLetter() || c == '_' || c == '$'

    /** 标识符结束偏移：首字符后接字母、数字、下划线或美元符。 */
    private fun identEnd(input: String, start: Int): Int {
        var i = start
        while (i < input.length && (isIdentStart(input[i]) || input[i].isDigit())) i += 1
        return i
    }

    /** 追加一个独立段；段按词法令牌切分，相邻同类段不合并，保证每段文本可单独对账。 */
    private fun push(
        segments: MutableList<CodeSegment>,
        kind: CodeSegmentKind,
        start: Int,
        end: Int,
        input: String,
    ) {
        segments.add(CodeSegment(kind, start, end, input.substring(start, end)))
    }

    /** 收尾对账：段序列必须从 0 连续覆盖到文末，否则落内部不变量失败分支。 */
    private fun finalize(
        normalized: String,
        segments: List<CodeSegment>,
        input: String,
    ): SegmentResult {
        val contiguous = segments.isNotEmpty() &&
            segments.first().start == 0 &&
            segments.last().end == input.length &&
            segments.zipWithNext { a, b -> a.end == b.start }.all { it }
        if (!contiguous) {
            return SegmentResult.Failed(
                reason = SegmentFailureReason.INTERNAL_INCONSISTENCY,
                detail = "段序列未连续覆盖整段输入：段数 ${segments.size}，输入长度 ${input.length}",
            )
        }
        return SegmentResult.Completed(normalized, segments)
    }

    /** 各语言关键字表；JSON 无保留字，表为空，标识符一律归普通。 */
    private fun buildLanguageTables(): Map<String, Set<String>> {
        val common = setOf(
            "if", "else", "for", "while", "return", "class", "null", "true", "false",
            "this", "break", "continue", "switch", "case", "default", "try", "catch",
            "finally", "throw", "new",
        )
        val kotlin = common + setOf(
            "fun", "val", "var", "object", "interface", "import", "package",
            "override", "private", "public", "protected", "internal", "data",
            "sealed", "enum", "when", "in", "is", "as", "super",
        )
        val java = common + setOf(
            "int", "long", "double", "boolean", "void", "String", "private",
            "public", "protected", "static", "final", "import", "package",
            "extends", "implements", "super", "abstract", "enum",
        )
        val js = common + setOf(
            "function", "const", "let", "var", "typeof", "instanceof", "export",
            "import", "async", "await", "of",
        )
        return mapOf(
            "kotlin" to kotlin,
            "java" to java,
            "js" to js,
            "json" to emptySet(),
        )
    }
}
