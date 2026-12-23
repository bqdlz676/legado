package io.legado.app.core.a11y.deepen.speak

/**
 * 朗读文本拼装纯计算内核：标题 + 正文 + 状态三段合成播报文本；缺项跳过不留空字，
 * 停顿标点间补气口，超长按句截断，单句超长再硬截字。
 *
 * 为什么是纯对象：不读时钟、不接 TTS、不引平台 API；同一份输入两次调用结果逐字一致。
 * 截断只作用于正文与合成尾段，标题 / 状态作为元信息优先保留。
 */
object SpeakAssembler {

    /** 段位分隔气口：标题 / 正文 / 状态之间的停顿占位，TTS 层见到即顿一下。 */
    private const val SECTION_GAP: String = " "

    /** 句内气口：停顿标点后补入的停顿占位；与段位分隔同形但单独计数。 */
    private const val BREATH_GAP: String = " "

    /** 硬截断收尾省略号：单句超长切字后挂尾，标识有内容被舍弃。 */
    private const val ELLIPSIS: String = "…"

    /** 句内停顿标点：逗号、顿号、分号、冒号；其后补气口。 */
    private val PAUSE_MARKS: Set<Char> = setOf('，', '、', '；', '：')

    /** 句末标点：按句截断的收口边界。 */
    private val SENTENCE_ENDERS: Set<Char> = setOf('。', '！', '？', '…')

    /** 拼装结果封闭集合：就绪 / 全空两态互斥，禁 `null`。 */
    sealed class SpeakOutcome {

        /** 就绪：成文片段 + 拼装留痕。 */
        data class Ready(val piece: SpeakPiece, val trace: Trace) : SpeakOutcome()

        /** 全空：三段均为空白；上层须先回传页面内容。 */
        data class EmptyInput(val reason: String) : SpeakOutcome()
    }

