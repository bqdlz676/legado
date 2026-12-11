package io.legado.app.audio.sfx

/**
 * 系统铃声模式（纯 JVM 镜像，不引用 android.media.AudioManager）。
 *
 * 码值对齐 AudioManager 既有常量：RINGER_MODE_SILENT = 0、RINGER_MODE_VIBRATE = 1、
 * RINGER_MODE_NORMAL = 2；读取侧适配器在门面层把 AudioManager.ringerMode 原始码值
 * 交 [fromAudioMode] 收口，本枚举不持有平台类型，便于纯 JVM 单测固定铃声态决策。
 *
 * 降级口径边界：系统静音 / 振动下音效是否发声，规格原文未给正式口径（路线-D27 第七节
 * F-73 第 5 条），本层只落推导兜底策略：静音 / 振动态不发起可听播放；正式口径待规格裁决。
 */
enum class SfxRingerMode {

    /** 静音模式：系统不发声，音效一并降级不播。 */
    SILENT,

    /** 振动模式：系统仅振动，音效不发声（兜底口径，待规格确认）。 */
    VIBRATE,

    /** 正常响铃模式：允许按三态与音量策略发声。 */
    NORMAL,

    /** 铃声态读取失败 / 未知码值：保守降级，不发起可听播放。 */
    UNKNOWN,

    ;

    companion object {

        /** AudioManager.RINGER_MODE_SILENT 原始码值（0）。 */
        const val AUDIO_RINGER_SILENT = 0

        /** AudioManager.RINGER_MODE_VIBRATE 原始码值（1）。 */
        const val AUDIO_RINGER_VIBRATE = 1

        /** AudioManager.RINGER_MODE_NORMAL 原始码值（2）。 */
        const val AUDIO_RINGER_NORMAL = 2

        /**
         * AudioManager 原始铃声码值反查枚举；非 0/1/2 落 [UNKNOWN]，由策略层保守降级。
         */
        fun fromAudioMode(mode: Int): SfxRingerMode = when (mode) {
            AUDIO_RINGER_SILENT -> SILENT
            AUDIO_RINGER_VIBRATE -> VIBRATE
            AUDIO_RINGER_NORMAL -> NORMAL
            else -> UNKNOWN
        }
    }
}
