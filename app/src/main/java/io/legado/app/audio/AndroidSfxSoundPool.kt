package io.legado.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.SoundPool
import java.util.concurrent.Executors
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * [InkSoundPool.SfxSoundPool] 的生产实现，兼作 [InkSoundPool.SfxPoolFactory]。
 *
 * 双通道口径：
 * - 内部持真实 [SoundPool]（流配额对齐 [InkSoundPool.MAX_STREAMS]），为后续 R.raw
 *   资产样本预留解码通道；
 * - 占位期无音频文件可解码，缺资产时不经 SoundPool 解码，直接走 [AudioTrack] 渲染
 *   [SfxSynthProfile] 登记的合成短音兜底；真实素材入库后 load 改走 SoundPool 文件
 *   描述符，本类合成分支退场。
 *
 * 线程口径：PCM 渲染与 AudioTrack 句柄创建 / 释放都在单条后台守护线程执行；宿主触发点
 * （翻页 / Tab 点击）只向队列投递一帧，不在 UI 线程 new AudioTrack、不填 PCM 缓冲。
 * 合成缓冲按键缓存，重复播放不重复渲染。
 */
class AndroidSfxSoundPool : InkSoundPool.SfxSoundPool, InkSoundPool.SfxPoolFactory {

    /** 真实 SoundPool 句柄；资产样本到位后由 load 走其解码通道。 */
    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(InkSoundPool.MAX_STREAMS)
        .build()

    /** 合成 PCM 缓存：键 → 16-bit 单声道缓冲；同一键只渲染一次。 */
    private val synthCache = HashMap<String, ShortArray>()

    /** soundId → 资产键；playSound 仅凭 soundId 回查合成参数。 */
    private val keyById = HashMap<Int, String>()

    /** 一帧播完回调；底层池排空释放后触发，供上层归还焦点。 */
    private var playbackFinishedListener: (() -> Unit)? = null

    /** 单条后台渲染线程；守护线程，不拖住进程退出。 */
    private val renderExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "sfx-synth-render").apply { isDaemon = true }
    }

    override fun create(maxStreams: Int): InkSoundPool.SfxSoundPool = this

    override fun setPlaybackFinishedListener(listener: (() -> Unit)?) {
        playbackFinishedListener = listener
    }

    override fun load(assetKey: String): Int {
        // 占位期无文件可解码；先登记稳定正整数 soundId，供播放面回查键位。
        val soundId = assetKey.hashCode() and 0x7FFFFFFF
        keyById[soundId] = assetKey
        return soundId
    }

    override fun playSound(soundId: Int, volume: Float, priority: Int) {
        val assetKey = keyById[soundId] ?: return
        renderExecutor.execute {
            runCatching { renderAndPlay(assetKey, volume) }
        }
    }

    /** 后台线程：取合成参数 → 命中缓存缓冲 → AudioTrack 静态模式写入并播放，播完释放。 */
    private fun renderAndPlay(assetKey: String, volume: Float) {
        val profile = SfxSynthProfile.profileFor(assetKey) ?: return
        val pcm = synthCache.getOrPut(assetKey) { renderPcm(profile) }
        val minBuffer = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioTrack.ENCODING_PCM_16BIT,
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(minBuffer.coerceAtLeast(pcm.size * 2))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(pcm, 0, pcm.size)
        track.play()
        // 短音播完即释放；渲染线程串行排队，此处休眠不占 UI 线程。
        Thread.sleep(profile.durationMs + PLAYBACK_TAIL_MS)
        runCatching { track.stop() }
        runCatching { track.release() }
        playbackFinishedListener?.invoke()
    }

    /** 按参数表渲染 16-bit 单声道 PCM：正弦衰减音或白噪声包络。 */
    private fun renderPcm(profile: SfxSynthProfile.Profile): ShortArray {
        val total = (profile.durationMs * SAMPLE_RATE / 1000).toInt().coerceAtLeast(1)
        val pcm = ShortArray(total)
        // 包络衰减速率：时长越短衰减越快，收尾不拖尾。
        val decay = 6.0.coerceAtMost(profile.durationMs / 16.0)
        for (i in 0 until total) {
            val t = i.toDouble() / SAMPLE_RATE
            val envelope = exp(-t * decay)
            val sample = when (profile.wave) {
                SfxSynthProfile.Wave.TONE -> sin(2.0 * Math.PI * profile.frequencyHz * t)
                SfxSynthProfile.Wave.NOISE -> Random.nextDouble(-1.0, 1.0)
            }
            val scaled = (sample * envelope * profile.volume * Short.MAX_VALUE).toInt()
            pcm[i] = scaled.coerceIn(-Short.MAX_VALUE, Short.MAX_VALUE).toShort()
        }
        return pcm
    }

    private companion object {
        /** 渲染采样率；短音效统一 44.1kHz，单声道 16-bit。 */
        const val SAMPLE_RATE = 44100

        /** 播完后额外留尾（ms），等最后一帧排空再释放句柄。 */
        const val PLAYBACK_TAIL_MS = 80L
    }
}
