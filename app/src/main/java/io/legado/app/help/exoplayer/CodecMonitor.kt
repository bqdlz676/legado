package io.legado.app.help.exoplayer

import android.media.MediaCodecList
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.DecoderReuseEvaluation
import io.legado.app.constant.AppLog

/** 解码器观测快照：供设置弹窗展示与日志留痕。 */
data class CodecSnapshot(
    val codecName: String?,
    val mimeType: String?,
    /** null = 尚未解析出硬 / 软解；true 硬解；false 软解 */
    val isHardware: Boolean?,
    val fallbackActive: Boolean,
    val fallbackCount: Int,
    val droppedFrames: Int,
    val rebufferCount: Int,
    val lastError: String?,
) {
    val kindLabel: String
        get() = when (isHardware) {
            true -> "硬解"
            false -> "软解"
            null -> "未知"
        }
}

/**
 * 解码监控：记录当前解码器名、硬 / 软解、回落次数、掉帧与缓冲次数。
 *
 * 两条链路共用同一实例；Analytics 回调走播放器 looper，计数用锁保护，快照只读。
 * 解码器初始化、回落、报错都会写 [AppLog]，不只留在 debug 日志里。
 */
object CodecMonitor : AnalyticsListener {

    private val lock = Any()

    @Volatile
    private var codecName: String? = null

    @Volatile
    private var mimeType: String? = null

    @Volatile
    private var isHardware: Boolean? = null

    @Volatile
    private var fallbackActive = false

    @Volatile
    private var lastError: String? = null

    private var fallbackCount = 0
    private var droppedFrames = 0
    private var rebufferCount = 0

    private var pendingFallback = false
    private var hasPlayed = false
    private var wasLoading = false
    private val hardwareCache = HashMap<String, Boolean?>()

    /** 新播放器挂载时重置上一条链路留下的状态。 */
    fun reset() = synchronized(lock) {
        codecName = null
        mimeType = null
        isHardware = null
        fallbackActive = false
        lastError = null
        fallbackCount = 0
        droppedFrames = 0
        rebufferCount = 0
        pendingFallback = false
        hasPlayed = false
        wasLoading = false
    }

    override fun onVideoInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: DecoderReuseEvaluation?,
    ) {
        mimeType = format.sampleMimeType
        pendingFallback = false
    }

    override fun onVideoDecoderInitialized(
        eventTime: AnalyticsListener.EventTime,
        decoderName: String,
        initializedTimestampMs: Long,
        initializationDurationMs: Long,
    ) {
        codecName = decoderName
        isHardware = resolveHardware(decoderName)
        if (pendingFallback) {
            fallbackActive = true
            synchronized(lock) { fallbackCount++ }
            pendingFallback = false
            AppLog.put("解码器回落：$decoderName（${kindLabel()}）")
        }
        AppLog.put("视频解码器：$decoderName｜${kindLabel()}｜${mimeType ?: "—"}")
    }

    override fun onVideoCodecError(eventTime: AnalyticsListener.EventTime, videoCodecError: Exception) {
        pendingFallback = true
        lastError = videoCodecError.localizedMessage ?: videoCodecError.javaClass.simpleName
        AppLog.put("视频解码器报错：$lastError", videoCodecError)
    }

    override fun onDroppedVideoFrames(
        eventTime: AnalyticsListener.EventTime,
        droppedFrames: Int,
        elapsedMs: Long,
    ) {
        synchronized(lock) { this.droppedFrames += droppedFrames }
    }

    override fun onIsLoadingChanged(eventTime: AnalyticsListener.EventTime, isLoading: Boolean) {
        // 起播前的首次加载不计入 rebuffer；已播放后再次进入缓冲才记一次
        if (!wasLoading && isLoading && hasPlayed) {
            synchronized(lock) { rebufferCount++ }
        }
        wasLoading = isLoading
    }

    override fun onPlaybackStateChanged(eventTime: AnalyticsListener.EventTime, state: Int) {
        if (state == Player.STATE_READY) {
            hasPlayed = true
        }
    }

    fun snapshot(): CodecSnapshot = synchronized(lock) {
        CodecSnapshot(
            codecName = codecName,
            mimeType = mimeType,
            isHardware = isHardware,
            fallbackActive = fallbackActive,
            fallbackCount = fallbackCount,
            droppedFrames = droppedFrames,
            rebufferCount = rebufferCount,
            lastError = lastError,
        )
    }

    private fun kindLabel(): String = when (isHardware) {
        true -> "硬解"
        false -> "软解"
        null -> "未知"
    }

    /** 按解码器名查系统 MediaCodecInfo，缓存硬 / 软解判定结果。 */
    private fun resolveHardware(name: String): Boolean? {
        hardwareCache[name]?.let { return it }
        // MediaCodecList 无 getCodecInfoByName；取 codecInfos 后按名匹配。常量为 REGULAR_CODECS（非 REGULAR）。
        val info = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .firstOrNull { it.name == name }
        }.getOrNull()
        val hw = info?.isHardwareAccelerated
        hardwareCache[name] = hw
        return hw
    }
}
