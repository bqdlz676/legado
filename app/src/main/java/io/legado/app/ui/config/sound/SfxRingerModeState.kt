package io.legado.app.ui.config.sound

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.legado.app.audio.sfx.SfxPlaybackEntry
import io.legado.app.audio.sfx.SfxRingerMode
import io.legado.app.audio.sfx.SfxRingerWatcher

/**
 * 可观察的系统铃声态（D27 判定项 E6）。
 *
 * 初值取门面 `SfxPlaybackEntry.ringerMode()`（与播放闸门同源，不另造读法）；
 * 之后由 [SfxRingerWatcher] 监听 `ACTION_RINGER_MODE_CHANGED` 推新值，
 * 设置页「系统铃声态」那一行因此会随用户拨动静音开关实时刷新，不需要退出重进。
 *
 * 生命周期：`DisposableEffect` 配对注册 / 反注册，离开设置页即摘，不在后台长驻。
 */
@Composable
internal fun rememberSfxRingerMode(): SfxRingerMode {
    val context = LocalContext.current
    var mode by remember(context) { mutableStateOf(SfxPlaybackEntry.ringerMode()) }
    DisposableEffect(context) {
        val watcher = SfxRingerWatcher(context) { next -> mode = next }
        watcher.register()
        onDispose { watcher.unregister() }
    }
    return mode
}
