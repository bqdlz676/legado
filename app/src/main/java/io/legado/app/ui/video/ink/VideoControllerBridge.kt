package io.legado.app.ui.video.ink

import android.app.Activity
import com.shuyu.gsyvideoplayer.listener.GSYSampleCallBack
import com.shuyu.gsyvideoplayer.video.base.GSYVideoView
import io.legado.app.help.gsyVideo.VideoPlayer
import io.legado.app.model.VideoPlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Compose 壳 ↔ gsy 内核之间的唯一桥接层。
 *
 * 为什么收口到本类：壳层回调只调本类方法，不直接触达内核视图；
 * 日后 gsy 升级改方法名 / 状态口径，改动只落在本类，Compose 壳不动。
 * 内核播放链路（startPlay / setUp / startPlayLogic / release）一行不改，仍由 VideoPlay 模型与宿主驱动。
 */
class VideoControllerBridge(private val activity: Activity) : VideoPlay.ParseErrorListener {

    /** 壳层读取的状态快照；回写入口全部在本类内。 */
    val state = VideoPlayState()

    /** 当前内核视图；[attach] 之后非空，宿主 onDestroy 释放前一直有效。 */
    var player: VideoPlayer? = null
        private set

    /** 全屏切换委托给宿主 Activity（原 toggleFullScreen 持有方向 / 系统栏 / 容器显隐逻辑）。 */
    var onToggleFullscreen: (() -> Unit)? = null

    /** 起播超时兜底时限：解析 / 首帧在此时限内无成功或失败回调，按超时失败收口，避免呼吸环永久转。 */
    private val startTimeoutMs = 15_000L

    /** 超时看门狗独占协程域；宿主销毁时随 [release] 取消，不泄漏到后台。 */
    private val watchdogScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var timeoutJob: Job? = null

    /**
     * 绑定内核视图并注册全局回调。
     * @param onPrepared 透传宿主原有的锁屏与分辨率比例校正逻辑——必须在 prepared 时机做，
     *                   因为此时内核才回拿到真实视频宽高。
     */
    fun attach(player: VideoPlayer, onPrepared: () -> Unit) {
        this.player = player
        player.setVideoAllCallBack(object : GSYSampleCallBack() {
            override fun onPrepared(url: String?, vararg objects: Any?) {
                state.prepared = true
                state.error = false
                state.completed = false
                cancelTimeout() // 首帧到位，超时看门狗无需再守
                onPrepared()
            }

            override fun onClickStartIcon(url: String?, vararg objects: Any?) {
                state.playing = true
            }

            override fun onClickResume(url: String?, vararg objects: Any?) {
                state.playing = true
            }

            override fun onClickStop(url: String?, vararg objects: Any?) {
                state.playing = false
            }

            override fun onPlayError(url: String?, vararg objects: Any?) {
                state.error = true
                state.playing = false
                state.message = "播放失败，请检查网络后重试"
                cancelTimeout()
            }

            override fun onAutoComplete(url: String?, vararg objects: Any?) {
                state.completed = true
                state.playing = false
            }

            override fun onComplete(url: String?, vararg objects: Any?) {
                state.completed = true
                state.playing = false
            }
        })
    }

    /**
     * 解析阶段失败回写（来自 [VideoPlay.parseErrorListener]）：停呼吸环、出失败覆盖层。
     * 与内核 onPlayError 同一状态收口；重试仍走 [retry] 既有起播入口。
     */
    override fun onParseError(reason: VideoPlay.ParseFailureReason, message: String) {
        state.error = true
        state.playing = false
        state.prepared = false
        state.message = failureMessage(reason, message)
        cancelTimeout()
    }

