package io.legado.app.core.host.dictpick2

/**
 * 长按取词宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 取词口径：
 * - 落点必须是汉字；落点是标点、空白、数字、字母或越界时分别进 Empty / Failed 态。
 * - 以落点为中心，向左、向右逐字扩展，直到碰到非汉字为止；连续汉字上限
 *   [MAX_LEN] 字，超出按落点居中截窗。
 * - 成品词再剥一次首尾空白与标点做兜底；剥后为空进 Empty 态，不兜底成单字。
 * - 成词判定：成品词字数达到 [WORD_MIN] 即视为成词；单字候选不上屏为词。
 * - 偏移非法（负下标、越界、空正文）直接进 Failed 态，结果词为空、区间归零。
 */
class Dictpick2Host {

    private val recorder = Dictpick2StatsRecorder()

    private var initialized = false
    private var last: Pick2Result = Pick2Result(
        word = "",
        span = Pick2Span(0, 0),
        isWord = false,
        length = 0,
        mark = Pick2Mark.OK,
    )

    /**
     * 投递一个取词事件，返回定位结果。
     * 事件先归入定位或复位两条支路，定位前先累计 locates 计数，统计与扩词规则解耦，复位只清轨迹不清累计。
     */
    fun accept(event: Pick2Event): Pick2Result = when (event) {
        is Pick2Event.Locate -> locate(event.text, event.offset)
        is Pick2Event.Reset -> onReset()
    }

    /** 在正文 [text] 的偏移 [offset] 处长按定位取词。 */
    fun locate(text: String, offset: Int): Pick2Result {
        recorder.recordLocate()
        if (text.isEmpty() || offset < 0 || offset >= text.length) {
            recorder.recordInvalid()
            initialized = true
            last = Pick2Result("", Pick2Span(0, 0), false, 0, Pick2Mark.INVALID)
            return last
        }
        val pivot = text[offset]
        if (!isHanzi(pivot)) {
            recorder.recordEmpty()
            initialized = true
            last = Pick2Result("", Pick2Span(0, 0), false, 0, Pick2Mark.EMPTY)
            return last
        }
        var left = offset
        var right = offset + 1
        while (left > 0 && isHanzi(text[left - 1])) left--
        while (right < text.length && isHanzi(text[right])) right++
        val capped = right - left > MAX_LEN
        var winLeft = left
        var winRight = right
        if (capped) {
            val mid = offset - MAX_LEN / 2
            winLeft = mid
            winRight = mid + MAX_LEN
            if (winLeft < left) {
                winLeft = left
                winRight = left + MAX_LEN
            }
            if (winRight > right) {
                winRight = right
                winLeft = right - MAX_LEN
            }
            recorder.recordCapped()
        }
        val slice = text.substring(winLeft, winRight)
        val cleaned = stripWrap(slice)
        if (cleaned.isEmpty()) {
            recorder.recordEmpty()
            initialized = true
            last = Pick2Result("", Pick2Span(0, 0), false, 0, Pick2Mark.EMPTY)
            return last
        }
        val cleanedStart = winLeft + (slice.length - cleaned.length - trailingStrip(slice))
        val isWord = cleaned.length >= WORD_MIN
        val mark = if (capped) Pick2Mark.CAPPED else Pick2Mark.OK
        if (isWord) recorder.recordWord()
        initialized = true
        last = Pick2Result(
            word = cleaned,
            span = Pick2Span(cleanedStart, cleanedStart + cleaned.length),
            isWord = isWord,
            length = cleaned.length,
            mark = mark,
        )
        return last
    }

    /** 当前定位只读结果。 */
    fun state(): Pick2Result = last

    /** 当前宿主显式状态。 */
    fun stage(): Pick2Stage = when {
        !initialized -> Pick2Stage.Empty
        last.mark == Pick2Mark.INVALID -> Pick2Stage.Failed
        last.mark == Pick2Mark.EMPTY -> Pick2Stage.Empty
        last.mark == Pick2Mark.CAPPED -> Pick2Stage.Degraded
        else -> Pick2Stage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): Dictpick2Stats = recorder.snapshot()

    private fun onReset(): Pick2Result {
        initialized = false
        last = Pick2Result("", Pick2Span(0, 0), false, 0, Pick2Mark.OK)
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

    /** 计算尾部被剥掉的字符数，用于回推成品词在源文本中的区间起点。 */
    private fun trailingStrip(input: String): Int {
        var right = input.length
        while (right > 0 && isWrapChar(input[right - 1])) right--
        return input.length - right
    }

    private fun isWrapChar(ch: Char): Boolean = when {
        ch.isWhitespace() -> true
        ch in WRAP_PUNCTUATION -> true
        else -> false
    }

    private fun isHanzi(ch: Char): Boolean {
        val code = ch.code
        return (code in 0x4E00..0x9FFF) || (code in 0x3400..0x4DBF)
    }

    private companion object {

        /** 连续汉字取词上限：超出按落点居中截窗。 */
        const val MAX_LEN = 12

        /** 成词字数下限：达到即视为可上屏的词。 */
        const val WORD_MIN = 2

        /** 首尾可剥标点：ASCII 标点 + 常见中文标点与括引。 */
        val WRAP_PUNCTUATION: Set<Char> = setOf(
            '.', ',', '!', '?', ';', ':', '(', ')', '[', ']', '{', '}', '<', '>',
            '-', '—', '…', '·', '~', '/', '\\', '|',
            '、', '，', '。', '；', '：', '？', '！', '“', '”', '‘', '’',
            '（', '）', '《', '》', '〈', '〉', '【', '】', '～',
        )
    }
}
