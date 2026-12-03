package io.legado.app.core.lang

/**
 * 标点宽归一纯 JVM 内核（纯规则、零平台依赖、确定性；不调 `java.util.Locale`、不读
 * 配置 / 时钟 / 网络 / 资源文件；同输入两次调用逐字段一致，结论按扫描序排列，不依赖哈希序）。
 *
 * 〔职责〕按标点左右邻居脚本把标点在全角 / 半角之间归一：两侧均汉字用全角；两侧含拉丁或
 * 数字用半角；单侧汉字单侧拉丁按「贴汉字优先」取全角；引号成对开闭映射；省略号按上下文
 * 统一形态；URL 与尖括号围栏片段整段跳过并回报跳过数，跳过片段不静默。
 *
 * 〔规格锚点〕全半角归一规则与文本上限在 `docs/落文-规格切片/`、`docs/落文-设计规格.md`
 * 中均无条文命中（已实读 grep「全角 / 半角 / 标点宽 / 逗号句号 / 省略号」），属兜底口径：
 * 文本上限沿用同包 [TextNormalizer] 的 `MAX_INPUT_LENGTH`
 * （core/src/main/java/io/legado/app/core/lang/TextNormalizer.kt:59，2_000_000 字符），
 * 与正文清洗同一 stage、同量级；全半角对照表取值见 [DEFAULT_HALF_TO_FULL]。
 *
 * 〔分工口径〕叠字标点收敛、破折号归一归 [TextNormalizer]；竖排连排占位压缩与朝向归
 * `core/compute/VerticalPunctuationCompress.kt`；本件只做源文本标点宽归，不改占位格数、
 * 不调行距字距、不做避头尾。
 */
object PunctWidthNormalizer {

    /** 文本上限：输入字符数超过此值显式拒绝，不截断继续归一（兜底口径，回源同包 TextNormalizer.kt:59）。 */
    const val MAX_INPUT_LENGTH: Int = 2_000_000

    /** 默认半角 → 全角对照表：成对标点除引号外开闭同形直转；引号由成对映射分支专管，不入此表。 */
    val DEFAULT_HALF_TO_FULL: Map<Char, Char> = mapOf(
        ',' to '，',
        '.' to '。',
        ';' to '；',
        ':' to '：',
        '!' to '！',
        '?' to '？',
        '(' to '（',
        ')' to '）',
    )

    /** 全角保留集：只属中文语境、无半角对照的标点，任何上下文都原样保留，不参与宽归。 */
    private val FULLWIDTH_KEEP: Set<Char> = setOf(
        '、', '《', '》', '〈', '〉', '「', '」', '『', '』',
        '【', '】', '〔', '〕', '—', '–', '·',
    )

    /** 引号字符集：开闭方向由成对状态机判定，不按字形猜左右。 */
    private val QUOTE_CHARS: Set<Char> = setOf(
        '"', '\'', '“', '”', '‘', '’', '「', '」', '『', '』',
    )

    /** URL 前缀 http：命中后整段吃到下一处空白。 */
    private const val URL_PREFIX_HTTP: String = "http://"

    /** URL 前缀 https：命中后整段吃到下一处空白。 */
    private const val URL_PREFIX_HTTPS: String = "https://"