    /** 解析失败分类 → 壳层可读文案；三类常见失败各自成句，未分类才回退原始信息。 */
    private fun failureMessage(reason: VideoPlay.ParseFailureReason, detail: String): String = when (reason) {
        VideoPlay.ParseFailureReason.NETWORK -> "网络不可用，请检查连接后重试"
        VideoPlay.ParseFailureReason.EMPTY_CONTENT -> "正文为空，未解析到视频内容"
        VideoPlay.ParseFailureReason.NO_PLAY_URL -> "未取到播放地址，请重试或更换线路"
        VideoPlay.ParseFailureReason.UNKNOWN -> detail.ifBlank { "播放失败，请重试" }
    }

    /**
     * 起播超时看门狗：进入「未 prepared 且未出错」态时由壳层 LaunchedEffect 拉起；
     * 已成功 / 已失败则直接收口不计时。重试重置状态后会再次进入本方法重新计时。
     */
    fun armStartTimeout() {
        cancelTimeout()
        if (state.prepared || state.error) return
        timeoutJob = watchdogScope.launch {
            delay(startTimeoutMs)
            if (!state.prepared && !state.error) {
                state.error = true
                state.playing = false
                state.message = "起播超时，请重试"
            }
        }
    }

    private fun cancelTimeout() {
        timeoutJob?.cancel()
        timeoutJob = null
    }

    /** 宿主销毁时调用：取消看门狗协程，避免 Activity 被单例监听 / 协程引用泄漏。 */
    fun release() {
        cancelTimeout()
        watchdogScope.cancel()
    }

    /**
     * 中央印纹：播放 / 暂停切换。
     * 内核 clickStartIcon 为 protected，桥接层不可直调；按公开的 getCurrentState() 复刻其分支：
     * 播放态→onVideoPause()，暂停态→onVideoResume()，其余（未起播 / 出错 / 播完）→startPlayLogic() 重起播。
     */
    fun togglePlay() {
        val p = player ?: return
        when (p.getCurrentState()) {
            GSYVideoView.CURRENT_STATE_PLAYING -> p.onVideoPause()
            GSYVideoView.CURRENT_STATE_PAUSE -> p.onVideoResume()
            else -> p.startPlayLogic()
        }
    }

    /**
     * 进度拖动落点：毫秒值夹在 [0, 时长]，避免越界 seek 触发内核异常；
     * 时长未知（≤0）时只夹非负，不主动落零位。
     */
    fun seekTo(ms: Long) {
        val p = player ?: return
        val total = p.durationMsSafe()
        val target = if (total > 0) ms.coerceIn(0, total) else ms.coerceAtLeast(0)
        p.seekTo(target)
    }

    /** 倍速：第二参 true 表示跟随调速音效；与内核原 showSpeedDialog 口径一致。 */
    fun applySpeed(speed: Float) {
        player?.setSpeed(speed, true)
        state.speed = speed
    }

    /** 下一集：复用 VideoPlay.upDurIndex；开头 / 结尾边界由内核模型兜底并提示。 */
    fun nextEpisode() {
        player?.let { VideoPlay.upDurIndex(1, it) }
    }

    /** 重试：取消在飞加载协程后重新走 startPlay 解析链接并 setUp；不清空内核已释放状态。 */
    fun retry() {
        val p = player ?: return
        VideoPlay.stopLoading()
        state.error = false
        state.prepared = false
        state.completed = false
        state.message = ""
        VideoPlay.startPlay(p)
        armStartTimeout() // 新一轮起播重新挂超时看门狗
    }

    /** 轮询刷新进度 / 时长；拖动期间壳层用本地预览，不回读内核。 */
    fun refreshProgress() {
        val p = player ?: return
        state.positionMs = p.getCurrentPositionWhenPlaying()
        state.durationMs = p.getDuration()
    }

    /** 全屏开关：转发宿主委托，桥接层不持有方向栏逻辑。 */
    fun toggleFullscreen() {
        onToggleFullscreen?.invoke()
    }

    private fun VideoPlayer.durationMsSafe(): Long = getDuration().coerceAtLeast(0)
}
