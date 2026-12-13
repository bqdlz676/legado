package io.legado.app.help.gsyVideo

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.Message
import android.view.Surface
import android.view.SurfaceControl
import androidx.annotation.RequiresApi
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.video.PlaceholderSurface
import com.shuyu.gsyvideoplayer.cache.ICacheManager
import com.shuyu.gsyvideoplayer.model.GSYModel
import com.shuyu.gsyvideoplayer.model.VideoOptionModel
import com.shuyu.gsyvideoplayer.player.BasePlayerManager
import io.legado.app.model.ContentGate
import tv.danmaku.ijk.media.player.IMediaPlayer
import java.util.concurrent.ConcurrentHashMap


/**
 * 播放器差异管理接口
 */
@UnstableApi
class ExoPlayerManager : BasePlayerManager() {
    companion object {
        private const val SURFACE_CONTROL_NAME = "surfacedemo"

        // R65：已 prepare / 已播放媒体的采样探针表，key 为播放地址；供闸门解析器按 URL 回查。
        // 条目在播放器 release 时摘除，不随进程残留；并发读取走 ConcurrentHashMap。
        private val probeByUrl = ConcurrentHashMap<String, ContentGate.MediaProbe>()

        // 解析器幂等安装标记：重复进入不叠加注册，闭包不持有监听 / 线程，无泄漏面。
        @Volatile
        private var resolverInstalled = false

        // 幂等把播放器侧采样解析器接到 ContentGate；未命中的 URL 返回 null，时长类规则回落原判定。
        @Synchronized
        private fun installMediaProbeResolver() {
            if (resolverInstalled) return
            ContentGate.mediaProbeResolver = { url -> probeByUrl[url] ?: ContentGate.MediaProbe.UNKNOWN }
            resolverInstalled = true
        }
    }
    private var surface: Surface? = null
    private var dummySurface: PlaceholderSurface? = null
    private var surfaceControl: SurfaceControl? = null
    private var videoSurface: Surface? = null
    private var mediaPlayer: Exo2MediaPlayer? = null
    // 当前播放地址；release 时按此摘除探针条目。
    private var mediaUrl: String? = null
    override fun getMediaPlayer(): IMediaPlayer? {
        return mediaPlayer
    }

