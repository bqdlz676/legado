package io.legado.app.core.host.ttsblank

/**
 * 朗读前提空态状态机（纯 JVM，可单测；不读系统钟、不碰平台类型）。
 * 判定优先级：文本为空 → 语速非法 → 无引擎；三态各配文案键与一条建议。
 */
class TtsblankHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: TtsblankState = TtsblankState(
        cause = BlankCause.None,
        copyKey = "",
        suggestion = "",
        textNonEmpty = false,
        rateValid = false,
        enginePresent = false,
        lastEventMs = 0L,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: TtsblankStage = TtsblankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TtsblankStats = TtsblankStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: TtsblankEvent): TtsblankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TtsblankEvent.Assess -> onAssess(event.text, event.charsPerMin, event.enginePresent, event.nowMs)
            TtsblankEvent.Reset -> onReset()
        }
    }

    private fun onAssess(text: String, charsPerMin: Int, enginePresent: Boolean, nowMs: Long): TtsblankState {
        if (text.length > MAX_CONTEXT_LENGTH) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            reason = "context too long"
            stage = TtsblankStage.Failed
            state = state.copy(lastEventMs = nowMs)
            return state
        }
        val textNonEmpty = text.trim().isNotEmpty()
        val rateInBand = charsPerMin in MIN_RATE..MAX_RATE
        val rateValid = charsPerMin > 0 && rateInBand
        val cause: BlankCause = when {
            !textNonEmpty -> BlankCause.EmptyText
            charsPerMin <= 0 -> BlankCause.RateInvalid
            !enginePresent -> BlankCause.NoEngine
            else -> BlankCause.None
        }
        val degraded = cause == BlankCause.None && !rateInBand
        when (cause) {
            BlankCause.EmptyText -> stats = stats.copy(emptyTextCount = stats.emptyTextCount + 1)
            BlankCause.RateInvalid -> stats = stats.copy(rateInvalidCount = stats.rateInvalidCount + 1)
            BlankCause.NoEngine -> stats = stats.copy(noEngineCount = stats.noEngineCount + 1)
            BlankCause.None -> stats = stats.copy(readyCount = stats.readyCount + 1)
        }
        if (degraded) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
        }
        val copyKey = copyKeyOf(cause)
        val suggestion = suggestionOf(cause)
        state = state.copy(
            cause = cause,
            copyKey = copyKey,
            suggestion = suggestion,
            textNonEmpty = textNonEmpty,
            rateValid = rateValid,
            enginePresent = enginePresent,
            lastEventMs = nowMs,
        )
        reason = ""
        stage = when {
            cause != BlankCause.None -> TtsblankStage.Empty
            degraded -> TtsblankStage.Degraded
            else -> TtsblankStage.Ready
        }
        return state
    }

    private fun onReset(): TtsblankState {
        state = TtsblankState(
            cause = BlankCause.None,
            copyKey = "",
            suggestion = "",
            textNonEmpty = false,
            rateValid = false,
            enginePresent = false,
            lastEventMs = 0L,
        )
        stage = TtsblankStage.Empty
        reason = ""
        return state
    }

    private fun copyKeyOf(cause: BlankCause): String = when (cause) {
        BlankCause.None -> "tts.ready"
        BlankCause.EmptyText -> "tts.blank.empty_text"
        BlankCause.RateInvalid -> "tts.blank.rate_invalid"
        BlankCause.NoEngine -> "tts.blank.no_engine"
    }

    private fun suggestionOf(cause: BlankCause): String = when (cause) {
        BlankCause.None -> ""
        BlankCause.EmptyText -> "先加入要朗读的章节内容"
        BlankCause.RateInvalid -> "把语速调到有效范围后再试"
        BlankCause.NoEngine -> "安装或启用一个朗读引擎"
    }

    private companion object {

        /** 上下文允许的最大字符数；超出按非法处理。 */
        const val MAX_CONTEXT_LENGTH = 512
        const val MIN_RATE = 60
        const val MAX_RATE = 1200
    }
}
