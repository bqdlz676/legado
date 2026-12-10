package io.legado.app.core.host.audiobar

import io.legado.app.core.host.audiobar.AudioEvent
import io.legado.app.core.host.audiobar.AudioMark
import io.legado.app.core.host.audiobar.AudioStage
import io.legado.app.core.host.audiobar.AudioState
import io.legado.app.core.host.audiobar.TrackStage

/**
 * 配乐五段切换与播放条状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 五段切轨：[AudioEvent.SetStage] 进度归零并保持播放状态；
 * - [AudioEvent.Seek] 钳到 [0, durationMs]，越界计 clamped；
 * - [AudioEvent.Duck] 只置闪避标志，不改播放态；
 * - progress > duration 或 duration=0 时暂停并计 finished；进度不许为负；
 * - 非法段落名回落 DEPLOY 并计 invalid；
 * - 三态 Ready / Degraded(有钳制) / Empty(未选轨) / Failed。
 */
class AudioBarHost {

    /** 当前播放条快照（不可变，外部只读）。 */
    var state: AudioState = AudioState(
        stage = TrackStage.DEPLOY,
        playing = false,
        progressMs = 0L,
        durationMs = 0L,
        ducked = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: AudioStage = AudioStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: AudioMark = AudioMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /**
     * 只读累计统计，不参与判定。
     * 为什么统计与迁移分离：观测口径不反作用于状态机，累计计数改动不会反过来触发迁移。
     */
    var stats: AudioBarStats = AudioBarStats.Empty
        private set

    /** 是否已选轨（载入过时长）。 */
    private var loaded: Boolean = false

    /** 事件入口：所有动作统一在此分派到私有迁移分支，外部不直接改写状态机，保证迁移规则收口一处。 */
    fun dispatch(event: AudioEvent): AudioState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            AudioEvent.Play -> onPlay()
            AudioEvent.Pause -> onPause()
            is AudioEvent.Seek -> onSeek(event.ms)
            is AudioEvent.Progress -> onProgress(event.ms)
            is AudioEvent.SetStage -> onSetStage(event.stage)
            is AudioEvent.Duck -> onDuck(event.on)
            AudioEvent.Reset -> onReset()
        }
    }

    /** 载入曲目时长（壳层选轨时调用）；非法负值落 Failed，不抛异常。 */
    fun setDuration(ms: Long): AudioState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (ms < 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = AudioMark.INVALID
            lastHint = "negative-duration"
            stage = AudioStage.Failed
            reason = "duration is negative"
            return state
        }
        state = state.copy(durationMs = ms)
        loaded = true
        checkFinished()
        refreshStage()
        return state
    }

    /** 按段落名切换；非法名回落 DEPLOY 并计 invalid。 */
    fun setStageName(name: String): AudioState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        val parsed = runCatching { TrackStage.valueOf(name) }.getOrNull()
        if (parsed == null) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            state = state.copy(stage = TrackStage.DEPLOY, progressMs = 0L)
            lastMark = AudioMark.INVALID
            lastHint = "invalid-stage-name"
            refreshStage()
            return state
        }
        state = state.copy(stage = parsed, progressMs = 0L)
        checkFinished()
        refreshStage()
        return state
    }

    private fun onPlay(): AudioState {
        if (state.durationMs <= 0L) {
            // 判据④：无时长不许起播，落终态计 finished。
            state = state.copy(playing = false)
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
            lastMark = AudioMark.FINISHED
            lastHint = "no-duration"
            return state
        }
        state = state.copy(playing = true)
        lastMark = AudioMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun onPause(): AudioState {
        state = state.copy(playing = false)
        lastMark = AudioMark.PAUSED
        lastHint = null
        refreshStage()
        return state
    }

    private fun onSeek(ms: Long): AudioState {
        val max = state.durationMs.coerceAtLeast(0L)
        val outOfBounds = ms < 0L || ms > max
        val progress = ms.coerceIn(0L, max)
        state = state.copy(progressMs = progress)
        if (outOfBounds) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = AudioMark.CLAMPED
            lastHint = "seek-clamped"
        } else {
            lastMark = AudioMark.PLAIN
            lastHint = null
        }
        checkFinished()
        refreshStage()
        return state
    }

    private fun onProgress(ms: Long): AudioState {
        val max = state.durationMs.coerceAtLeast(0L)
        val outOfBounds = ms < 0L || ms > max
        val progress = ms.coerceIn(0L, max)
        state = state.copy(progressMs = progress)
        if (outOfBounds) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = AudioMark.CLAMPED
            lastHint = "progress-clamped"
        } else {
            lastMark = AudioMark.PLAIN
            lastHint = null
        }
        checkFinished()
        refreshStage()
        return state
    }

    private fun onSetStage(stage: TrackStage): AudioState {
        // 判据①：进度归零，播放状态保持不变。
        state = state.copy(stage = stage, progressMs = 0L)
        lastMark = AudioMark.PLAIN
        lastHint = null
        checkFinished()
        refreshStage()
        return state
    }

    private fun onDuck(on: Boolean): AudioState {
        // 判据③：只置闪避标志，播放态原样保留。
        state = state.copy(ducked = on)
        lastMark = if (on) AudioMark.DUCKED else AudioMark.PLAIN
        lastHint = null
        return state
    }

    private fun onReset(): AudioState {
        state = AudioState(
            stage = TrackStage.DEPLOY,
            playing = false,
            progressMs = 0L,
            durationMs = 0L,
            ducked = false,
        )
        loaded = false
        stage = AudioStage.Empty
        reason = null
        lastMark = AudioMark.PLAIN
        lastHint = null
        return state
    }

    /** 超时 / 无时长落终态：暂停并计 finished；不重复计数。 */
    private fun checkFinished() {
        val overdue = state.durationMs <= 0L || state.progressMs > state.durationMs
        if (overdue && state.playing) {
            state = state.copy(playing = false)
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
            lastMark = AudioMark.FINISHED
            lastHint = "finished"
        }
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == AudioStage.Failed) return
        stage = when {
            !loaded -> AudioStage.Empty
            stats.clampedCount > 0 -> AudioStage.Degraded
            else -> AudioStage.Ready
        }
    }
}