    override fun initVideoPlayer(
        context: Context,
        msg: Message,
        optionModelList: List<VideoOptionModel>?,
        cacheManager: ICacheManager
    ) {
        mediaPlayer = Exo2MediaPlayer(context)
        mediaPlayer!!.setAudioStreamType(AudioManager.STREAM_MUSIC)
        if (dummySurface == null) {
            dummySurface = PlaceholderSurface.newInstance(context, false)
        }
        val model = msg.obj as GSYModel
        try {
            if (model.url.isNullOrEmpty()) {
                // 处理URL为空的情况
                return
            }
            mediaUrl = model.getUrl()
            installMediaProbeResolver()
            mediaPlayer!!.setLooping(model.isLooping)
            mediaPlayer!!.setPreview(!model.getMapHeadData().isNullOrEmpty())
            if (model.isCache()) {
                //通过管理器处理
                cacheManager.doCacheLogic(
                    context,
                    mediaPlayer,
                    model.getUrl(),
                    model.getMapHeadData(),
                    model.cachePath
                )
            } else {
                //通过自己的内部缓存机制
                mediaPlayer!!.setCache(model.isCache())
                mediaPlayer!!.setCacheDir(model.cachePath)
                mediaPlayer!!.setOverrideExtension(model.getOverrideExtension())
                mediaPlayer!!.setDataSource(
                    context,
                    model.getUrl().toUri(),
                    model.getMapHeadData()
                )
            }
            //很遗憾，EXO2的setSpeed只能在播放前生效
            if (model.getSpeed() != 1f && model.getSpeed() > 0) {
                mediaPlayer!!.setSpeed(model.getSpeed(), 1f)
            }
            // 仅在 API 29+ 使用 SurfaceControl
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                surfaceControl = SurfaceControl.Builder()
                    .setName(SURFACE_CONTROL_NAME)
                    .setBufferSize(0, 0)
                    .build()
                videoSurface = Surface(surfaceControl!!)
                mediaPlayer!!.setSurface(videoSurface)
            } else {
                mediaPlayer!!.setSurface(dummySurface)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        initSuccess(model)
    }

    override fun showDisplay(msg: Message) {
        if (mediaPlayer == null) return
        if (msg.obj == null) {
            mediaPlayer!!.setSurface(dummySurface)
        } else {
            val holder: Surface? = msg.obj as? Surface
            surface = holder
            mediaPlayer!!.setSurface(holder)
        }
    }

    override fun setSpeed(speed: Float, soundTouch: Boolean) {
        //很遗憾，EXO2的setSpeed只能在播放前生效
        //Debuger.printfError("很遗憾，目前EXO2的setSpeed只能在播放前设置生效");
        if (mediaPlayer != null) {
            try {
                mediaPlayer!!.setSpeed(speed, 1f)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    override fun setNeedMute(needMute: Boolean) {
        if (mediaPlayer != null) {
            if (needMute) {
                mediaPlayer!!.setVolume(0f, 0f)
            } else {
                mediaPlayer!!.setVolume(1f, 1f)
            }
        }
    }

    override fun setVolume(left: Float, right: Float) {
        if (mediaPlayer != null) {
            mediaPlayer!!.setVolume(left, right)
        }
    }

    override fun releaseSurface() {
        if (surface != null) {
            //surface.release();
            surface = null
        }
    }

    /**
     * 测试异步释放
     */
    @SuppressLint("NewApi")
    override fun release() {
        // 摘除本实例的采样条目；全局解析器闭包只持有探针表、不持有监听 / 线程，不随实例销毁泄漏。
        mediaUrl?.let { probeByUrl.remove(it) }
        mediaUrl = null
        if (mediaPlayer != null) {
            mediaPlayer!!.setSurface(null)
            mediaPlayer!!.release()
            mediaPlayer = null
        }
        if (dummySurface != null) {
            dummySurface!!.release()
            dummySurface = null
        }
        if (surfaceControl != null) {
            surfaceControl!!.release()
            surfaceControl = null
        }
        if (videoSurface != null) {
            videoSurface!!.release()
            videoSurface = null
        }
    }

    override fun getBufferedPercentage(): Int {
        return -1
    }

    /**
     * 上一集
     */
    fun previous() {
        if (mediaPlayer == null) {
            return
        }
        mediaPlayer!!.previous()
    }

    /**
     * 下一集
     */
    fun next() {
        if (mediaPlayer == null) {
            return
        }
        mediaPlayer!!.next()
    }

    override fun getNetSpeed(): Long {
        return 0
    }

    override fun setSpeedPlaying(speed: Float, soundTouch: Boolean) {
    }

    override fun start() {
        if (mediaPlayer != null) {
            mediaPlayer!!.start()
            recordCurrentProbe()
        }
    }

    /**
     * 采样当前媒体真实时长送入闸门探针；未 prepare / 未知时长（≤0，含 Exo TIME_UNSET=-1）记 null，
     * 不传 0 冒充。redirectHops 由闸门静态解析 URL 得出，播放器侧留默认 0，不解析跳转层数。
     */
    private fun recordCurrentProbe() {
        val url = mediaUrl ?: return
        val probe = ContentGate.MediaProbe(durationMs = getDuration().takeIf { it > 0 })
        probeByUrl[url] = probe
    }

    override fun stop() {
        if (mediaPlayer != null) {
            mediaPlayer!!.stop()
        }
    }

    override fun pause() {
        if (mediaPlayer != null) {
            mediaPlayer!!.pause()
        }
    }

    override fun getVideoWidth(): Int {
        if (mediaPlayer != null) {
            return mediaPlayer!!.videoWidth
        }
        return 0
    }

    override fun getVideoHeight(): Int {
        if (mediaPlayer != null) {
            return mediaPlayer!!.videoHeight
        }
        return 0
    }

    override fun isPlaying(): Boolean {
        if (mediaPlayer != null) {
            return mediaPlayer!!.isPlaying()
        }
        return false
    }

    override fun seekTo(time: Long) {
        if (mediaPlayer != null) {
            mediaPlayer!!.seekTo(time)
        }
    }

    override fun getCurrentPosition(): Long {
        if (mediaPlayer != null) {
            return mediaPlayer!!.getCurrentPosition()
        }
        return 0
    }

    override fun getDuration(): Long {
        if (mediaPlayer != null) {
            return mediaPlayer!!.getDuration()
        }
        return 0
    }

    override fun getVideoSarNum(): Int {
        if (mediaPlayer != null) {
            return mediaPlayer!!.videoSarNum
        }
        return 1
    }

    override fun getVideoSarDen(): Int {
        if (mediaPlayer != null) {
            return mediaPlayer!!.videoSarDen
        }
        return 1
    }

    override fun isSurfaceSupportLockCanvas(): Boolean {
        return false
    }


}
