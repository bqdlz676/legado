package io.legado.app.help.audio.sound

import android.content.Context
import android.media.AudioManager
import android.os.Build

/** [SystemAudioState] 的 Android 实现：读媒体音量、铃声模式与勿扰 zen 模式。 */
internal class AndroidSystemAudioState(context: Context) : SystemAudioState {

    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    override val mediaVolume: Int
        get() = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)

    override val ringerMuted: Boolean
        get() = audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL

    override val doNotDisturb: Boolean
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            audioManager.zenMode != AudioManager.ZEN_MODE_OFF
        } else {
            false
        }
}
