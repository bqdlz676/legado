package io.legado.app.help.audio.sound

/**
 * 音效策略控制器：串联三态开关、系统音频状态、前后台生命周期、连点去抖与并发上限，
 * 再把放行事件交给 [SoundPlayer] 后端。纯 Kotlin，不依赖 Android 类，可在 JVM 单测中驱动。
 */
class SoundController(
    private val player: SoundPlayer,
    private val systemState: SystemAudioState,
    private val clock: SoundClock,
) : SoundRuntimeBackend {

    /** 全局三态；默认 [SoundMode.DEFAULT]（F-39 全响）。 */
    override var mode: SoundMode = SoundMode.DEFAULT

    @Volatile
    private var appForeground = true

    private val lastPlayAt = mutableMapOf<String, Long>()

    @Volatile
    private var activeStreams = 0

    /** 预加载后端全部音效资产。 */
    override fun preload() = player.preload()

    /** 生命周期：进入前台。 */
    override fun onForeground() {
        appForeground = true
    }

    /** 生命周期：退到后台。 */
    override fun onBackground() {
        appForeground = false
    }

    /**
     * 事件入口：按 [SoundPolicy] 判定后决定是否交后端播放。
     * @return 策略判定结果，供调用方记录抑制原因。
     */
    override fun play(effect: SoundEffect): PolicyResult {
        val context = SoundContext(
            mode = mode,
            mediaVolume = systemState.mediaVolume,
            ringerMuted = systemState.ringerMuted,
            doNotDisturb = systemState.doNotDisturb,
            appForeground = appForeground,
            activeStreams = activeStreams,
            now = clock.nowMillis(),
        )
        val result = SoundPolicy.decide(effect, context, lastPlayAt)
        if (result.play) {
            lastPlayAt[effect.eventKey] = context.now
            activeStreams++
            player.play(effect)
        }
        return result
    }

    /** 后端流结束回调：归还一个并发槽位。 */
    fun notifyStreamFinished() {
        if (activeStreams > 0) activeStreams--
    }

    /** 释放后端并清掉去抖/并发记账。 */
    override fun release() {
        lastPlayAt.clear()
        activeStreams = 0
        player.release()
    }
}
