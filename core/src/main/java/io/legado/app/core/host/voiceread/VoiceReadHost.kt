package io.legado.app.core.host.voiceread

import io.legado.app.core.host.voiceread.SpeakPhase
import io.legado.app.core.host.voiceread.VoiceEvent
import io.legado.app.core.host.voiceread.VoiceMark
import io.legado.app.core.host.voiceread.VoiceProfile
import io.legado.app.core.host.voiceread.VoiceReadStats
import io.legado.app.core.host.voiceread.VoiceStage
import io.legado.app.core.host.voiceread.VoiceState

/**
 * TTS 朗读状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：[VoiceEvent.SetProfile] 语速 / 音调钳到 [0.5, 2.0]，越界计 clamped；
 * - 判据②：[VoiceEvent.Play] 句序越界（<0 或 ≥ 句数）回落 0 计 invalid；
 * - 判据③：[VoiceEvent.SentenceDone] 句序 +1，到末句自动进 IDLE 计 finished；
 * - 判据④：[VoiceEvent.Buffer] 进 BUFFERING 并只记最长等待，恢复时清 0 计 buffered；
 * - 判据⑤：PAUSED 下的 [VoiceEvent.SentenceDone] 被丢弃计 rejected；
 * - 判据⑥：五相位如上；Degraded = 有钳制或 invalid。
 *
 * 状态口径（D3）：Empty 以「章节已载入 / 配置已下发」两个显式标志判定，
 * 不用句数为零隐式判空；仅下发过配置并发生钳制的宿主不得被压回 Empty。
 */
class VoiceReadHost {

    /** 语速合法下限。 */
    private companion object {
        const val RATE_MIN = 0.5f
        const val RATE_MAX = 2.0f
        const val PITCH_MIN = 0.5f
        const val PITCH_MAX = 2.0f
    }