    /**
     * 归一主入口：纯函数；[mapping] 为半角 → 全角对照表，缺省取 [DEFAULT_HALF_TO_FULL]。
     *
     * @param raw 待归一原文；空串 / 全空白落 [PunctWidthState.NoChange]，超上限 / 空表 /
     *   未映射全角符号落 [PunctWidthState.Rejected]。
     * @param mapping 全半角对照表；为空按 [PunctRejectReason.EMPTY_MAPPING_TABLE] 拒绝。
     */
    fun normalize(raw: String, mapping: Map<Char, Char> = DEFAULT_HALF_TO_FULL): PunctWidthState {
        val events = mutableListOf<PunctWidthEvent>()

        if (raw.isEmpty()) {
            return PunctWidthState.NoChange(raw, events.toList())
        }
        if (raw.isBlank()) {
            return PunctWidthState.NoChange(raw, events.toList())
        }
        if (raw.length > MAX_INPUT_LENGTH) {
            val detail = "输入 ${raw.length} 字符 > 上限 $MAX_INPUT_LENGTH，拒绝归一"
            events.add(PunctWidthEvent.Rejected(PunctRejectReason.OVERLONG, detail))
            return PunctWidthState.Rejected(raw, PunctRejectReason.OVERLONG, detail, events.toList())
        }
        if (mapping.isEmpty()) {
            val detail = "全半角对照表为空，无可执行映射，拒绝归一"
            events.add(PunctWidthEvent.Rejected(PunctRejectReason.EMPTY_MAPPING_TABLE, detail))
            return PunctWidthState.Rejected(raw, PunctRejectReason.EMPTY_MAPPING_TABLE, detail, events.toList())
        }

        val fullToHalf = mapping.entries.associateBy({ it.value }, { it.key })
        val rules = mutableListOf<PunctWidthRule>()
        val out = StringBuilder(raw.length)
        var skippedSegments = 0
        var quoteIsOpen = true
        var index = 0

        while (index < raw.length) {
            val ch = raw[index]

            val urlEnd = matchUrl(raw, index)
            if (urlEnd > index) {
                events.add(
                    PunctWidthEvent.SkippedSegment(SkipKind.URL, index, urlEnd, "URL 片段跳过不归一"),
                )
                skippedSegments++
                out.append(raw, index, urlEnd)
                index = urlEnd
                quoteIsOpen = true
                continue
            }

            if (ch == '<') {
                val close = raw.indexOf('>', index)
                val fenceEnd = if (close >= 0) close + 1 else raw.length
                events.add(
                    PunctWidthEvent.SkippedSegment(
                        SkipKind.ANGLE_FENCE, index, fenceEnd, "尖括号围栏片段跳过不归一",
                    ),
                )
                skippedSegments++
                out.append(raw, index, fenceEnd)
                index = fenceEnd
                quoteIsOpen = true
                continue
            }

            if (ch == '\n') {
                out.append(ch)
                quoteIsOpen = true
                index++
                continue
            }

            if (isEllipsisStart(raw, index)) {
                val end = ellipsisEnd(raw, index)
                val left = neighborBefore(raw, index)
                val right = neighborAt(raw, end)
                val target = if (left == NeighborScript.HAN || right == NeighborScript.HAN) "……" else "..."
                val original = raw.substring(index, end)
                if (original != target) {
                    val rule = PunctWidthRule(left, right, ch, targetForm(left, right), target.first())
                    rules.add(rule)
                    events.add(PunctWidthEvent.Replaced(rule, index, original, target))
                }
                out.append(target)
                index = end
                continue
            }

            val left = neighborBefore(raw, index)
            val right = neighborAfter(raw, index)

            if (ch in QUOTE_CHARS) {
                val width = targetForm(left, right)
                val mapped = mapQuote(ch, width, quoteIsOpen)
                quoteIsOpen = !quoteIsOpen
                if (mapped != ch) {
                    val rule = PunctWidthRule(left, right, ch, width, mapped)
                    rules.add(rule)
                    events.add(PunctWidthEvent.Replaced(rule, index, ch.toString(), mapped.toString()))
                }
                out.append(mapped)
                index++
                continue
            }

            val width = targetForm(left, right)
            val replacement = when (width) {
                PunctTarget.FULLWIDTH -> mapping[ch]
                PunctTarget.HALFWIDTH -> fullToHalf[ch]
                PunctTarget.KEEP -> null
            }
            if (replacement != null && replacement != ch) {
                val rule = PunctWidthRule(left, right, ch, width, replacement)
                rules.add(rule)
                events.add(PunctWidthEvent.Replaced(rule, index, ch.toString(), replacement.toString()))
                out.append(replacement)
                index++
                continue
            }
            if (ch in fullToHalf) {
                // 对照表内的全角形态：当前上下文无需反向转换，原样保留，不判未映射。
                out.append(ch)
                index++
                continue
            }

            if (isUnmappedFullwidthPunct(ch)) {
                val detail = "出现未映射的全角符号「$ch」，对照表与保留集均无条目，拒绝归一"
                events.add(PunctWidthEvent.Rejected(PunctRejectReason.UNMAPPED_FULLWIDTH, detail))
                return PunctWidthState.Rejected(
                    raw, PunctRejectReason.UNMAPPED_FULLWIDTH, detail, events.toList(),
                )
            }

            out.append(ch)
            index++
        }

        return if (rules.isEmpty() && skippedSegments == 0) {
            PunctWidthState.NoChange(out.toString(), events.toList())
        } else {
            PunctWidthState.Normalized(
                text = out.toString(),
                replacementCount = rules.size,
                rules = rules.toList(),
                skippedSegmentCount = skippedSegments,
                events = events.toList(),
            )
        }
    }

    /**
     * 上下文目标形态判定（内部口径，供同包单测直达）：贴汉字优先；两侧拉丁 / 数字取半角；
     * 两侧皆 OTHER / 缺邻保留原样。
     */
    internal fun targetForm(left: NeighborScript, right: NeighborScript): PunctTarget = when {
        left == NeighborScript.HAN || right == NeighborScript.HAN -> PunctTarget.FULLWIDTH
        left == NeighborScript.LATIN || left == NeighborScript.DIGIT ||
            right == NeighborScript.LATIN || right == NeighborScript.DIGIT -> PunctTarget.HALFWIDTH
        else -> PunctTarget.KEEP
    }

