package io.legado.app.help.audio.sound

/** 策略判定结果。 */
enum class PlayDecision { PLAY, SUPPRESS }

/** 抑制原因（供日志与测试断言，不向用户暴露）。 */
enum class SuppressReason {
    /** 规格显式无声事件（气泡消失 / 放大镜消失）。 */
    SILENT_EVENT,

    /** 全局三态处于全静。 */
    MUTED_MODE,

    /** 系统静音/振动模式或勿扰中，尊重系统不发声。 */
    SYSTEM_RINGER_MUTED,

    /** 媒体音量为零。 */
    MEDIA_VOLUME_ZERO,

    /** App 退到后台。 */
    BACKGROUND,

    /** 同一事件在去抖窗口内重复触发。 */
    DEBOUNCED,

    /** 并发流数已达上限。 */
    STREAM_LIMIT,
}

/** 策略输入快照（纯数据，便于单测构造）。 */
data class SoundContext(
    val mode: SoundMode,
    val mediaVolume: Int,
    val ringerMuted: Boolean,
    val doNotDisturb: Boolean,
    val appForeground: Boolean,
    val activeStreams: Int,
    val now: Long,
)

/** 策略输出：是否放行 + 抑制原因（放行时 [reason] 为 null）。 */
data class PolicyResult(val decision: PlayDecision, val reason: SuppressReason?) {
    val play: Boolean get() = decision == PlayDecision.PLAY
}

/**
 * 纯策略层：不触碰 Android 系统服务，输入全部由 [SoundController] 快照注入，可在 JVM 单测中全覆盖。
 */
object SoundPolicy {

    /** F-40：SoundPool setMaxStreams(4)，并发播放上限同值。 */
    const val MAX_STREAMS = 4

    /** 同一事件连点去抖窗口（毫秒）：窗口内重复触发只放首次。 */
    const val DEBOUNCE_WINDOW_MS = 120L

    fun decide(
        effect: SoundEffect,
        context: SoundContext,
        lastPlayAt: Map<String, Long>,
    ): PolicyResult {
        if (effect.silent) return suppress(SuppressReason.SILENT_EVENT)
        if (!context.mode.effectsEnabled) return suppress(SuppressReason.MUTED_MODE)
        if (context.ringerMuted || context.doNotDisturb) {
            return suppress(SuppressReason.SYSTEM_RINGER_MUTED)
        }
        if (context.mediaVolume <= 0) return suppress(SuppressReason.MEDIA_VOLUME_ZERO)
        if (!context.appForeground) return suppress(SuppressReason.BACKGROUND)

        val last = lastPlayAt[effect.eventKey]
        if (last != null && context.now - last < DEBOUNCE_WINDOW_MS) {
            return suppress(SuppressReason.DEBOUNCED)
        }

        if (context.activeStreams >= MAX_STREAMS) return suppress(SuppressReason.STREAM_LIMIT)

        return PolicyResult(PlayDecision.PLAY, null)
    }

    private fun suppress(reason: SuppressReason) = PolicyResult(PlayDecision.SUPPRESS, reason)
}
