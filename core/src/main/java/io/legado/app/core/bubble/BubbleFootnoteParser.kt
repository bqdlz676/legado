package io.legado.app.core.bubble

/**
 * 气泡文本脚注标记识别与定义配对纯 JVM 内核（A 段纯新增，只落解析规则；不接 UI、不触网、
 * 不读时钟、不引平台类型）。
 *
 * 〔职责边界〕本件只回答「一段气泡文本里哪些片段是脚注引用点、它们与文末哪条脚注定义配成、
 * 哪些引用缺定义」：吃文本，出密封配对结论。不做跳转动作、不排页续排、不分配新编号、不识别
 * 链接与数量单位；排版测量、点击跳转、注文落页归后置接线层与既有排版件。
 *
 * 〔标记形式，固定〕
 *  - 方括号：`[1]` / `［12］`，括号内阿拉伯数字（半角 / 全角）；
 *  - 圈号：①–⑳、㉑–㉟ 带圈数字；
 *  - 上标数字：⁰¹²³⁴⁵⁶⁷⁸⁹ 组成的上标数字串。
 * 定义区口径：一行首部（允许前导空白）出现上述标记、其后留有正文且正文不再以另一标记开头，
 * 才登记为该注号的文末定义；首部标记后正文仍紧跟另一标记的行属密集引用正文行，回落整行正文
 * 扫描；定义行标记之后的文本不再二次扫描为引用点。首部标记后正文为空的行不算定义，回落正文扫描。
 *
 * 〔配对与孤立口径〕引用点按归一注号与定义配对；同一注号多处引用共用同一条定义；定义缺失的
 * 引用进孤立清单并计数，不静默丢弃；定义重复（同号两条及以上）整文拒绝并列出重复注号。
 *
 * 〔纯 JVM 口径〕不可变数据 + 纯函数；同输入两次调用结论逐字段一致（幂等）；输出按下标 / 注号
 * 升序稳定排列，不依赖集合 hash 序；禁随机、禁 `null` 兜底、禁静默降级。
 */
object BubbleFootnoteParser {

    /** 上标数字字符 → 0..9 位值；超出本集的上标原字不纳入标记。 */
    private val SUPERSCRIPT_DIGIT: Map<Char, Int> = mapOf(
        '⁰' to 0, '¹' to 1, '²' to 2, '³' to 3, '⁴' to 4,
        '⁵' to 5, '⁶' to 6, '⁷' to 7, '⁸' to 8, '⁹' to 9,
    )

    /** 一处标记的识别中间结果：归一注号、形式与相对行内跨度。 */
    private data class Marker(
        val noteNumber: Int,
        val form: FootnoteForm,
        val start: Int,
        val end: Int,
    )

