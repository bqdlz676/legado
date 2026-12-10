package io.legado.app.core.host.dictpick

/**
 * 取词清洗宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 清洗口径：
 * - 首尾剥掉空白与中英文标点；剥后为空词进 Empty 态，不兜底成单字。
 * - 内置古今异体归并表：命中即把异体字替换为标准字，归一化形态单独留存。
 * - 候选挑选：在清洗后非空的候选里保留最长有效词；同长取源表先出现者；
 *   全部无效进 Empty 态。
 * - 区间非法（负下标、起讫颠倒、越界）直接进 Failed 态，结果词为空、区间归零。
 */
class DictpickHost {

    private val recorder = DictpickStatsRecorder()

    private var initialized = false
    private var last: PickResult = PickResult(
        word = "",
        span = PickSpan(0, 0),
        normalized = "",
        mark = PickMark.OK,
    )

    /**
     * 投递一个取词事件，返回清洗结果。
     * 为什么事件分流：Parse 走区间清洗、Candidates 走最长挑选、Reset 回初始态；视觉侧只发事件不改成品词。
     */
    fun accept(event: PickEvent): PickResult = when (event) {
        is PickEvent.Parse -> parse(event.raw, event.start, event.end)
        is PickEvent.Candidates -> pickLongest(event.candidates)
        is PickEvent.Reset -> onReset()
    }

    /**
     * 从源文本 [raw] 的 [start, end) 区间取词并清洗。
     * 为什么区间非法直落 Failed：负下标、起讫颠倒、越界都不静默截断，结果词为空、区间归零。
     */
    fun parse(raw: String, start: Int, end: Int): PickResult {
        recorder.recordParse()
        if (start < 0 || end < 0 || start > end || end > raw.length) {
            recorder.recordInvalid()
            initialized = true
            last = PickResult("", PickSpan(0, 0), "", PickMark.INVALID)
            return last
        }
        val slice = raw.substring(start, end)
        val cleaned = stripWrap(slice)
        val normalized = normalize(cleaned)
        val stripped = cleaned != slice
        val variant = normalized != cleaned
        if (cleaned.isEmpty()) {
            recorder.recordEmpty()
            initialized = true
            last = PickResult("", PickSpan(0, 0), "", PickMark.EMPTY)
            return last
        }
        if (stripped) recorder.recordStripped()
        if (variant) recorder.recordVariant()
        val mark = when {
            variant -> PickMark.VARIANT
            stripped -> PickMark.STRIPPED
            else -> PickMark.OK
        }
        initialized = true
        last = PickResult(word = cleaned, span = PickSpan(start, end), normalized = normalized, mark = mark)
        return last
    }

    /**
     * 在候选列表中保留最长有效词；全部无效返回 EMPTY 结果。
     * 为什么同长取先出现者：长度相同不做二次打分，稳定取源表顺序，重跑结果一致。
     */
    fun pickLongest(candidates: List<PickCandidate>): PickResult {
        recorder.recordLongest()
        var bestIndex = -1
        var bestLen = -1
        for (index in candidates.indices) {
            val cleaned = stripWrap(candidates[index].raw)
            if (cleaned.isEmpty()) continue
            if (cleaned.length > bestLen) {
                bestIndex = index
                bestLen = cleaned.length
            }
        }
        if (bestIndex < 0) {
            recorder.recordEmpty()
            initialized = true
            last = PickResult("", PickSpan(0, 0), "", PickMark.EMPTY)
            return last
        }
        val best = candidates[bestIndex]
        val cleaned = stripWrap(best.raw)
        val normalized = normalize(cleaned)
        val mark = if (normalized != cleaned) PickMark.VARIANT else PickMark.OK
        initialized = true
        last = PickResult(word = cleaned, span = best.span, normalized = normalized, mark = mark)
        return last
    }

    /** 当前清洗只读结果；结果字段全为 val，引用透出后内部帧不被外部改乱。 */
    fun state(): PickResult = last

    /** 当前宿主显式状态；视觉层按枚举分流，不必逐条清洗标记做 when。 */
    fun stage(): PickStage = when {
        !initialized -> PickStage.Empty
        last.mark == PickMark.INVALID -> PickStage.Failed
        last.mark == PickMark.EMPTY -> PickStage.Empty
        last.mark == PickMark.STRIPPED || last.mark == PickMark.VARIANT -> PickStage.Degraded
        else -> PickStage.Ready
    }

    /** 当前累计统计只读快照；键名固定，观测层与测试按名取值。 */
    fun stats(): DictpickStats = recorder.snapshot()

    private fun onReset(): PickResult {
        initialized = false
        last = PickResult("", PickSpan(0, 0), "", PickMark.OK)
        return last
    }

    /** 剥掉首尾空白与中英文标点，保留中间字符。 */
    private fun stripWrap(input: String): String {
        var left = 0
        var right = input.length
        while (left < right && isWrapChar(input[left])) left++
        while (right > left && isWrapChar(input[right - 1])) right--
        return input.substring(left, right)
    }

    private fun isWrapChar(ch: Char): Boolean = when {
        ch.isWhitespace() -> true
        ch in WRAP_PUNCTUATION -> true
        else -> false
    }

    /** 异体字逐字归并为标准字；未命中保持原字。 */
    private fun normalize(input: String): String {
        val out = StringBuilder(input.length)
        for (ch in input) {
            out.append(VARIANT_MAP[ch] ?: ch)
        }
        return out.toString()
    }

    private companion object {
        /** 首尾可剥标点：ASCII 标点 + 常见中文标点与括引。 */
        val WRAP_PUNCTUATION: Set<Char> = setOf(
            '.', ',', '!', '?', ';', ':', '(', ')', '[', ']', '{', '}', '<', '>',
            '-', '—', '…', '·', '~', '/', '\\', '|',
            '、', '，', '。', '；', '：', '？', '！', '“', '”', '‘', '’',
            '（', '）', '《', '》', '〈', '〉', '【', '】', '「', '」', '『', '』', '～',
        )

        /** 古今异体归并表：键为异体，值为标准。 */
        val VARIANT_MAP: Map<Char, Char> = mapOf(
            '裏' to '里',
            '後' to '后',
            '爲' to '为',
            '羣' to '群',
            '衆' to '众',
            '牀' to '床',
            '磚' to '砖',
            '竪' to '竖',
        )
    }
}
