package io.legado.app.help.audio.sound

/**
 * 系统音频状态提供者（Android 适配层注入；纯策略层不直接读系统服务）。
 */
interface SystemAudioState {
    /** 当前媒体流音量（0..max）。 */
    val mediaVolume: Int

    /** 系统是否处于静音/振动模式。 */
    val ringerMuted: Boolean

    /** 系统勿扰（DND）是否开启。 */
    val doNotDisturb: Boolean
}

/**
 * 音效播放后端契约：预加载、播放、释放。
 * Android SoundPool 适配实现见 [AndroidSoundPoolPlayer]。
 */
interface SoundPlayer {

    /** 预加载全部可发声事件到内存（F-40：触发时零延迟）。 */
    fun preload()

    /** 播放单个已预加载事件；资产缺失/解码失败时静默 no-op，不崩（验收判据 8）。 */
    fun play(effect: SoundEffect)

    /** 释放播放通道与已加载资源。 */
    fun release()
}

/** 可注入时钟，便于去抖策略在单测中固定/推进时间。 */
fun interface SoundClock {
    fun nowMillis(): Long
}
