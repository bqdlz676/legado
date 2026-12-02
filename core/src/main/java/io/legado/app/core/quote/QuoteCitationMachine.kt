package io.legado.app.core.quote

/**
 * 引文出处标注纯函数状态机：按模板把书名 / 章节 / 进度 / 作者占位符替换成最终出处串，
 * 缺字段走降级留痕，书名空白 / 未知占位符 / 模板超长走封闭拒绝分支。
 *
 * 为什么存在：出处串是分享卡与批注共用的一行身份文案；模板由上层配置，本件只做
 * 「模板校验 → 身份闸 → 占位符替换 → 降级 / 成品归类」。不读平台类型、不起线程、不写
 * 文件系统，纯 JVM 可被单测；接线层只消费 [CitationResult] 快照贴到卡片或导出层。
 *
 * 〔口径冻结〕
 * - 合法占位符仅四枚：`{book}` / `{chapter}` / `{progress}` / `{author}`；其余 `{name}`
 *   一律 [CitationRejectReason.UNKNOWN_PLACEHOLDER] 拒绝，并回带原始占位符名。
 * - 转义大括号：连续双写 `{{` 落字面 `{`，`}}` 落字面 `}`，不参与占位符解析。
 * - 校验顺序固定：模板超长 → 未知占位符 → 书名空白 → 替换归类；首个失败即返回，保证
 *   同输入两次拼装走同一分支、结果确定。
 * - 缺字段不静默留空：缺失占位符从成品省略，缺失清单按模板首现序回带；模板原有的顿号 /
 *   括号等分隔符按原样保留，内核不自动剥相邻标点。
 * - 结果顺序只跟模板首现序有关，不依赖字段枚举序或哈希序；同一输入两次调用逐字一致。
 */
object QuoteCitationMachine {

    /** 占位符开口符。 */
    private const val PLACEHOLDER_OPEN: Char = '{'

    /** 占位符闭口符。 */
    private const val PLACEHOLDER_CLOSE: Char = '}'

    /** 转义开口大括号：连续两个 `{` 落单个字面 `{`。 */
    private const val ESCAPED_OPEN: String = "{{"

    /** 转义闭口大括号：连续两个 `}` 落单个字面 `}`。 */
    private const val ESCAPED_CLOSE: String = "}}"

    /**
     * 拼装入口：校验模板与身份 → 解析占位符 → 替换归类，返回封闭结果。
     *
     * @param template 出处模板；含四枚合法占位符，超长落 [CitationRejectReason.TEMPLATE_TOO_LONG]
     * @param fields 出处身份字段；书名空白落 [CitationRejectReason.EMPTY_BOOK]
     */
    fun assemble(template: String, fields: CitationFields): CitationResult {
        if (template.length > MAX_CITATION_TEMPLATE_LENGTH) {
            return CitationResult.Rejected(
                reasonCode = CitationRejectReason.TEMPLATE_TOO_LONG,
                reason = "模板 ${template.length} 码元超过上限 $MAX_CITATION_TEMPLATE_LENGTH；" +
                    "整段拒绝，不做前缀截断",
            )
        }

        val parsed = parseTemplate(template)
        val unknown = (parsed as? ParseOutcome.Unknown)?.name
        if (unknown != null) {
            return CitationResult.Rejected(
                reasonCode = CitationRejectReason.UNKNOWN_PLACEHOLDER,
                reason = "占位符「{$unknown}」不在合法集合 " +
                    "{${PLACEHOLDER_BOOK}} / {${PLACEHOLDER_CHAPTER}} / " +
                    "{${PLACEHOLDER_PROGRESS}} / {${PLACEHOLDER_AUTHOR}} 内",
                unknownPlaceholder = unknown,
            )
        }

        if (fields.bookTitle.isBlank()) {
            return CitationResult.Rejected(
                reasonCode = CitationRejectReason.EMPTY_BOOK,
                reason = "书名空白：引文无回源身份；须上层补有效书名后再拼装",
            )
        }

        val tokens = (parsed as ParseOutcome.Parsed).tokens
        val rendered = render(tokens, fields)
        return if (rendered.missingFields.isEmpty()) {
            CitationResult.Assembled(
                text = rendered.text,
                usedFields = rendered.usedFields,
                bookTruncated = rendered.bookTruncated,
            )
        } else {
            CitationResult.Degraded(
                text = rendered.text,
                missingFields = rendered.missingFields,
                bookTruncated = rendered.bookTruncated,
            )
        }
    }

    /** 按 [CitationEvent.Assemble] 推进；事件口径与 [assemble] 一致。 */
    fun assembleEvent(event: CitationEvent.Assemble): CitationResult =
        assemble(event.template, event.fields)

    /** 解析中间结果：解析成功带令牌序列；遇未知占位符带回占位符名。 */
    private sealed interface ParseOutcome {

        /** 解析成功：[tokens] 为按模板序排列的字面段与占位符令牌。 */
        data class Parsed(val tokens: List<Token>) : ParseOutcome

