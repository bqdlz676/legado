package io.legado.app.audio

import android.media.AudioAttributes
import android.media.SoundPool
import io.legado.app.constant.AppLog
import splitties.init.appCtx
import java.io.File
import java.io.FileOutputStream

/**
 * D27 音效生产适配器：把 [InkSoundPool] 的桩口接到系统 [SoundPool]。
 *
 * 通道隔离（切片-23:44）：本池只承担瞬时 UI 短音效，maxStreams 沿用 [InkSoundPool.MAX_STREAMS]；
 * 不申请长持有音频焦点，不与 BGM / 朗读抢通道，不复用 ExoPlayer / MediaSession 队列。
 *
 * 素材口径：逐条按注册表条目文件名从 assets 解码；先物化到缓存文件再走
 * [SoundPool.load] 文件路径重载——避开 APK 内压缩资产 `openFd` 取不到描述符的问题，
 * 也绕开 InputStream 异步读取时流被提前关闭的生命周期疑点。打开失败 / 解码失败
 * 由 [InkSoundPool.preload] 记降级告警，本适配器不外抛异常。
 */
object AndroidInkSoundPoolFactory : InkSoundPool.SfxPoolFactory {

    override fun create(maxStreams: Int): InkSoundPool.SfxSoundPool {
        val pool = SoundPool.Builder()
            .setMaxStreams(maxStreams)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
        return AndroidSoundPool(pool)
    }
}

/** 系统 [SoundPool] 适配；soundId 与 assets 路径一一对应，加载失败回非正数。 */
private class AndroidSoundPool(
    private val pool: SoundPool,
) : InkSoundPool.SfxSoundPool {

    override fun load(assetKey: String): Int {
        val entry = SfxAssetRegistry.entryFor(assetKey) ?: return -1
        val fileName = entry.fileName ?: return -1
        val path = "audio/sfx/$fileName"
        return runCatching {
            val cache = materialize(path)
                ?: throw IllegalStateException("音效素材物化失败: $path")
            pool.load(cache.absolutePath, 1)
        }.getOrElse { throwable ->
            AppLog.put("音效资产解码失败: $assetKey ($path)", throwable)
            -1
        }
    }

    override fun playSound(soundId: Int, volume: Float, priority: Int) {
        // 左右声道同音量；循环 0（一次性短音效）；速率 1.0 不变调。
        pool.play(soundId, volume, volume, priority, 0, 1f)
    }

    /** 把 assets 音效轨复制到缓存目录；已存在直接复用。失败返回 null。 */
    private fun materialize(path: String): File? = runCatching {
        val cache = File(appCtx.cacheDir, "sfx_${path.substringAfterLast('/')}")
        if (!cache.exists()) {
            appCtx.assets.open(path).use { input ->
                FileOutputStream(cache).use { output -> input.copyTo(output) }
            }
        }
        cache
    }.getOrNull()
}
