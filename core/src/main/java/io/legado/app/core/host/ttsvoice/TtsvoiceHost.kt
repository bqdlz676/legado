package io.legado.app.core.host.ttsvoice

import io.legado.app.core.host.ttsvoice.VoiceCandidate
import io.legado.app.core.host.ttsvoice.VoiceChoice
import io.legado.app.core.host.ttsvoice.VoiceEvent
import io.legado.app.core.host.ttsvoice.VoiceMark
import io.legado.app.core.host.ttsvoice.VoiceStage
import io.legado.app.core.host.ttsvoice.VoiceState

/**
 * 音色匹配状态机迁移器（纯 JVM，可单测；不读系统钟）。
 * 语种 + 性别精确优先；退而求语种任意性别；再缺档回退候选表首条并记 Degraded。
 */
class TtsvoiceHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: VoiceState = VoiceState(
        candidates = emptyList(),
        chosen = null,
        language = "",
        gender = "",
        loaded = false,
        lastEventMs = 0L,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: VoiceStage = VoiceStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: VoiceMark = VoiceMark.EMPTY
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TtsvoiceStats = TtsvoiceStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: VoiceEvent): VoiceState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is VoiceEvent.LoadCandidates -> onLoadCandidates(event.candidates)
            is VoiceEvent.Match -> onMatch(event.language, event.gender, event.nowMs)
            VoiceEvent.Reset -> onReset()
        }
    }

    private fun onLoadCandidates(candidates: List<VoiceCandidate>): VoiceState {
        state = state.copy(candidates = candidates, chosen = null, loaded = true)
        reason = null
        lastMark = VoiceMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun onMatch(language: String, gender: String, nowMs: Long): VoiceState {
        if (!state.loaded) {
            lastMark = VoiceMark.EMPTY
            lastHint = "no-candidates"
            state = state.copy(language = language, gender = gender, lastEventMs = nowMs)
            return state
        }
        if (language.isBlank() || gender.isBlank()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = VoiceMark.INVALID
            lastHint = "invalid-preference"
            stage = VoiceStage.Failed
            reason = "language and gender must be non-blank"
            state = state.copy(language = language, gender = gender, lastEventMs = nowMs)
            return state
        }
        if (state.candidates.isEmpty()) {
            state = state.copy(language = language, gender = gender, lastEventMs = nowMs)
            lastMark = VoiceMark.EMPTY
            lastHint = "candidate-empty"
            refreshStage()
            return state
        }
        val exact = state.candidates.firstOrNull {
            it.language == language && it.gender == gender
        }
        val langOnly = state.candidates.firstOrNull { it.language == language }
        val picked: VoiceCandidate
        val fallback: Boolean
        when {
            exact != null -> {
                picked = exact
                fallback = false
            }
            langOnly != null -> {
                picked = langOnly
                fallback = true
            }
            else -> {
                picked = state.candidates.first()
                fallback = true
            }
        }
        val choice = VoiceChoice(voiceId = picked.voiceId, fallback = fallback)
        stats = stats.copy(finishedCount = stats.finishedCount + 1)
        if (fallback) {
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
        }
        state = state.copy(
            chosen = choice,
            language = language,
            gender = gender,
            lastEventMs = nowMs,
        )
        reason = null
        lastMark = if (fallback) VoiceMark.FALLBACK else VoiceMark.PLAIN
        lastHint = if (fallback) "voice-fallback" else null
        refreshStage()
        return state
    }

    private fun onReset(): VoiceState {
        state = VoiceState(
            candidates = emptyList(),
            chosen = null,
            language = "",
            gender = "",
            loaded = false,
            lastEventMs = 0L,
        )
        stage = VoiceStage.Empty
        reason = null
        lastMark = VoiceMark.EMPTY
        lastHint = null
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == VoiceStage.Failed) return
        stage = when {
            !state.loaded -> VoiceStage.Empty
            state.candidates.isEmpty() -> VoiceStage.Empty
            stats.fallbackCount > 0 -> VoiceStage.Degraded
            else -> VoiceStage.Ready
        }
    }
}