    /** 当前朗读快照（不可变，外部只读）。 */
    var state: VoiceState = VoiceState(
        profile = VoiceProfile(1.0f, 1.0f, ""),
        phase = SpeakPhase.IDLE,
        sentenceIndex = 0,
        sentenceCount = 0,
        pendingMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: VoiceStage = VoiceStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: VoiceMark = VoiceMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: VoiceReadStats = VoiceReadStats.Empty
        private set

    /** 章节是否已成功载入（负值载入不计为已载入）。 */
    private var chapterLoaded: Boolean = false

    /** 语音配置是否已显式下发。 */
    private var profileSet: Boolean = false

    /** 降级标记：一旦出现钳制或非法入参，持续保持 Degraded。 */
    private var degradedSeen: Boolean = false

    /**
     * 事件入口。
     * 为什么事件收口在这一个分派：轮廓钳制、句序推进、缓冲等待与暂停丢弃只此一处改内部朗读态，
     * 外部不就地改句序相位，保证 Ready/Degraded/Empty/Failed 五相位迁移与朗读口径一致。
     */
    fun dispatch(event: VoiceEvent): VoiceState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is VoiceEvent.SetProfile -> onSetProfile(event.p)
            is VoiceEvent.Play -> onPlay(event.index)
            VoiceEvent.Pause -> onPause()
            VoiceEvent.Resume -> onResume()
            VoiceEvent.SentenceDone -> onSentenceDone()
            is VoiceEvent.Buffer -> onBuffer(event.ms)
            is VoiceEvent.Fail -> onFail(event.reason)
            VoiceEvent.Reset -> onReset()
        }
    }

    /** 载入章节句数（壳层起播前调用）；负值回落 0 计 invalid。 */
    fun loadChapter(count: Int): VoiceState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (count < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            degradedSeen = true
            lastMark = VoiceMark.INVALID
            lastHint = "negative-count"
            state = state.copy(sentenceCount = 0, sentenceIndex = 0, pendingMs = 0L)
            refreshStage()
            return state
        }
        chapterLoaded = true
        state = state.copy(sentenceCount = count, sentenceIndex = 0, pendingMs = 0L)
        lastMark = VoiceMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun onSetProfile(p: VoiceProfile): VoiceState {
        val rate = p.speechRate.coerceIn(RATE_MIN, RATE_MAX)
        val pitch = p.pitch.coerceIn(PITCH_MIN, PITCH_MAX)
        val outOfBounds = p.speechRate < RATE_MIN || p.speechRate > RATE_MAX ||
            p.pitch < PITCH_MIN || p.pitch > PITCH_MAX
        profileSet = true
        state = state.copy(profile = VoiceProfile(rate, pitch, p.voiceId))
        if (outOfBounds) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            degradedSeen = true
            lastMark = VoiceMark.CLAMPED
            lastHint = "profile-clamped"
        } else {
            lastMark = VoiceMark.PLAIN
            lastHint = null
        }
        refreshStage()
        return state
    }

    private fun onPlay(index: Int): VoiceState {
        val invalid = index < 0 || index >= state.sentenceCount
        val target = if (invalid) 0 else index
        state = state.copy(
            sentenceIndex = target,
            phase = SpeakPhase.SPEAKING,
            pendingMs = 0L,
        )
        if (invalid) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            degradedSeen = true
            lastMark = VoiceMark.INVALID
            lastHint = "play-index-invalid"
        } else {
            lastMark = VoiceMark.PLAIN
            lastHint = null
        }
        refreshStage()
        return state
    }

    private fun onPause(): VoiceState {
        if (state.phase == SpeakPhase.FAILED) {
            lastMark = VoiceMark.REJECTED
            lastHint = "pause-after-fail"
            return state
        }
        state = state.copy(phase = SpeakPhase.PAUSED)
        lastMark = VoiceMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun onResume(): VoiceState {
        if (state.phase == SpeakPhase.BUFFERING) {
            // 判据④：缓冲恢复时等待清零，计 buffered。
            state = state.copy(phase = SpeakPhase.SPEAKING, pendingMs = 0L)
            stats = stats.copy(bufferedCount = stats.bufferedCount + 1)
            lastMark = VoiceMark.BUFFERED
            lastHint = "buffer-recovered"
        } else {
            if (state.phase == SpeakPhase.PAUSED) {
                state = state.copy(phase = SpeakPhase.SPEAKING)
            }
            lastMark = VoiceMark.PLAIN
            lastHint = null
        }
        refreshStage()
        return state
    }

    private fun onSentenceDone(): VoiceState {
        // 判据⑤：暂停相位下句完成上报被丢弃，状态原样不动。
        if (state.phase == SpeakPhase.PAUSED) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = VoiceMark.REJECTED
            lastHint = "done-while-paused"
            return state
        }
        val next = state.sentenceIndex + 1
        if (state.sentenceCount > 0 && next >= state.sentenceCount) {
            // 判据③：到末句自动回 IDLE，计 finished。
            state = state.copy(
                sentenceIndex = state.sentenceCount,
                phase = SpeakPhase.IDLE,
                pendingMs = 0L,
            )
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
            lastMark = VoiceMark.FINISHED
            lastHint = "finished"
        } else {
            state = state.copy(sentenceIndex = next)
            lastMark = VoiceMark.PLAIN
            lastHint = null
        }
        refreshStage()
        return state
    }

    private fun onBuffer(ms: Long): VoiceState {
        // 判据④：负值等待按 0 收；多次缓冲只保留最长等待。
        val wait = ms.coerceAtLeast(0L)
        val longest = maxOf(state.pendingMs, wait)
        state = state.copy(phase = SpeakPhase.BUFFERING, pendingMs = longest)
        lastMark = VoiceMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun onFail(reason: String): VoiceState {
        state = state.copy(phase = SpeakPhase.FAILED)
        this.reason = reason
        stage = VoiceStage.Failed
        lastMark = VoiceMark.PLAIN
        lastHint = null
        return state
    }

    private fun onReset(): VoiceState {
        state = VoiceState(
            profile = VoiceProfile(1.0f, 1.0f, ""),
            phase = SpeakPhase.IDLE,
            sentenceIndex = 0,
            sentenceCount = 0,
            pendingMs = 0L,
        )
        chapterLoaded = false
        profileSet = false
        degradedSeen = false
        reason = null
        lastMark = VoiceMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == VoiceStage.Failed) return
        stage = when {
            !chapterLoaded && !profileSet -> VoiceStage.Empty
            degradedSeen -> VoiceStage.Degraded
            else -> VoiceStage.Ready
        }
    }
}
