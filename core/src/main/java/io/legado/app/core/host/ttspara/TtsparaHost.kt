package io.legado.app.core.host.ttspara

/**
 * 朗读段落队列状态机（纯 JVM，可单测；不读系统钟、不碰平台类型）。
 * 段落按换行切；句段按句末标点切；预计时长只走整数运算：每字毫秒数 = 60000 / 语速。
 */
class TtsparaHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: TtsparaState = TtsparaState(
        blocks = emptyList(),
        charsPerMin = 0,
        loaded = false,
        lastEventMs = 0L,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: TtsparaStage = TtsparaStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TtsparaStats = TtsparaStats.Empty
        private set

    /** 句末标点：句段边界。 */
    private val sentenceEnd = charArrayOf('。', '！', '？', '!', ';', '；')

    /** 事件入口。 */
    fun dispatch(event: TtsparaEvent): TtsparaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TtsparaEvent.LoadContext -> onLoadContext(event.charsPerMin)
            is TtsparaEvent.Compose -> onCompose(event.text, event.nowMs)
            TtsparaEvent.Reset -> onReset()
        }
    }

    private fun onLoadContext(charsPerMin: Int): TtsparaState {
        if (charsPerMin <= 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            reason = "chars per minute must be positive"
            lastHint = "invalid-rate"
            stage = TtsparaStage.Failed
            return state
        }
        state = state.copy(charsPerMin = charsPerMin, loaded = true)
        reason = ""
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onCompose(text: String, nowMs: Long): TtsparaState {
        if (!state.loaded) {
            lastHint = "no-context"
            reason = "compose before context loaded"
            state = state.copy(lastEventMs = nowMs)
            return state
        }
        if (text.isEmpty()) {
            stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
            state = state.copy(blocks = emptyList(), lastEventMs = nowMs)
            lastHint = "empty-text"
            reason = "text is empty"
            stage = TtsparaStage.Empty
            return state
        }
        val blocks = mutableListOf<ParaBlock>()
        var degraded = 0
        var paragraphCount = 0
        var sentenceCount = 0
        var cursor = 0
        while (cursor <= text.length) {
            var lineEnd = cursor
            while (lineEnd < text.length && text[lineEnd] != '\n') {
                lineEnd += 1
            }
            val body = text.substring(cursor, lineEnd)
            if (body.trim().isNotEmpty()) {
                val built = buildBlock(text, cursor, lineEnd, paragraphCount)
                blocks.add(built.block)
                sentenceCount += built.block.sentences.size
                paragraphCount += 1
                if (built.forceClosed) degraded += 1
            }
            if (lineEnd == text.length) break
            cursor = lineEnd + 1
        }
        stats = stats.copy(
            degradedCount = stats.degradedCount + degraded,
            sentenceCount = stats.sentenceCount + sentenceCount,
            paragraphCount = stats.paragraphCount + paragraphCount,
            finishedCount = stats.finishedCount + 1,
        )
        state = state.copy(blocks = blocks, lastEventMs = nowMs)
        reason = ""
        lastHint = if (degraded > 0) "force-closed-sentence" else ""
        refreshStage(degraded > 0)
        return state
    }

    /** 组装一个段落；返回段落与是否存在句尾被迫收口的句段。 */
    private fun buildBlock(
        text: String,
        pStart: Int,
        pEnd: Int,
        paraIndex: Int,
    ): BuiltBlock {
        val sentences = mutableListOf<ParaSentence>()
        var segStart = pStart
        var forceClosed = false
        var charCount = 0
        var estMs = 0
        for (k in pStart until pEnd) {
            if (text[k] in sentenceEnd) {
                val sentence = emitSentence(text, segStart, k + 1)
                if (sentence != null) {
                    sentences.add(sentence)
                    charCount += sentence.charCount
                    estMs += sentence.estMs
                }
                segStart = k + 1
            }
        }
        if (segStart < pEnd) {
            val sentence = emitSentence(text, segStart, pEnd)
            if (sentence != null) {
                sentences.add(sentence)
                charCount += sentence.charCount
                estMs += sentence.estMs
                forceClosed = true
            }
        }
        val block = ParaBlock(
            paraIndex = paraIndex,
            start = pStart,
            end = pEnd,
            charCount = charCount,
            estMs = estMs,
            sentences = sentences,
        )
        return BuiltBlock(block, forceClosed)
    }

    /** 切一个句段；纯空白片段返回 null；时长取整且非空句段至少 1 毫秒。 */
    private fun emitSentence(text: String, lo: Int, hi: Int): ParaSentence? {
        val body = text.substring(lo, hi)
        if (body.trim().isEmpty()) return null
        val count = hi - lo
        val baseMs = 60000 / state.charsPerMin
        val estMs = if (count * baseMs >= 1) count * baseMs else 1
        return ParaSentence(text = body, start = lo, end = hi, charCount = count, estMs = estMs)
    }

    private fun onReset(): TtsparaState {
        state = TtsparaState(blocks = emptyList(), charsPerMin = 0, loaded = false, lastEventMs = 0L)
        stage = TtsparaStage.Empty
        reason = ""
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(degraded: Boolean = false) {
        if (stage == TtsparaStage.Failed) return
        stage = when {
            !state.loaded -> TtsparaStage.Empty
            state.blocks.isEmpty() -> TtsparaStage.Empty
            degraded -> TtsparaStage.Degraded
            else -> TtsparaStage.Ready
        }
    }

    /** 段落组装中间结果：对外只取不可变 [ParaBlock]。 */
    private data class BuiltBlock(val block: ParaBlock, val forceClosed: Boolean)
}
