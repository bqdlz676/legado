package io.legado.app.ui.sandbox.port

/**
 * FU-703 静音跟随判定端口（乙组 W10 沙盘与路由依赖端口）。
 *
 * 〔互补〕本口只做「系统音量变化 → 生效模式」的判定收口；播放音量的实际应用归
 * 播放端口（与既有 `SpeakerPlaybackAdapter` 互补，不重复、不直连 SoundPool）。
 *
 * 〔显式优先〕用户显式选择 [MODE_ON] / [MODE_MUTED] 后，系统音量变化**不得覆盖**
 * 该选择；仅跟随系统态 [MODE_FOLLOW_SYSTEM] 才按系统音量取态。
 *
 * 〔三态口径〕
 *  - [MODE_ON] 有声；
 *  - [MODE_MUTED] 静音；
 *  - [MODE_FOLLOW_SYSTEM] 跟随系统：系统音量为 0 落静音，其余跟随系统口径。
 */
interface SilenceFollowPort {

    /**
     * 系统音量变化回调，返回当前应生效的模式字符串。
     *
     * @param volume 系统音量（0 为静音；负值按 0 兜底）。
     * @param mode 当前已登记模式；显式 ON / MUTED 原样返回，不被音量翻转。
     */
    fun onSystemVolumeChanged(volume: Int, mode: String): String

    companion object {
        /** 有声模式。 */
        const val MODE_ON: String = "ON"

        /** 静音模式。 */
        const val MODE_MUTED: String = "MUTED"

        /** 跟随系统模式。 */
        const val MODE_FOLLOW_SYSTEM: String = "FOLLOW_SYSTEM"
    }
}

/**
 * 默认判定实现：显式模式优先；跟随系统态按音量取态；非法模式按跟随系统口径兜底。
 */
object DefaultSilenceFollowPort : SilenceFollowPort {

    override fun onSystemVolumeChanged(volume: Int, mode: String): String {
        // 显式优先：ON / MUTED 原样保留，系统音量不得覆盖。
        when (mode) {
            SilenceFollowPort.MODE_ON -> return SilenceFollowPort.MODE_ON
            SilenceFollowPort.MODE_MUTED -> return SilenceFollowPort.MODE_MUTED
        }
        // 跟随系统（含未知 / 非法模式字符串）：音量 0 或负值落静音，其余跟随系统。
        val effectiveVolume = if (volume < 0) 0 else volume
        return if (effectiveVolume == 0) {
            SilenceFollowPort.MODE_MUTED
        } else {
            SilenceFollowPort.MODE_FOLLOW_SYSTEM
        }
    }
}