    /** 单码点邻居脚本归属（内部口径）：先汉字、再拉丁、再数字，其余归 OTHER。 */
    internal fun classify(code: Int): NeighborScript = when {
        isHan(code) -> NeighborScript.HAN
        isLatin(code) -> NeighborScript.LATIN
        Character.getType(code) == Character.DECIMAL_DIGIT_NUMBER.toInt() -> NeighborScript.DIGIT
        else -> NeighborScript.OTHER
    }

    /** URL 匹配：命中前缀返回片段末位下标（不含），未命中返回当前下标。 */
    private fun matchUrl(raw: String, index: Int): Int {
        if (!raw.startsWith(URL_PREFIX_HTTPS, index) && !raw.startsWith(URL_PREFIX_HTTP, index)) {
            return index
        }
        var end = index
        while (end < raw.length && !raw[end].isWhitespace()) end++
        return end
    }

    /** 省略号起点：全角省略号字符，或连续三个及以上半角句点。 */
    private fun isEllipsisStart(raw: String, index: Int): Boolean {
        val ch = raw[index]
        if (ch == '…') return true
        if (ch != '.') return false
        return index + 2 < raw.length && raw[index + 1] == '.' && raw[index + 2] == '.'
    }

    /** 省略号片段末位：连续 `.` 与 `…` 一并计入同一段。 */
    private fun ellipsisEnd(raw: String, index: Int): Int {
        var end = index
        while (end < raw.length && (raw[end] == '.' || raw[end] == '…')) end++
        return end
    }

    /** 左侧邻居：取下一码点（边缘缺邻归 OTHER）。 */
    private fun neighborBefore(raw: String, index: Int): NeighborScript {
        if (index == 0) return NeighborScript.OTHER
        return classify(raw.codePointAt(index - 1))
    }

    /** 右侧邻居：取后一码点（边缘缺邻归 OTHER）。 */
    private fun neighborAfter(raw: String, index: Int): NeighborScript {
        if (index + 1 >= raw.length) return NeighborScript.OTHER
        return classify(raw.codePointAt(index + 1))
    }

    /** 指定下标处的邻居码点；越界归 OTHER。 */
    private fun neighborAt(raw: String, index: Int): NeighborScript =
        if (index in raw.indices) classify(raw.codePointAt(index)) else NeighborScript.OTHER

    /** 引号成对映射：全角目标按开闭方向取弯引号，半角目标统一为直引号；KEEP 原样返回。 */
    private fun mapQuote(ch: Char, width: PunctTarget, isOpen: Boolean): Char = when (width) {
        PunctTarget.FULLWIDTH -> when (ch) {
            '"' -> if (isOpen) '“' else '”'
            '\'' -> if (isOpen) '‘' else '’'
            else -> ch
        }
        PunctTarget.HALFWIDTH -> when (ch) {
            '“', '”', '「', '」', '『', '』' -> '"'
            '‘', '’' -> '\''
            else -> ch
        }
        PunctTarget.KEEP -> ch
    }

    /** 未映射全角标点判定：全角区块内的标点类字符，且不在保留集 / 引号集 / 省略号内。 */
    private fun isUnmappedFullwidthPunct(ch: Char): Boolean {
        val code = ch.toInt()
        if (ch in FULLWIDTH_KEEP || ch in QUOTE_CHARS || ch == '…') return false
        if (code !in 0x3000..0x303F && code !in 0xFF00..0xFFEF) return false
        return when (Character.getType(code)) {
            Character.DASH_PUNCTUATION.toInt(),
            Character.START_PUNCTUATION.toInt(),
            Character.END_PUNCTUATION.toInt(),
            Character.CONNECTOR_PUNCTUATION.toInt(),
            Character.INITIAL_QUOTE_PUNCTUATION.toInt(),
            Character.FINAL_QUOTE_PUNCTUATION.toInt(),
            Character.OTHER_PUNCTUATION.toInt() -> true
            else -> false
        }
    }

    /** 汉字块：CJK 统一表意文字、扩展 A、兼容表意文字（BMP 主用面）。 */
    private fun isHan(code: Int): Boolean = when {
        code in 0x3400..0x4DBF -> true
        code in 0x4E00..0x9FFF -> true
        code in 0xF900..0xFAFF -> true
        else -> false
    }

    /** 拉丁块：基本拉丁、Latin-1 补充、拉丁扩展 A / B。 */
    private fun isLatin(code: Int): Boolean = when {
        code in 0x0041..0x005A -> true
        code in 0x0061..0x007A -> true
        code in 0x00C0..0x00D6 -> true
        code in 0x00D8..0x00F6 -> true
        code in 0x00F8..0x00FF -> true
        code in 0x0100..0x017F -> true
        code in 0x0180..0x024F -> true
        else -> false
    }
}