    /**
     * 拼装入口。
     *
     * 规则：空白段位跳过；停顿标点后补气口；正文先按句装入预算，装不下的尾句舍弃；
     * 首句即超预算则硬截字并挂省略号；合成文本最终再过一次上限兜底。
     *
     * @param title 标题段；`null` / 空白视为缺项。
     * @param body 正文段；`null` / 空白视为缺项。
     * @param status 状态段（如「第 3 页 / 共 12 页」）；`null` / 空白视为缺项。
     * @param maxChars 合成文本字数上限；≤ 0 落 [SpeakOutcome.EmptyInput]。
     * @param nowMs 拼装时刻（毫秒，入参化，禁读系统钟）。
     */
    fun assemble(
        title: String?,
        body: String?,
        status: String?,
        maxChars: Int,
        nowMs: Long,
    ): SpeakOutcome {
        // 上限先闸：非法上限不猜默认值，避免静默放宽截断口径。
        if (maxChars <= 0) {
            return SpeakOutcome.EmptyInput(reason = "字数上限非法：$maxChars（须 > 0）")
        }

        // 缺项跳过：三段逐一归一化，空白段位进 skipped 留痕，不进保留表。
        val raw = listOf(
            SpeakSection.TITLE to title,
            SpeakSection.BODY to body,
            SpeakSection.STATUS to status,
        )
        val retained = mutableListOf<SpeakSegment>()
        val skipped = mutableListOf<SpeakSection>()
        raw.forEach { (section, text) ->
            val trimmed = text?.trim().orEmpty()
            if (trimmed.isEmpty()) skipped += section else retained += SpeakSegment(section, trimmed)
        }
        if (retained.isEmpty()) {
            return SpeakOutcome.EmptyInput(reason = "标题 / 正文 / 状态三段全空，无可拼装文本")
        }

        // 正文按句选留：标题 / 状态为固定前缀，正文逐句装入剩余预算。
        val fixed = retained.filter { it.section != SpeakSection.BODY }
        val bodySeg = retained.firstOrNull { it.section == SpeakSection.BODY }
        val fixedText = fixed.joinToString(SECTION_GAP) { it.text }

        var bodyText: String? = null
        var truncated = false
        var omittedTail = false
        var truncatedAt = -1

        if (bodySeg != null) {
            val sentences = splitSentences(bodySeg.text)
            // 预算 = 上限 - 固定前缀 - 段位分隔位；预算为负说明前缀已超限。
            val separatorCost = if (fixed.isNotEmpty() && sentences.isNotEmpty()) 1 else 0
            val budget = maxChars - fixedText.length - separatorCost
            when {
                sentences.isEmpty() -> bodyText = null
                budget <= 0 -> {
                    // 前缀已占满预算：正文整段舍弃，标记截断留痕。
                    truncated = true
                    omittedTail = true
                    truncatedAt = 0
                }
                else -> {
                    val kept = mutableListOf<String>()
                    var used = 0
                    var idx = 0
                    while (idx < sentences.size) {
                        val add = sentences[idx].length + if (kept.isEmpty()) 0 else 1
                        if (used + add > budget) break
                        kept += sentences[idx]
                        used += add
                        idx += 1
                    }
                    omittedTail = idx < sentences.size
                    when {
                        kept.isEmpty() -> {
                            // 首句即超预算：硬截字 + 省略号，不再整句保留。
                            bodyText = sentences[0].take(budget).trimEnd() + ELLIPSIS
                            truncated = true
                            omittedTail = true
                            truncatedAt = 0
                        }
                        else -> {
                            bodyText = kept.joinToString("")
                            truncated = omittedTail
                            truncatedAt = if (omittedTail) idx - 1 else -1
                        }
                    }
                }
            }
        }

        // 按原序组装最终成文段：标题 → 正文 → 状态；正文被截空则不占位。
        val finalSegments = mutableListOf<SpeakSegment>()
        retained.forEach { seg ->
            when (seg.section) {
                SpeakSection.BODY -> if (bodyText != null) finalSegments += SpeakSegment(seg.section, bodyText)
                else -> finalSegments += seg
            }
        }

        // 气口插入放在选句之后：被舍弃尾句里的标点不计气口，避免虚报停顿数。
        var breathTotal = 0
        val parts = finalSegments.map { seg ->
            val (breathed, breaths) = insertBreaths(seg.text)
            breathTotal += breaths
            SpeakPart(section = seg.section, text = breathed)
        }

        var assembled = parts.joinToString(SECTION_GAP) { it.text }
        // 最终兜底：前缀加正文仍超上限（如标题本身极长），硬截尾段并挂省略号。
        if (assembled.length > maxChars) {
            assembled = assembled.take(maxChars).trimEnd() + ELLIPSIS
            truncated = true
            omittedTail = true
        }

        val piece = SpeakPiece(
            parts = parts,
            assembledText = assembled,
            breathCount = breathTotal,
            truncated = truncated,
            omittedTail = omittedTail,
        )
        val trace = Trace(
            skippedSections = skipped.toList(),
            breathInserted = breathTotal,
            truncatedAtSentence = truncatedAt,
            nowMs = nowMs,
        )
        return SpeakOutcome.Ready(piece = piece, trace = trace)
    }

    /** 句级切分：句末标点随句收口；末句无标点收尾时剩余文字自成一句。 */
    private fun splitSentences(body: String): List<String> {
        if (body.isEmpty()) return emptyList()
        val sentences = mutableListOf<String>()
        var start = 0
        body.forEachIndexed { index, ch ->
            if (ch in SENTENCE_ENDERS) {
                val piece = body.substring(start, index + 1).trim()
                if (piece.isNotEmpty()) sentences += piece
                start = index + 1
            }
        }
        val tail = body.substring(start).trim()
        if (tail.isNotEmpty()) sentences += tail
        return sentences
    }

    /** 停顿标点后补气口；后随已是空格则不重复补，返回成文与补入气口数。 */
    private fun insertBreaths(text: String): Pair<String, Int> {
        val out = StringBuilder(text.length + 4)
        var count = 0
        text.forEachIndexed { index, ch ->
            out.append(ch)
            if (ch in PAUSE_MARKS) {
                val next = text.getOrNull(index + 1)
                if (next != ' ' && next != '　') {
                    out.append(BREATH_GAP)
                    count += 1
                }
            }
        }
        return out.toString() to count
    }
}
