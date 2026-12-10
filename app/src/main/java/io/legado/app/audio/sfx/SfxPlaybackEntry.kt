package io.legado.app.audio.sfx

import io.legado.app.audio.InkSoundPool
import io.legado.app.audio.SfxMode
import io.legado.app.audio.SfxModePrefStore
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.putPrefInt
import splitties.init.appCtx
import splitties.systemservices.audioManager

/**
 * 音效播放门面（Android 接线层）：把三态、铃声态、音量收成一次决策，再委托既有
 * [InkSoundPool] 统一播放入口。
 *
 * 职责边界：
 * - 三态读写复用基线 [InkSoundPool] 同源状态位；生产持久化经 [SfxModePrefStore] 落
 *   既有 SharedPreferences 键位 `sfxMode`，本层不新造存储。
 * - 音量档位落既有偏好体系新键 [PREF_VOLUME_KEY]（Int 0–100），钳制收口在 [SfxVolume]。
 * - 铃声态经系统服务读取，原始码值交 [SfxRingerMode.fromAudioMode] 映射；策略判定全部
 *   委托纯 JVM [SfxPlaybackPolicy]，本层不写决策规则。
 * - 真实资产装载 / SoundPool 实例化属基线既有批次边界：占位期 [InkSoundPool.play] 缺
 *   资产静默 no-op，本层不伪造可听播放。
 *
 * 边界留痕：系统静音 / 振动降级为 F-73 推导兜底；音量流选型未定时本层不绑流。
 */
object SfxPlaybackEntry {

    /** 音量档位偏好键位；与三态键 `sfxMode` 各自独立，不共用一个偏好。 */
    const val PREF_VOLUME_KEY = "sfxVolume"

    /** 音量缺省档位：满档，对齐首次安装全响口径。 */
    const val DEFAULT_VOLUME = SfxVolume.DEFAULT_LEVEL

    /**
     * 绑定生产三态持久化桩口（[SfxModePrefStore]）。进程早期初始化时调一次；
     * 未绑定时 [InkSoundPool.currentMode] 回落默认全响，与基线既有口径一致。
     */
    fun bindProductionStore() {
        InkSoundPool.bindModeStore(SfxModePrefStore)
    }

    /**
     * 设备播放宿主绑定点：把「真正发声」这一步抽到可替换宿主上。未绑定时 [trigger] 直接
     * 返回 [SfxPlaybackDecision.SKIPPED_NO_HOST]，不触达偏好 / 铃声态 / 音频服务，保证纯规则
     * 层在普通 JVM 单测可断言；生产侧由 `SfxPlaybackWiring` 绑到 [InkSoundPool]。
     */
    fun interface SfxDeviceHost {
        /** 按资产键发起一次播放；[volumeLevel] 为当前音量档位 0–100。 */
        fun play(assetKey: String, volumeLevel: Int)
    }

    @Volatile
    private var deviceHost: SfxDeviceHost? = null

    /** 绑定 / 解绑设备播放宿主；传 null 解绑（测试复位用）。 */
    fun bindDeviceHost(host: SfxDeviceHost?) {
        deviceHost = host
    }

    /** 当前三态；同源读取入口，不另存缓存。 */
    fun currentMode(): SfxMode = InkSoundPool.currentMode

    /** 当前三态展示文案（全响 / 仅音效 / 已静音）。 */
    fun currentModeLabel(): String = InkSoundPool.currentModeLabel

    /** 直接指定三态并落盘。 */
    fun selectMode(mode: SfxMode) {
        InkSoundPool.setMode(mode)
    }

    /** 点一下循环切态：全响 → 仅音效 → 全静 → 全响，返回落盘后新态。 */
    fun cycleMode(): SfxMode = InkSoundPool.cycleMode()

    /** 当前音量档位（钳制到 0–100）。 */
    fun currentVolume(): Int =
        SfxVolume.clampLevel(appCtx.getPrefInt(PREF_VOLUME_KEY, DEFAULT_VOLUME))

    /** 写入音量档位；越界钳制后落盘。 */
    fun setVolume(level: Int) {
        appCtx.putPrefInt(PREF_VOLUME_KEY, SfxVolume.clampLevel(level))
    }

    /** 读取当前系统铃声态；未知 / 失败码值落 [SfxRingerMode.UNKNOWN]。 */
    fun ringerMode(): SfxRingerMode =
        SfxRingerMode.fromAudioMode(audioManager.ringerMode)

    /**
     * 仅评估决策不触发播放；供设置面预览降级原因与单测接线复用。
     */
    fun evaluate(assetKey: String): SfxPlaybackDecision =
        SfxPlaybackPolicy.evaluate(
            mode = currentMode(),
            ringer = ringerMode(),
            assetKey = assetKey,
            volumeLevel = currentVolume(),
        )

    /**
     * 触发一次音效：先过策略决策，放行才走 [InkSoundPool.play]；跳过原因随决策返回。
     * 占位期资产缺失时播放层静默 no-op，门面不补兜底发声。
     */
    fun trigger(assetKey: String): SfxPlaybackDecision {
        val host = deviceHost ?: return SfxPlaybackDecision.SKIPPED_NO_HOST
        val decision = evaluate(assetKey)
        if (SfxPlaybackPolicy.shouldPlay(decision)) {
            host.play(assetKey, currentVolume())
        }
        return decision
    }
}
