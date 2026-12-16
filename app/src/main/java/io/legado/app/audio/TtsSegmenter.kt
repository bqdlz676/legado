package io.legado.app.audio

/**
 * 正文断句器（X74，纯 JVM 函数，不持 Context、不读偏好、可离线单测）。
 *
 * 〔断句规则〕
 *  1. 先按换行分段：真实正文的段落换行必为断句点，段内再按句末标点切；
 *  2. 强句末边界：`。！？!?…`（省略号）；次级边界：`；;`（分号）；软边界：`，,`（逗号）
 *     ——停顿更细，高亮颗粒随之更细，边界标点保留在句尾；
 *  3. 边界标点后紧跟的闭引号 / 闭括号（`」』”’"）》]`）一并纳入上一句，不单独残留；
 *  4. 前导空白不计入句首下标；整段为空白、纯标点 / 符号 / 控制字符的行跳过，不产空句；
 *  5. 段内无标点的长段落整段成一句，不做字数硬切——超长输入的切片由引擎桥按系统
 *     `getMaxSpeechInputLength()` 口径处理，断句层不替引擎拆词。
 *
 * 〔停顿策略〕在既有标点切段基础上，按 [TtsPausePolicy] 在段首 / 段尾边界计算停顿并写入
 * [TtsSegment.pauseBeforeMs] / [TtsSegment.pauseAfterMs]；数据词典命中由可注入的
 * [TtsPauseDictionary] 提供，未注入时回落纯标点分段，停顿字段默认 0，旧行为不破。
 * 段内词典词的词间停顿不在句段边界上，本层不拆词，留待合成侧按词级 utterance 处理。
 *
 * 〔下标〕产出的 [TtsSegment.charStart] / [TtsSegment.charEnd] 基于归一化后正文的
 * UTF-16 下标（`\r\n` 归一为 `\n` 后累计），与系统 range 回调同口径；代理对不被切断。
 */
object TtsSegmenter {

    /** 句末 / 次级 / 软边界标点（逗号为规格 200ms 停顿边界）。 */
    private val boundary = charArrayOf('。', '！', '？', '!', '?', '…', '；', ';', '，', ',')

    /** 跟在边界标点后、应随上一句收尾的闭引号 / 闭括号。 */
    private val closingQuote = charArrayOf('」', '』', '”', '’', '"', ')', '）', ']', '》')

    /** 纯空白之外、无实义的填充字符：标点 / 符号 / 控制字符，整段命中则跳过。 */
    private val fillerRegex = Regex("^[\\p{P}\\p{S}\\p{C}]+$")

    /**
     * 把 [text] 断成有序句段；输入为空时返回空列表，不抛异常。
     *
     * @param dictionary 可注入的数据词典（典故 / 人名 / 地名）；null 时用空词典，
     *   回落纯标点分段，停顿字段默认 0。
     */
    fun segment(text: String, dictionary: TtsPauseDictionary? = null): List<TtsSegment> {
        if (text.isEmpty()) return emptyList()
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        val raw = mutableListOf<TtsSegment>()
        var offset = 0
        normalized.split('\n').forEach { line ->
            segmentLine(line, offset, raw)
            offset += line.length + 1
        }
        if (raw.isEmpty()) return emptyList()

        val gaps = GapTable(normalized.length)
        gaps.applyDictionary(normalized, dictionary ?: NoOpTtsPauseDictionary)
        gaps.applyFunctionWords(normalized)
        gaps.applyPunctuation(normalized)

        return raw.mapIndexed { index, segment ->
            val before = gaps.before[segment.charStart]
            val after = gaps.after[segment.charEnd - 1]
            segment.copy(
                index = index,
                pauseBeforeMs = before?.ms ?: 0,
                pauseAfterMs = after?.ms ?: 0,
                pauseKind = after?.kind ?: before?.kind,
            )
        }
    }

