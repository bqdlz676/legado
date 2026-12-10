package io.legado.app.audio.sfx

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager

/**
 * 系统铃声态变化观察者（D27 判定项 E6）。
 *
 * 为什么存在：`SfxPlaybackEntry.ringerMode()` 是**每次现读**的（`play` 闸门因此本来就是实时的），
 * 但设置页那一行「系统铃声态」是 Composition 时读一次的快照 —— 用户下拉通知栏拨到静音后，
 * 设置页仍显示"正常响铃 · 音效按三态发声"，等于给了一个错的现状。用户看到的是假信息，
 * 属于"看得下去"里的错误态。
 *
 * 做法：动态注册 `ACTION_RINGER_MODE_CHANGED`（API 17+，**保护性系统广播**，只由系统发出，
 * 因此按仓库既有 `receiver/NetworkChangedListener.kt:63` 的写法直接 `registerReceiver` 不带
 * exported 标志，也不新增 try-catch —— 该广播在 API 34 的注册标志新规下属于豁免的系统广播）。
 *
 * 边界：本类只做"变化了 → 回调最新枚举"，不持有 Compose 状态、不改三态、不碰偏好；
 * 注册 / 反注册必须配对（调用方用 `DisposableEffect` 保证）。
 */
class SfxRingerWatcher(
    private val context: Context,
    private val onChanged: (SfxRingerMode) -> Unit,
) {

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != AudioManager.RINGER_MODE_CHANGED_ACTION) return
            onChanged(readCurrent())
        }
    }

    private val filter = IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION)

    /** 当前系统铃声态；读失败 / 未知码值落 [SfxRingerMode.UNKNOWN]（与门面同口径）。 */
    fun readCurrent(): SfxRingerMode {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return SfxRingerMode.UNKNOWN
        return SfxRingerMode.fromAudioMode(audio.ringerMode)
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    fun register() {
        context.registerReceiver(receiver, filter)
    }

    fun unregister() {
        context.unregisterReceiver(receiver)
    }
}
