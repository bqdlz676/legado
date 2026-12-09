package io.legado.app.ui.video.ink

import android.app.Activity
import com.shuyu.gsyvideoplayer.listener.GSYSampleCallBack
import io.legado.app.help.gsyVideo.VideoPlayer
import io.legado.app.model.VideoPlay

/**
 * Compose 壳 ↔ gsy 内核之间的唯一桥接层。
 *
 * 为什么收口到本类：壳层回调只调本类方法，不直接触达内核视图；
 * 日后 gsy 升级改方法名 / 状态口径，改动只落在本类，Compose 壳不动。
 * 内核播放链路（startPlay / setUp / startPlayLogic / release）一行不改，仍由 VideoPlay 模型与宿主驱动。
 */
class VideoControllerBridge(private val activity: Activity) {

    /** 壳层读取的状态快照；回写入口全部在本类内。 */
    val state = VideoPlayState()

    /** 当前内核视图；[attach] 之后非空，宿主 onDestroy 释放前一直有效。 */
    var player: VideoPlayer? = null
        private set

    /** 全屏切换委托给宿主 Activity（原 toggleFullScreen 持有方向 / 系统栏 / 容器显隐逻辑）。 */
    var onToggleFullscreen: (() -> Unit)? = null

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

    /** 中央印纹：播放 / 暂停切换，直调内核 clickStartIcon，状态由回调回写。 */
    fun togglePlay() {
        player?.clickStartIcon()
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
