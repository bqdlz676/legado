package io.legado.app.help.audio.sound

/**
 * 全局三态开关（F-37 / F-39）：🔊 全响 / 🔈 仅音效 / 🔇 全静。
 *
 * 注意：BGM 是否播放由 D26 推演 BGM 层按 [SOUND_ONLY] 判定；
 * 本层只负责音效（[SoundEffect]）是否放行，不读不写 BGM 通道。
 */
enum class SoundMode(val label: String) {

    /** 全响：音效 + BGM。 */
    ALL_ON("全响"),

    /** 仅音效：BGM 关，音效保留。 */
    SOUND_ONLY("仅音效"),

    /** 全静：音效与 BGM 都关。 */
    MUTED("已静音");

    /** 音效是否放行；仅 [MUTED] 全静时关闭音效。 */
    val effectsEnabled: Boolean get() = this != MUTED

    companion object {
        /** F-39：首次安装无偏好记录时默认全响。 */
        val DEFAULT: SoundMode = ALL_ON
    }
}
