package io.legado.app.ui.config.sound

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.legado.app.help.audio.sound.AndroidSoundAssetResolver
import io.legado.app.help.audio.sound.InkSoundPreviewPlayer
import io.legado.app.help.audio.sound.PrefSoundSettingStore
import io.legado.app.help.audio.sound.SoundPanelModel
import io.legado.app.help.audio.sound.SoundRegistry

/**
 * 音效面板桥接：把注册表 / 持久化 / 试听端口 / 资产解析器装配成 [SoundPanelModel]。
 *
 * 接线口径：
 *  - 面板与本桥不直接持有 SoundPool；试听经 [InkSoundPreviewPlayer] 委托全局 [io.legado.app.help.audio.sound.InkSoundPool]；
 *  - 状态源唯一：三态与逐条开关读写 [PrefSoundSettingStore]，面板不自持第二份本地布尔；
 *  - 资产在位判定走 [AndroidSoundAssetResolver]，缺失显式标 MISSING，不抛异常。
 */
@Composable
fun rememberSoundPanelModel(): SoundPanelModel {
    val context = LocalContext.current
    return remember(context) {
        SoundPanelModel(
            entries = SoundRegistry.entries,
            store = PrefSoundSettingStore(context),
            previewPlayer = InkSoundPreviewPlayer(),
            resolver = AndroidSoundAssetResolver(context),
        )
    }
}
