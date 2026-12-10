package io.legado.app.help.audio.sound

import android.content.Context
import android.media.SoundPool

/**
 * D27 音效后端：D27 通道内唯一 SoundPool（F-40 `setMaxStreams(4)`）。
 *
 * 通道隔离（F-30）：推演 BGM 走 D26 自己的播放通道，本类不加载、不控制 BGM。
 * 资产按资源名解析；缺失或解码失败时跳过加载，播放时静默 no-op（验收判据 8）。
 */
internal class AndroidSoundPoolPlayer(
    context: Context,
) : SoundPlayer {

    private val appContext = context.applicationContext

    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(SoundPolicy.MAX_STREAMS)
        .build()

    private val loadedSoundIds = mutableMapOf<String, Int>()

    init {
        loadAll()
    }

    override fun preload() {
        if (loadedSoundIds.isEmpty()) loadAll()
    }

    override fun play(effect: SoundEffect) {
        val soundId = loadedSoundIds[effect.eventKey] ?: return
        // 音量 / 优先级取注册表条目归宿；循环模式与回放速率通道统一固定。
        pool.play(
            soundId,
            effect.volume,
            effect.volume,
            effect.priority,
            LOOP_MODE,
            PLAYBACK_RATE,
        )
    }

    override fun release() {
        loadedSoundIds.clear()
        pool.release()
    }

    private fun loadAll() {
        SoundEffect.entries
            .filter { it.audible }
            .forEach { effect ->
                val resName = effect.rawResourceName ?: return@forEach
                val resId = appContext.resources.getIdentifier(
                    resName,
                    "raw",
                    appContext.packageName,
                )
                if (resId != 0) {
                    loadedSoundIds[effect.eventKey] = pool.load(appContext, resId, 1)
                }
            }
    }

    private companion object {
        const val LOOP_MODE = 0
        const val PLAYBACK_RATE = 1f
    }
}