    /**
     * 解析入口：对一段气泡文本做脚注引用点识别与定义配对，出密封结论。
     *
     * 校验次序：空白闸 → 超长闸 → 逐行扫描标记 → 注号越限闸 → 定义重复闸 → 无脚注闸 →
     * 分组配对 → 引用超上限截断（回报真实总数）→ 升序收口。任一非法维度落封闭 sealed 分支，
     * 不抛异常、不补默认结论。
     *
     * @param text 待解析文本；空 / 纯空白 / 超长 / 注号越限 / 定义重复分别落
     *   [BubbleFootnoteState.Rejected]。
     * @return 密封结论三分支：[BubbleFootnoteState.Paired] / [BubbleFootnoteState.NoFootnote] /
     *   [BubbleFootnoteState.Rejected]。
     */
    fun parse(text: String): BubbleFootnoteState {
        // 边界一：空串 / 纯空白——无可解析对象，落空文本拒绝，不造默认结论。
        if (text.isEmpty() || text.isBlank()) {
            return BubbleFootnoteState.Rejected(
                reason = FootnoteRejectReason.EMPTY_TEXT,
                message = "文本为空串或纯空白，无脚注引用可解析，须上层补正文",
                length = text.length,
            )
        }

        // 边界二：超长——拒绝解析，交上层分段后再扫，不在内核做长尾全量匹配。
        if (text.length > FootnoteBudget.MAX_TEXT_LENGTH) {
            return BubbleFootnoteState.Rejected(
                reason = FootnoteRejectReason.TEXT_TOO_LONG,
                message = "文本码元数 ${text.length} 超过上限 ${FootnoteBudget.MAX_TEXT_LENGTH}，交上层分段",
                length = text.length,
            )
        }

        val citations = mutableListOf<FootnoteCitation>()
        val definitions = mutableListOf<FootnoteDefinition>()

        // 按行扫描并维护绝对偏移；定义行与引用点同口径，跨度均为整文 0 起始半开区间。
        var offset = 0
        for (line in text.split("\n")) {
            scanLine(line, offset, citations, definitions)
            offset += line.length + 1
        }

        // 边界三：注号越限——引用点与定义两侧注号任一超上限即拒绝，不在内核压缩编号。
        val overflow = citations.map { it.noteNumber }
            .plus(definitions.map { it.noteNumber })
            .firstOrNull { it > FootnoteBudget.MAX_NOTE_NUMBER }
        if (overflow != null) {
            return BubbleFootnoteState.Rejected(
                reason = FootnoteRejectReason.NOTE_NUMBER_TOO_LARGE,
                message = "注号 $overflow 超过上限 ${FootnoteBudget.MAX_NOTE_NUMBER}，编号口径非法，须上层拆章 / 精简注文",
                length = text.length,
            )
        }

        // 边界四：定义重复——同一注号两条及以上定义即整文拒绝，重复注号升序去重列出。
        val duplicates = definitions
            .groupingBy { it.noteNumber }
            .eachCount()
            .filter { it.value > 1 }
            .keys
            .sorted()
        if (duplicates.isNotEmpty()) {
            return BubbleFootnoteState.Rejected(
                reason = FootnoteRejectReason.DUPLICATE_DEFINITION,
                message = "定义注号 ${duplicates.joinToString(", ")} 重复；同一注号只允许一条文末定义",
                duplicateNumbers = duplicates,
                length = text.length,
            )
        }

        // 无脚注：正文无引用点即不造空配对；文末定义须由正文标记引用，孤立定义留待上层核对。
        if (citations.isEmpty()) {
            return BubbleFootnoteState.NoFootnote(
                reason = "正文内无方括号 / 圈号 / 上标数字脚注引用点，文末定义待正文标记引用",
            )
        }

        val definitionByNumber = definitions.associateBy { it.noteNumber }
        val totalCitations = citations.size

        // 引用超上限：按下标升序取前 [FootnoteBudget.MAX_CITATIONS] 进回报集，真实总数随结论带出。
        val reported = if (totalCitations > FootnoteBudget.MAX_CITATIONS) {
            citations.sortedBy { it.start }.take(FootnoteBudget.MAX_CITATIONS)
        } else {
            citations.sortedBy { it.start }
        }

        val orphanList = reported.filter { !definitionByNumber.containsKey(it.noteNumber) }
        val pairedList = reported.filter { definitionByNumber.containsKey(it.noteNumber) }

        val pairings = pairedList
            .groupBy { it.noteNumber }
            .toSortedMap()
            .map { (noteNumber, group) ->
                FootnotePairing(
                    noteNumber = noteNumber,
                    definition = definitionByNumber.getValue(noteNumber),
                    citations = group.sortedBy { it.start },
                )
            }

        return BubbleFootnoteState.Paired(
            pairings = pairings,
            orphans = orphanList,
            orphanCount = orphanList.size,
            totalCitations = totalCitations,
        )
    }

