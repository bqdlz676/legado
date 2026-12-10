package io.legado.app.help.audio.sound

/**
 * 音效偏好持久化契约（纯 Kotlin，不直接持有 SharedPreferences）。
 *
 * 口径（切片-23:36/:38/:40）：
 * - 三态 [SoundMode] 全局唯一状态源，阅读底栏与设置页镜像双向同步；
 * - 逐条开关按事件 key 落盘；首次安装无记录时默认放行（默认全响）；
 * - Android 侧实现见 `PrefSoundSettingStore`；单测用内存假实现覆盖持久化往返。
 */
interface SoundSettingStore {

    /** 当前三态；无记录时回落 [SoundMode.DEFAULT]。 */
    fun mode(): SoundMode

    /** 落盘三态。 */
    fun setMode(mode: SoundMode)

    /** 逐条开关；无记录默认 true（默认全响）。 */
    fun isEntryEnabled(key: String): Boolean

    /** 落盘逐条开关。 */
    fun setEntryEnabled(key: String, enabled: Boolean)
}
