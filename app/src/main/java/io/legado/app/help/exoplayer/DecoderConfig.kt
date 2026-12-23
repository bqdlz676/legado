package io.legado.app.help.exoplayer

import android.content.Context
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import io.legado.app.model.VideoPlay

/**
 * 解码策略（落盘于 `video_config/decodeStrategy`，下次播放生效）。
 *
 * - [AUTO]：平台默认选择器，硬解优先，保留软解回落；
 * - [FORCE_HARD]：仅保留硬件加速解码器；设备无对应硬解时放宽到默认选择器，避免直接黑屏，监控如实记录；
 * - [FORCE_SOFT]：仅保留软件解码器；无软解时同样放宽到默认。
 */
enum class DecodeStrategy(val prefKey: String, val label: String) {
    AUTO("auto", "自动"),
    FORCE_HARD("hard", "强制硬解"),
    FORCE_SOFT("soft", "强制软解");

    fun next(): DecodeStrategy = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromPref(name: String?): DecodeStrategy =
            entries.firstOrNull { it.prefKey == name } ?: AUTO
    }
}

/**
 * 两条播放链路（`ExoPlayerHelper.createHttpExoPlayer` / `Exo2MediaPlayer`）共用的解码与缓冲配置工厂。
 *
 * 口径：硬解优先、显式解码器回落、不限制分辨率 / 码率、缓冲窗口按高码率流放大；
 * 两条链路必须走同一工厂，不允许各写一套。
 */
object DecoderConfig {

    /** 高码率流缓冲窗口（毫秒）；目标缓冲字节留空，由 LoadControl 按已选轨道码率计算。 */
    private const val MIN_BUFFER_MS = 15_000
    private const val MAX_BUFFER_MS = 50_000
    private const val BUFFER_FOR_PLAYBACK_MS = 1_500
    private const val BUFFER_AFTER_REBUFFER_MS = 3_000
    private const val BACK_BUFFER_MS = 5_000

    /** 当前落盘策略（每次建播放器时读取，下次播放生效）。 */
    fun strategy(): DecodeStrategy = DecodeStrategy.fromPref(VideoPlay.decodeStrategy)

    /**
     * 渲染器工厂：关闭扩展解码器、开启解码器回落、按策略选 MediaCodec。
     *
     * 返回 [DefaultRenderersFactory] 是因为 `Exo2MediaPlayer.mRendererFactory` 字段类型即该类；
     * 不使用 `EXTENSION_RENDERER_MODE_PREFER`，避免软扩展解码器抢在平台硬解前面。
     */
    fun createRenderersFactory(context: Context): DefaultRenderersFactory {
        return DefaultRenderersFactory(context)
            // 不启用 FFmpeg / 软扩展解码器，平台硬解优先
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
            // 显式开启解码器回落：首选解码器初始化失败时依次尝试备选硬解、软解
            .setEnableDecoderFallback(true)
            .setMediaCodecSelector(selectorFor(strategy()))
    }

    /**
     * 码率自适应缓冲：不压缩 playback 缓冲、不设分辨率 / 码率上限；回退缓冲保留 5s，回看少重缓冲。
     */
    fun createLoadControl(): DefaultLoadControl {
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                MIN_BUFFER_MS,
                MAX_BUFFER_MS,
                BUFFER_FOR_PLAYBACK_MS,
                BUFFER_AFTER_REBUFFER_MS,
            )
            .setBackBuffer(BACK_BUFFER_MS, true)
            .build()
    }

    /** 把解码监控挂到播放器；监控状态两条链路共享，新播放器挂载时重置。 */
    fun attachMonitor(player: ExoPlayer) {
        CodecMonitor.reset()
        player.addAnalyticsListener(CodecMonitor)
    }

    private fun selectorFor(strategy: DecodeStrategy): MediaCodecSelector = when (strategy) {
        DecodeStrategy.AUTO -> MediaCodecSelector.DEFAULT
        DecodeStrategy.FORCE_HARD -> MediaCodecSelector { mimeType, secure, tunneling ->
            val filtered = MediaCodecSelector.DEFAULT
                .getDecoderInfos(mimeType, secure, tunneling)
                .filter { it.hardwareAccelerated && !it.softwareOnly }
            // 设备无对应硬解时放宽到默认，避免直接黑屏；回落由监控如实记录
            filtered.ifEmpty {
                MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, secure, tunneling)
            }
        }
        DecodeStrategy.FORCE_SOFT -> MediaCodecSelector { mimeType, secure, tunneling ->
            val filtered = MediaCodecSelector.PREFER_SOFTWARE
                .getDecoderInfos(mimeType, secure, tunneling)
                .filter { it.softwareOnly }
            filtered.ifEmpty {
                MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, secure, tunneling)
            }
        }
    }
}