    private fun segmentLine(line: String, offset: Int, out: MutableList<TtsSegment>) {
        if (line.isEmpty()) return
        var segStart = 0
        var i = 0
        while (i < line.length) {
            if (boundary.contains(line[i])) {
                var end = i + 1
                if (end < line.length && closingQuote.contains(line[end])) end++
                emit(line, offset, segStart, end, out)
                segStart = end
                i = end
                continue
            }
            i++
        }
        if (segStart < line.length) {
            emit(line, offset, segStart, line.length, out)
        }
    }

    private fun emit(
        line: String,
        offset: Int,
        rawStart: Int,
        rawEnd: Int,
        out: MutableList<TtsSegment>,
    ) {
        var start = rawStart
        var end = rawEnd
        while (start < end && line[start].isWhitespace()) start++
        if (start >= end) return
        // 代理对守卫：不把一对代理字符切散。
        if (Character.isLowSurrogate(line[start])) start++
        if (end > start && end < line.length &&
            Character.isHighSurrogate(line[end - 1]) &&
            Character.isLowSurrogate(line[end])
        ) end--
        val slice = line.substring(start, end)
        if (fillerRegex.matches(slice.trim())) return
        out.add(
            TtsSegment(
                index = out.size,
                charStart = offset + start,
                charEnd = offset + end,
                text = slice,
            ),
        )
    }

    /** 边界停顿候选：同一位置多类命中按优先级取一，时长不叠加。 */
    private class GapCandidate(val ms: Int, val kind: PauseKind)

    /** 段首 / 段尾两侧停顿槽位表：before[p] 为下标 p 字符之前的停顿，after[p] 为下标 p 字符之后的停顿。 */
    private class GapTable(length: Int) {
        val before = arrayOfNulls<GapCandidate>(length + 1)
        val after = arrayOfNulls<GapCandidate>(length)

        fun offerBefore(pos: Int, ms: Int, kind: PauseKind) {
            if (ms <= 0 || pos < 0 || pos >= before.size) return
            before[pos] = merge(before[pos], ms, kind)
        }

        fun offerAfter(pos: Int, ms: Int, kind: PauseKind) {
            if (ms <= 0 || pos >= after.size) return
            after[pos] = merge(after[pos], ms, kind)
        }

        private fun merge(current: GapCandidate?, ms: Int, kind: PauseKind): GapCandidate {
            if (current == null) return GapCandidate(ms, kind)
            if (TtsPausePolicy.stronger(kind, current.kind)) return GapCandidate(ms, kind)
            if (kind == current.kind && ms > current.ms) return GapCandidate(ms, kind)
            return current
        }
    }

    private fun GapTable.applyDictionary(text: String, dictionary: TtsPauseDictionary) {
        val hits = runCatching { dictionary.lookup(text, 0, text.length) }
            .getOrDefault(emptyList())
        hits.forEach { hit ->
            if (hit.charStart < 0 || hit.charEnd <= hit.charStart || hit.charEnd > text.length) {
                return@forEach
            }
            offerBefore(hit.charStart, TtsPausePolicy.beforeMs(hit.kind), hit.kind)
            offerAfter(hit.charEnd - 1, TtsPausePolicy.afterMs(hit.kind), hit.kind)
        }
    }

    private fun GapTable.applyFunctionWords(text: String) {
        text.forEachIndexed { pos, ch ->
            if (TtsPausePolicy.FUNCTION_WORDS.contains(ch)) {
                offerBefore(
                    pos,
                    TtsPausePolicy.FUNCTION_WORD_PAUSE_MS,
                    PauseKind.FUNCTION_WORD,
                )
            }
        }
    }

    private fun GapTable.applyPunctuation(text: String) {
        text.forEachIndexed { pos, ch ->
            val ms = TtsPausePolicy.punctuationAfterMs(ch)
            if (ms > 0) offerAfter(pos, ms, PauseKind.PUNCTUATION)
        }
    }
}
