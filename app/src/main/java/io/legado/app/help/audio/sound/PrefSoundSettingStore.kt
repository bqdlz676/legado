package io.legado.app.help.audio.sound

import android.content.Context
import io.legado.app.constant.PreferKey
import io.legado.app.utils.defaultSharedPreferences

/**
 * [SoundSettingStore] 的 SharedPreferences 实现。
 *
 * - 三态存枚举名；未知 / 缺失档位回落 [SoundMode.DEFAULT]（默认全响，切片-23:40）；
 * - 逐条开关存布尔，键位 `sound_enabled_<eventKey>`，无记录默认 true；
 * - 本类只做键值读写，不读系统音频状态、不碰播放后端。
 */
class PrefSoundSettingStore(context: Context) : SoundSettingStore {

    private val prefs = context.applicationContext.defaultSharedPreferences

    override fun mode(): SoundMode {
        val stored = prefs.getString(PreferKey.soundMode, null)
        return SoundMode.entries.firstOrNull { it.name == stored } ?: SoundMode.DEFAULT
    }

    override fun setMode(mode: SoundMode) {
        prefs.edit().putString(PreferKey.soundMode, mode.name).apply()
    }

    override fun isEntryEnabled(key: String): Boolean =
        prefs.getBoolean(enabledKey(key), true)

    override fun setEntryEnabled(key: String, enabled: Boolean) {
        prefs.edit().putBoolean(enabledKey(key), enabled).apply()
    }

    private fun enabledKey(key: String) = PreferKey.soundEnabledPrefix + key
}
