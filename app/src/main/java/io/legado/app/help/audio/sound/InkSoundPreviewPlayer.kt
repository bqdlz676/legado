package io.legado.app.help.audio.sound

/**
 * 试听后端委托（[SoundPlayer] 端口实现）：面板 / 视图模型经本端口交全局 [InkSoundPool] 播放，
 * 自身不持有 SoundPool、不建第二份池（切片-23:70 统一调用面）。
 *
 * 预加载 / 释放归全局生命周期管理：本端口只转发播放事件，preload / release 为空操作。
 */
class InkSoundPreviewPlayer : SoundPlayer {

    override fun preload() = Unit

    override fun play(effect: SoundEffect) {
        InkSoundPool.playEffect(effect)
    }

    override fun release() = Unit
}
