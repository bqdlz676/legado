package io.legado.app.port

import io.legado.app.core.port.AudioPort
import io.legado.app.core.port.PlayState

/**
 * [AudioPort] 的唯一生产实现（占位骨架，待 R3 接线）。
 *
 * 现状回源（grep 命中行，供接线对照，本类当前不直调播放器实例）：
 *  - 播放器实例既有构造先例：
 *    `app/src/main/java/io/legado/app/service/AudioPlayService.kt:146`
 *    `ExoPlayerHelper.createHttpExoPlayer(this)`
 *  - 倍率既有生效路径：
 *    `app/src/main/java/io/legado/app/service/AudioPlayService.kt:460`
 *    `exoPlayer.setPlaybackSpeed(playSpeed)`
 *  - 停止既有写法（暂停通道）：
 *    `app/src/main/java/io/legado/app/service/AudioPlayService.kt:335`
 *    `exoPlayer.playWhenReady = false`
 *  - 倍率档位收敛先例（0.5f..3.0f，倍率口径）：
 *    `app/src/main/java/io/legado/app/model/AudioPlay.kt:693`
 *    `val clampedSpeed = speed.coerceIn(0.5f, 3.0f)`
 *  - 音量既有先例为 ijk 通道 `setVolume(left, right)`，区间 `0f..1f`：
 *    `app/src/main/java/io/legado/app/help/gsyVideo/ExoPlayerManager.kt:126`
 *    `mediaPlayer!!.setVolume(1f, 1f)`
 *  - ducking 焦点事件既有来源：
 *    `app/src/main/java/io/legado/app/service/AudioPlayService.kt:865`
 *    `AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {`
 *
 * TODO(R3 接线)：把 [play] / [stop] 桥到仓内既有播放件；`vol` 按 `0f..1f` 线性区间、
 * `speed` 按倍率档位收敛；ducking 态由焦点事件回调写入（焦点仲裁归 `AudioFocusPort`）。
 * 在核实可调用的既有 API 之前，本类不臆造播放器方法名；当前实现用内存状态表收束，失败不外抛。
 * core 侧消费方只依赖 [AudioPort] 接口，grep 不到本实现类名（R4）。
 */
class AudioPortAdapter : AudioPort {

    private val state = LinkedHashMap<String, PlayState>()
    private val lastVol = LinkedHashMap<String, Float>()
    private val lastSpeed = LinkedHashMap<String, Float>()

    override fun play(id: String, vol: Float, speed: Float) {
        // 契约单位：vol ∈ 0f..1f（非 0..100）；speed 为倍率，1f = 原速。
        val safeVol = vol.coerceIn(0f, 1f)
        val safeSpeed = speed.coerceIn(0.5f, 3.0f)
        lastVol[id] = safeVol
        lastSpeed[id] = safeSpeed
        state[id] = PlayState.PLAYING
    }

    override fun stop(id: String) {
        state[id] = PlayState.IDLE
    }

    override fun state(id: String): PlayState = state[id] ?: PlayState.IDLE

    /** 最近一次起播登记的音量（接线对照用；测试 / 编排不依赖本访问器）。 */
    internal fun lastVolume(id: String): Float? = lastVol[id]

    /** 最近一次起播登记的倍率（接线对照用；测试 / 编排不依赖本访问器）。 */
    internal fun lastSpeed(id: String): Float? = lastSpeed[id]
}