    /** 扫描一行：先判首部定义，其余位置按引用点逐段识别；绝对偏移由调用方传入。 */
    private fun scanLine(
        line: String,
        offset: Int,
        citations: MutableList<FootnoteCitation>,
        definitions: MutableList<FootnoteDefinition>,
    ) {
        val lead = line.takeWhile { it == ' ' || it == '\t' }
        val leading = tryMarker(line, lead.length)

        if (leading != null) {
            val remainder = line.substring(leading.end)
            val body = remainder.trim()
            // 首部标记之后仍紧跟另一处标记：该行是密集引用正文行，不是文末定义行，
            // 回落整行正文扫描，避免把引用行误登记成定义而触发重复定义拒绝。
            val relStart = remainder.indexOfFirst { it != ' ' && it != '\t' }
            val bodyStartsMarker = relStart >= 0 && tryMarker(line, leading.end + relStart) != null
            if (body.isNotEmpty() && !bodyStartsMarker) {
                definitions.add(
                    FootnoteDefinition(
                        noteNumber = leading.noteNumber,
                        body = body,
                        raw = line,
                        start = offset,
                        end = offset + line.length,
                    ),
                )
                return
            }
            // 首部标记后正文为空：不算定义，回落整行正文扫描。
        }

        var i = lead.length
        while (i < line.length) {
            val marker = tryMarker(line, i)
            if (marker == null) {
                i++
                continue
            }
            citations.add(
                FootnoteCitation(
                    start = offset + marker.start,
                    end = offset + marker.end,
                    noteNumber = marker.noteNumber,
                    form = marker.form,
                    raw = line.substring(marker.start, marker.end),
                ),
            )
            i = marker.end
        }
    }

    /** 在 [text] 的 [at] 位尝试三种形式之一；不成返回 null，不猜归属。 */
    private fun tryMarker(text: String, at: Int): Marker? {
        if (at >= text.length) return null
        tryBracket(text, at)?.let { return it }
        tryCircled(text, at)?.let { return it }
        return trySuperscript(text, at)
    }

    /** 方括号：半角 `[n]` / 全角 `［n］`；括号内至少一位数字，注号须 ≥ 1。 */
    private fun tryBracket(text: String, at: Int): Marker? {
        val open = text[at]
        val close = when (open) {
            '[' -> ']'
            '［' -> '］'
            else -> return null
        }
        var i = at + 1
        var value = 0
        var sawDigit = false
        while (i < text.length && isDigitChar(text[i])) {
            // 钳到上限 +1：超长数字串不做 Int 进位溢出，越限口径统一交入口注号闸拒绝。
            value = (value * 10 + decodeDigit(text[i]))
                .coerceAtMost(FootnoteBudget.MAX_NOTE_NUMBER + 1)
            sawDigit = true
            i++
        }
        if (!sawDigit || i >= text.length || text[i] != close) return null
        if (value < 1) return null
        return Marker(value, FootnoteForm.BRACKET, at, i + 1)
    }

    /** 圈号：①–⑳（U+2460–2473）、㉑–㉟（U+3251–325F），按圈位归一为整数注号。 */
    private fun tryCircled(text: String, at: Int): Marker? {
        val c = text[at]
        val number = when {
            c in '①'..'⑳' -> c - '①' + 1
            c in '㉑'..'㉟' -> c - '㉑' + 21
            else -> return null
        }
        return Marker(number, FootnoteForm.CIRCLED, at, at + 1)
    }

    /** 上标数字：连续上标位组成一个标记；注号须 ≥ 1，解码按位进位。 */
    private fun trySuperscript(text: String, at: Int): Marker? {
        var i = at
        var value = 0
        var sawDigit = false
        while (i < text.length && SUPERSCRIPT_DIGIT.containsKey(text[i])) {
            value = (value * 10 + SUPERSCRIPT_DIGIT.getValue(text[i]))
                .coerceAtMost(FootnoteBudget.MAX_NOTE_NUMBER + 1)
            sawDigit = true
            i++
        }
        if (!sawDigit || value < 1) return null
        return Marker(value, FootnoteForm.SUPERSCRIPT, at, i)
    }

    /** 是否为半角或全角阿拉伯数字字符。 */
    private fun isDigitChar(c: Char): Boolean =
        c in '0'..'9' || c in '０'..'９'

    /** 单个数字字符转 0..9；半角 / 全角同值。 */
    private fun decodeDigit(c: Char): Int = when {
        c in '0'..'9' -> c - '0'
        c in '０'..'９' -> c - '０'
        else -> 0
    }
}
