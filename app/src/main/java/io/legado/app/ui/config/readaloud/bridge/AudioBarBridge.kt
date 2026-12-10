package io.legado.app.ui.config.readaloud.bridge

import io.legado.app.core.host.audiobar.AudioBarHost
import io.legado.app.core.host.audiobar.AudioBarStats
import io.legado.app.core.host.audiobar.AudioEvent
import io.legado.app.core.host.audiobar.AudioMark
import io.legado.app.core.host.audiobar.AudioStage
import io.legado.app.core.host.audiobar.AudioState
import io.legado.app.core.host.audiobar.TrackStage

/**
 * 朗读浮条桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 只把面板的起播 / 暂停 / 拖动 / 进度上报 / 切段 / 闪避 / 复位动作翻译成 core `audiobar` 事件；
 *    进度越界钳制、超时 / 无时长落终态暂停、切段进度归零保持播放态、闪避只置标志不改播放态等
 *    口径全部收口在 [AudioBarHost]，本桥不复制状态机规则。
 */
class AudioBarBridge(
    private val host: AudioBarHost = AudioBarHost(),
) {

    /** 载入曲目时长；非法负值由 core 落 Failed。 */
    fun loadDuration(ms: Long) {
        host.setDuration(ms)
    }

    /** 播放。 */
    fun play() {
        host.dispatch(AudioEvent.Play)
    }

    /** 暂停。 */
    fun pause() {
        host.dispatch(AudioEvent.Pause)
    }

    /** 拖动进度；越界由 core 钳到 [0, durationMs] 并计 clamped。 */
    fun seek(ms: Long) {
        host.dispatch(AudioEvent.Seek(ms))
    }

    /** 上报播放进度；越界 / 超时口径由 core 收口。 */
    fun reportProgress(ms: Long) {
        host.dispatch(AudioEvent.Progress(ms))
    }

    /** 按枚举切段：进度归零，保持播放状态。 */
    fun setStage(stage: TrackStage) {
        host.dispatch(AudioEvent.SetStage(stage))
    }

    /** 按段落名切段；非法名由 core 回落 DEPLOY 并计 invalid。 */
    fun setStageName(name: String) {
        host.setStageName(name)
    }

    /** 闪避开关：只置标志，不改播放态。 */
    fun duck(on: Boolean) {
        host.dispatch(AudioEvent.Duck(on))
    }

    /** 复位到初始快照（累计统计不清零）。 */
    fun reset() {
        host.dispatch(AudioEvent.Reset)
    }

    /** 当前播放条快照只读视图。 */
    fun snapshot(): AudioBarView {
        val state = host.state
        return AudioBarView(
            stage = state.stage,
            playing = state.playing,
            progressMs = state.progressMs,
            durationMs = state.durationMs,
            ducked = state.ducked,
            hostStage = host.stage,
            reason = host.reason,
            lastMark = host.lastMark,
            lastHint = host.lastHint,
            stats = host.stats,
        )
    }
}

/**
 * 一帧朗读浮条对照视图（app 上屏模型，纯数据）。
 *
 * @property stage 当前配乐段落。
 * @property playing 是否在播放。
 * @property progressMs 当前进度（恒 ≥ 0 且 ≤ durationMs）。
 * @property durationMs 曲目时长；0 表示尚未选轨。
 * @property ducked 是否被压低（闪避标志，不改播放态）。
 * @property hostStage core 显式状态：Ready / Degraded / Empty / Failed。
 * @property reason Failed 携带原因；常规态为 null。
 * @property lastMark 最近一次处置标记。
 * @property lastHint 最近一次可读提示码；无则 null。
 * @property stats 累计只读统计。
 */
data class AudioBarView(
    val stage: TrackStage,
    val playing: Boolean,
    val progressMs: Long,
    val durationMs: Long,
    val ducked: Boolean,
    val hostStage: AudioStage,
    val reason: String?,
    val lastMark: AudioMark,
    val lastHint: String?,
    val stats: AudioBarStats,
)

/**
 * 进度文案纯函数：当前进度 / 曲目时长毫秒；未选轨（时长 0）返回空串落空态文案。
 * 纯 JVM，供面板进度行与单测复用同一口径。
 */
fun barProgressText(state: AudioState): String {
    if (state.durationMs <= 0L) return ""
    return "${state.progressMs} / ${state.durationMs} ms"
}

/**
 * 段落枚举人读标签纯函数；封闭五段全覆盖，未知名回落原文。
 * 纯 JVM，供面板段落行与单测复用同一口径。
 */
fun barStageLabel(stage: TrackStage): String = when (stage) {
    TrackStage.DEPLOY -> "部署"
    TrackStage.MARCH -> "进军"
    TrackStage.BATTLE -> "交战"
    TrackStage.AFTER -> "尾声"
    TrackStage.FINALE -> "终曲"
}
