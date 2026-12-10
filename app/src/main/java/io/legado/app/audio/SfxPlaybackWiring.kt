package io.legado.app.audio

import android.content.Context
import io.legado.app.audio.sfx.SfxDebounce
import io.legado.app.audio.sfx.SfxPlaybackEntry
import io.legado.app.audio.sfx.SfxPlaybackHint
import io.legado.app.audio.sfx.SfxRingerMode
import io.legado.app.audio.sfx.SfxVolume
import io.legado.app.constant.AppLog

/**
 * D27 音效 · 生产接线总闸（进程内只跑一次）。
 *
 * 为什么存在：三态（`SfxModePrefStore`）、音量档（`SfxPlaybackEntry.PREF_VOLUME_KEY`）、
 * 铃声态（`SfxPlaybackEntry.ringerMode`）、真池（`AndroidSfxPoolFactory`）四件事各自都有人写，
 * 但仓内**没有一处**把它们绑到 `InkSoundPool` 的同源桩口上（`bindFactory` / `bindModeStore` /
 * `preload` 全仓 0 调用方）。结果是：设置页切三态不落盘、音量滑杆无人读、铃声态不参与判定、
 * 池永远为 null → 音效从不发声。本对象就是那一次绑定。
 *
 * 绑定后链路：`InkSoundPool.play(key)` → 三态闸门（读 `sfxMode`）→ 资产登记 → 静音项
 * → 铃声态闸门（系统静音/振动降级）→ 增益（读 `sfxVolume`，0–100 → 0–1）→ `SoundPool.play`。
 *
 * 边界：本对象只做绑定与预加载，不持有 UI 状态、不写偏好、不改三态语义。
 * 幂等：重复调用是 no-op（`@Volatile wired` + 双检）。
 */
object SfxPlaybackWiring {

    @Volatile
    private var wired: Boolean = false

    /** 是否已完成生产接线（供设置面 / 诊断页只读判断）。 */
    fun isWired(): Boolean = wired

    /**
     * 一行式诊断（判定项 H3「诊断可见」的读口）。
     *
     * 为什么需要：用户报「没声音」时，最常见两种原因是天差地别的 ——
     * ① 接线没跑（本对象 `ensure` 未执行，池恒 null，永远不发声）；
     * ② 用户自己把三态切到「仅音效 / 静音」或系统处于静音/振动（闸门降级）。
     * 没有这个读口，两种都会表现成「点了没反应」，只能靠猜。设置页「音效状态」行直接念这行。
     *
     * 只读，不触发任何副作用：不建池、不预加载、不写偏好。
     */
    fun diagnostics(): String {
        if (!wired) return "未接线（音效池未建立，所有音效静默）"
        val reg = SfxAssetRegistry.ALL.size
        val modeGate = SfxPlaybackEntry.currentMode().toastLabel
        // 文案一律走 SfxPlaybackHint：不能把 SfxRingerMode.name 直接漏给用户 ——
        // 那会在中文界面里显示出 "NORMAL" / "SILENT" 这种英文枚举名，既不友好也读不出「降级了」。
        val ringer = SfxPlaybackHint.ringerShortLabel(SfxPlaybackEntry.ringerMode())
        return "已接线 · 登记 $reg 段 · 三态「$modeGate」· 系统铃声「$ringer」"
    }

    /**
     * 完成一次生产接线：告警口 → 真池工厂 → 三态持久化 → 音量增益口 → 铃声态闸门 → 预加载。
     *
     * 调用点：`App.onCreate` 的 `Coroutine.async` 段（`launch { SfxPlaybackWiring.ensure(appCtx) }`）。
     * 放在异步段而不是 `onCreate` 主体，是为了不把 SoundPool 构造与 12 条解码压进冷启动 1.8s 红线。
     */
    fun ensure(context: Context) {
        if (wired) return
        synchronized(this) {
            if (wired) return
            val appContext = context.applicationContext

            InkSoundPool.bindWarningSink(
                object : InkSoundPool.SfxWarningSink {
                    override fun onSfxWarning(message: String, throwable: Throwable?) {
                        AppLog.put(message, throwable)
                    }
                },
            )
            InkSoundPool.bindFactory(AndroidSfxPoolFactory(appContext))
            // 三态持久化：绑 SfxModePrefStore（偏好键 sfxMode），阅读底栏与设置页读同一状态位。
            SfxPlaybackEntry.bindProductionStore()
            // 设备播放宿主：未绑定时 trigger 整体静默（纯 JVM 单测口径）；生产侧把发声步委托给既有池。
            SfxPlaybackEntry.bindDeviceHost { key, _ -> InkSoundPool.play(key) }
            // 音量增益：每次播放现读 settings 档位，改档立即生效，不需要重绑。
            // 走感知曲线（dB 线性插值）而非线性幅度：线性映射下相邻 10 档在高段只有 0.9 dB，
            // 滑杆上半段等于无效行程（判定项 D3 实测结论）。
            InkSoundPool.bindGainProvider {
                SfxVolume.levelToPerceptualGain(SfxPlaybackEntry.currentVolume())
            }
            // 连点去抖（B4）：同键 60ms 内重复触发丢弃，避免 Tab / 按钮连点叠出糊响。
            InkSoundPool.bindDebounce(SfxDebounce(nowMsSupplier = { System.currentTimeMillis() }))
            // 铃声态闸门：系统静音 / 振动 / 未知码值一律降级不发声（口径见 SfxRingerMode 类注释）。
            InkSoundPool.bindRingerGate {
                SfxPlaybackEntry.ringerMode() == SfxRingerMode.NORMAL
            }
            InkSoundPool.preload()

            wired = true
        }
    }
}
