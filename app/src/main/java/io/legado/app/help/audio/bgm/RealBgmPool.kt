package io.legado.app.help.audio.bgm

import android.animation.ValueAnimator
import android.media.MediaPlayer
import android.os.Looper
import io.legado.app.audio.InkSoundPool
import io.legado.app.audio.SfxMode
import io.legado.app.constant.AppLog
import io.legado.app.service.AudioPlayService
import splitties.init.appCtx
import java.io.File
import java.io.FileOutputStream

/**
 * D26 BGM 真实播放池：独立 [MediaPlayer] 单轨循环，不进 ExoPlayer / MediaSession 队列
 * （切片-22:80 通道隔离）。
 *
 * 切轨口径：[BgmController.dispatch] 阶段变更新触达本池；同轨不重起。长循环轨用
 * MediaPlayer 起播 + `isLooping`，不走 SoundPool（长轨解码压力大，归音效短池专用）。
 *
 * 优先级（切片-22:29）：用户音乐 > 推演 BGM > 无音乐。[AudioPlayService] 在播时本池
 * 不启新轨；用户音乐停后下一阶段变化再接管。
 *
 * 三态叠加闸：BGM 自身开关 OFF 由 [BgmController] 提前返回；本池再叠 D27 音效三态——
 * `SFX_ONLY`（仅音效）/ `MUTED`（全静）时不启 BGM，只有 `ALL` 放行。
 */
class RealBgmPool(
    private val warningSink: BgmWarningSink = BgmWarningSink.Noop,
) : BgmController.BgmPool, BgmDuckable, BgmStoppable, BgmVolumeRefreshable {

    /** 当前在播轨键位；null 表示无轨。 */
    private var currentKey: String? = null

    private var player: MediaPlayer? = null

    /** 基准音量（随 BGM 三态档位）；duck 期间在其上下压。 */
    private var baseVolume: Float = 1f

    override fun play(assetKey: String, phase: BgmPhase) {
        runCatching {
            val path = BgmAssetRegistry.assetPath(assetKey)
            if (path == null) {
                warningSink.onBgmWarning("BGM 未知资产键，静默 no-op: $assetKey ($phase)", null)
                BgmController.markDegraded()
                return
            }
            // 用户音乐优先：落文音乐播放器在播时不接管通道。
            if (AudioPlayService.isPlaying) return
            // D27 三态叠加：仅音效 / 全静档不启 BGM。
            if (InkSoundPool.currentMode != SfxMode.ALL) return
            if (assetKey == currentKey) return

            stopCurrent()
            // 压缩资产取不到 fd，先物化到缓存文件再喂 MediaPlayer；文件复用不重复拷贝。
            val trackFile = materialize(path)
            if (trackFile == null) {
                warningSink.onBgmWarning("BGM 素材物化失败，静默 no-op: $assetKey ($path)", null)
                BgmController.markDegraded()
                return
            }
            val mp = MediaPlayer()
            mp.setDataSource(trackFile.absolutePath)
            mp.isLooping = true
            baseVolume = volumeForSwitch(BgmController.currentSwitch)
            mp.setVolume(baseVolume, baseVolume)
            currentVolume = baseVolume
            mp.prepare()
            mp.start()
            player = mp
            currentKey = assetKey
            // 起播成功即解除降级态：素材修好后弱提示自动消失，不必重启进程。
            BgmController.clearDegraded()
        }.onFailure { throwable ->
            warningSink.onBgmWarning("BGM 真实池播放降级: $assetKey ($phase)", throwable)
            BgmController.markDegraded()
            AppLog.put("BGM 真实池播放降级: $assetKey", throwable)
        }
    }

    /** ducking：交战音效帧把 BGM 压到 [scale]（规格 ≤0.3），音效过后 [restore]。 */
    override fun duck(scale: Float) {
        rampTo(baseVolume * scale, BgmController.DUCK_DOWN_MS)
    }

    override fun restore() {
        rampTo(baseVolume, BgmController.RESTORE_UP_MS)
    }

    /** 当前实际音量（渐变起点）；起播 / 重刷 / 渐变过程中同步，避免每次从 0 起跳。 */
    private var currentVolume: Float = 0f

    private var volumeAnimator: ValueAnimator? = null

    /**
     * 音量渐变：主线程走 [ValueAnimator] 补间，替代瞬时 setVolume 造成的爆音跳变
     * （切片-22:77：下压 ≤500ms、恢复 ≤800ms）。无 Looper（合成线程 / 测试线程）时
     * 退化为瞬时设置——宁可少一层平滑，也不把调用方卡在非主线程动画异常上。
     */
    private fun rampTo(target: Float, durationMs: Int) {
        runCatching {
            val mp = player ?: return
            volumeAnimator?.cancel()
            if (Looper.myLooper() == null) {
                currentVolume = target
                mp.setVolume(target, target)
                return
            }
            val anim = ValueAnimator.ofFloat(currentVolume, target).apply {
                duration = durationMs.toLong()
                addUpdateListener { animator ->
                    val v = animator.animatedValue as Float
                    currentVolume = v
                    runCatching { mp.setVolume(v, v) }
                }
                start()
            }
            volumeAnimator = anim
        }
    }

    /** 三态切到 ON / LOW 后立即重刷在播轨基准音量；无在播轨时静默 no-op。 */
    override fun refreshVolume() {
        runCatching {
            baseVolume = volumeForSwitch(BgmController.currentSwitch)
            currentVolume = baseVolume
            player?.setVolume(baseVolume, baseVolume)
        }
    }

    /** 释放当前轨；切轨 / 退出时调用，不残留持有音频焦点。 */
    fun release() {
        stopCurrent()
    }

    /** 三态切到 OFF 时停轨；不释放池本身，下一阶段变化可重新起播。 */
    override fun stop() {
        stopCurrent()
    }

    /** 把 assets 轨复制到缓存目录；已存在直接复用。失败返回 null，由调用方记告警降级。 */
    private fun materialize(path: String): File? = runCatching {
        val cache = File(appCtx.cacheDir, "bgm_${path.substringAfterLast('/')}")
        if (!cache.exists()) {
            appCtx.assets.open(path).use { input ->
                FileOutputStream(cache).use { output -> input.copyTo(output) }
            }
        }
        cache
    }.getOrNull()

    private fun stopCurrent() {
        volumeAnimator?.cancel()
        volumeAnimator = null
        runCatching {
            player?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        player = null
        currentKey = null
    }

    private fun volumeForSwitch(switch: BgmSwitch): Float = when (switch) {
        // LOW 档规格原文未给百分比（路线-D26 §低音量），取 0.45 兜底，不贴死 0.3 duck 档。
        BgmSwitch.ON -> 1f
        BgmSwitch.LOW -> 0.45f
        BgmSwitch.OFF -> 0f
    }
}

/**
 * 可压低音量的 BGM 池扩展口；真实池实现，桩池不实现。交战瞬间由控制器经
 * [BgmController.duckBgm] / [BgmController.restoreBgm] 下调 / 恢复音量。
 */
interface BgmDuckable {
    fun duck(scale: Float)
    fun restore()
}

/** 可停轨的 BGM 池扩展口；切到 OFF / 退出推演时由控制器经停止口释放在播轨。 */
interface BgmStoppable {
    fun stop()
}

/** 档位音量刷新扩展口；ON / LOW 切换时控制器经此口让在播轨立即按新档音量重刷，不必等下一阶段重起。 */
interface BgmVolumeRefreshable {
    fun refreshVolume()
}
