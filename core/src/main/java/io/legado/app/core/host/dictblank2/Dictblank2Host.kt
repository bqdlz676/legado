package io.legado.app.core.host.dictblank2

/**
 * 词典空态判定宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无浮点）。
 *
 * 归类口径（按优先级自上而下命中）：
 * - 词面为空白：未取到词 NoWord；即便释义列表也为空，仍以未取到词为先。
 * - 释义列表为空：无释义 NoSense。
 * - 释义逐条剥首尾空白标点后全部为空：释义全空白 SenseBlank。
 * - 至少一条释义有内容：Ready；若其中混有空白释义，按混合降级 Degraded 展示。
 * - 调用时刻入参 [nowMs] 为负视为非法入参，进 Failed 态；宿主自身不读系统时钟。
 */
class Dictblank2Host {

    private val recorder = Dictblank2StatsRecorder()

    private var initialized = false
    private var lastNowMs = 0L
    private var last: Blank2Copy = Blank2Copy(
        copyKey = "",
        suggestion = "",
        kind = Blank2Kind.None,
        mark = Blank2Mark.Ready,
    )

    /**
     * 投递一个空态事件，返回文案判定结果。
     * 事件先归入判定或复位两条支路，判定前先累计 resolves 计数，统计与归类解耦，复位只清轨迹不清累计。
     */
    fun accept(event: Blank2Event): Blank2Copy = when (event) {
        is Blank2Event.Assess -> assess(event.text, event.senses, event.nowMs)
        is Blank2Event.Reset -> onReset()
    }

    /** 判定词面 [text] 与释义 [senses]；[nowMs] 为调用时刻入参。 */
    fun assess(text: String, senses: List<String>, nowMs: Long): Blank2Copy {
        recorder.recordResolve()
        lastNowMs = nowMs
        hasMixedBlank = false
        if (nowMs < 0) {
            recorder.recordInvalid()
            initialized = true
            last = Blank2Copy("", "", Blank2Kind.None, Blank2Mark.Invalid)
            return last
        }
        if (text.isBlank()) {
            recorder.recordNoWord()
            initialized = true
            last = Blank2Copy(COPY_NO_WORD, SUGGEST_NO_WORD, Blank2Kind.NoWord, Blank2Mark.NoWord)
            return last
        }
        if (senses.isEmpty()) {
            recorder.recordNoSense()
            initialized = true
            last = Blank2Copy(COPY_NO_SENSE, SUGGEST_NO_SENSE, Blank2Kind.NoSense, Blank2Mark.NoSense)
            return last
        }
        var anyBlank = false
        for (sense in senses) {
            if (stripWrap(sense).isEmpty()) anyBlank = true
        }
        if (!anyBlank) {
            recorder.recordReady()
            initialized = true
            last = Blank2Copy(COPY_READY, SUGGEST_READY, Blank2Kind.None, Blank2Mark.Ready)
            return last
        }
        var allBlank = true
        for (sense in senses) {
            if (stripWrap(sense).isNotEmpty()) allBlank = false
        }
        if (allBlank) {
            recorder.recordSenseBlank()
            initialized = true
            last = Blank2Copy(COPY_SENSE_BLANK, SUGGEST_SENSE_BLANK, Blank2Kind.SenseBlank, Blank2Mark.SenseBlank)
            return last
        }
        recorder.recordDegraded()
        hasMixedBlank = true
        initialized = true
        last = Blank2Copy(COPY_READY, SUGGEST_READY, Blank2Kind.None, Blank2Mark.Ready)
        return last
    }

    /** 当前文案只读结果。 */
    fun state(): Blank2Copy = last

    /** 当前宿主显式状态。 */
    fun stage(): Blank2Stage = when {
        !initialized -> Blank2Stage.Empty
        last.mark == Blank2Mark.Invalid -> Blank2Stage.Failed
        last.mark == Blank2Mark.NoWord || last.mark == Blank2Mark.NoSense ||
            last.mark == Blank2Mark.SenseBlank -> Blank2Stage.Empty
        last.mark == Blank2Mark.Ready && hasMixedBlank -> Blank2Stage.Degraded
        else -> Blank2Stage.Ready
    }

    /** 最近一次调用时刻入参；未判定时为 0。 */
    fun lastNowMs(): Long = lastNowMs

    /** 当前累计统计只读快照。 */
    fun stats(): Dictblank2Stats = recorder.snapshot()

    private var hasMixedBlank = false

    private fun onReset(): Blank2Copy {
        initialized = false
        lastNowMs = 0L
        hasMixedBlank = false
        last = Blank2Copy("", "", Blank2Kind.None, Blank2Mark.Ready)
        return last
    }

    /** 剥掉首尾空白与中英文标点；空串直接返回空串。 */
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

    private companion object {

        const val COPY_NO_WORD = "dict.blank.no_word"
        const val COPY_NO_SENSE = "dict.blank.no_sense"
        const val COPY_SENSE_BLANK = "dict.blank.sense_blank"
        const val COPY_READY = "dict.blank.ready"

        const val SUGGEST_NO_WORD = "请换一个位置长按取词"
        const val SUGGEST_NO_SENSE = "该词条暂无释义，可切换词典源"
        const val SUGGEST_SENSE_BLANK = "释义内容为空，可稍后重试"
        const val SUGGEST_READY = "查看完整释义"

        /** 首尾可剥标点：ASCII 标点 + 常见中文标点与括引。 */
        val WRAP_PUNCTUATION: Set<Char> = setOf(
            '.', ',', '!', '?', ';', ':', '(', ')', '[', ']', '{', '}', '<', '>',
            '-', '—', '…', '·', '~', '/', '\\', '|',
            '、', '，', '。', '；', '：', '？', '！', '“', '”', '‘', '’',
            '（', '）', '《', '》', '〈', '〉', '【', '】', '～',
        )
    }
}