        /** 未知占位符：[name] 为花括号内原始名（不含括号）。 */
        data class Unknown(val name: String) : ParseOutcome
    }

    /** 模板令牌：字面段原样落串；占位符按字段替换。 */
    private sealed interface Token {

        /** 字面段：模板中的固定文案与分隔符，原样保留。 */
        data class Literal(val text: String) : Token

        /** 占位符：对应一枚出处字段。 */
        data class Placeholder(val field: CitationField) : Token
    }

    /**
     * 扫描模板成令牌序列：先吃双写转义括号，再认 `{name}` 占位符；未闭合的 `{` 按字面
     * 保留，不判畸形拒绝。
     */
    private fun parseTemplate(template: String): ParseOutcome {
        val tokens = mutableListOf<Token>()
        val literal = StringBuilder()
        var i = 0
        while (i < template.length) {
            when {
                template.startsWith(ESCAPED_OPEN, i) -> {
                    flushLiteral(literal, tokens)
                    tokens += Token.Literal(PLACEHOLDER_OPEN.toString())
                    i += ESCAPED_OPEN.length
                }
                template.startsWith(ESCAPED_CLOSE, i) -> {
                    flushLiteral(literal, tokens)
                    tokens += Token.Literal(PLACEHOLDER_CLOSE.toString())
                    i += ESCAPED_CLOSE.length
                }
                template[i] == PLACEHOLDER_OPEN -> {
                    val close = template.indexOf(PLACEHOLDER_CLOSE, i + 1)
                    if (close < 0) {
                        literal.append(template[i])
                        i += 1
                        continue
                    }
                    val name = template.substring(i + 1, close)
                    val field = CitationField.fromPlaceholder(name)
                        ?: return ParseOutcome.Unknown(name)
                    flushLiteral(literal, tokens)
                    tokens += Token.Placeholder(field)
                    i = close + 1
                }
                else -> {
                    literal.append(template[i])
                    i += 1
                }
            }
        }
        flushLiteral(literal, tokens)
        return ParseOutcome.Parsed(tokens)
    }

    /** 暂存字面段落库：缓冲非空才成段，避免空字面令牌污染序列。 */
    private fun flushLiteral(buffer: StringBuilder, tokens: MutableList<Token>) {
        if (buffer.isNotEmpty()) {
            tokens += Token.Literal(buffer.toString())
            buffer.clear()
        }
    }

    /** 替换中间结果：成品串 + 已用字段 + 缺失字段 + 书名截断标记，顺序均为模板首现序。 */
    private data class Rendered(
        val text: String,
        val usedFields: List<CitationField>,
        val missingFields: List<CitationField>,
        val bookTruncated: Boolean,
    )

    /** 按令牌序列替换：有值字段落串并记已用；空白字段记缺失并省略占位符。 */
    private fun render(tokens: List<Token>, fields: CitationFields): Rendered {
        val used = linkedSetOf<CitationField>()
        val missing = linkedSetOf<CitationField>()
        val book = normalizeBookTitle(fields.bookTitle)
        val out = StringBuilder()

        for (token in tokens) {
            when (token) {
                is Token.Literal -> out.append(token.text)
                is Token.Placeholder -> {
                    val raw = valueOf(token.field, fields, book.first)
                    if (raw.isBlank()) {
                        missing.add(token.field)
                    } else {
                        used.add(token.field)
                        out.append(raw)
                    }
                }
            }
        }

        return Rendered(
            text = out.toString(),
            usedFields = used.toList(),
            missingFields = missing.toList(),
            bookTruncated = book.second,
        )
    }

    /** 取字段落串值：书名走超长截断后的归一值，其余字段去首尾空白后原样返回。 */
    private fun valueOf(field: CitationField, fields: CitationFields, bookValue: String): String =
        when (field) {
            CitationField.BOOK -> bookValue
            CitationField.CHAPTER -> fields.chapterTitle.trim()
            CitationField.PROGRESS -> fields.progress.trim()
            CitationField.AUTHOR -> fields.author.trim()
        }

    /**
     * 书名归一：去首尾空白；超过 [MAX_CITATION_BOOK_TITLE_LENGTH] 软截断到上限并附
     * [CITATION_ELLIPSIS]，末位若是 UTF-16 低代理则回退一位，不把代理对切成两半。
     *
     * @return 归一后书名与是否被截断的标记
     */
    private fun normalizeBookTitle(raw: String): Pair<String, Boolean> {
        val trimmed = raw.trim()
        if (trimmed.length <= MAX_CITATION_BOOK_TITLE_LENGTH) {
            return trimmed to false
        }
        val room = MAX_CITATION_BOOK_TITLE_LENGTH - CITATION_ELLIPSIS.length
        var count = room.coerceAtLeast(1)
        if (count > 0 && trimmed[count - 1].code in 0xDC00..0xDFFF) {
            count -= 1
        }
        return trimmed.substring(0, count) + CITATION_ELLIPSIS to true
    }
}
